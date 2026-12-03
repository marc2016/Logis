package app.logis.modules.vacationrental;

import app.logis.core.documents.Documents;
import app.logis.core.mail.Handled;
import app.logis.core.mail.MailAttachments;
import app.logis.core.mail.MailContent;
import app.logis.core.modules.ConditionalOnLogisModule;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.HashMap;
import java.util.Locale;
import java.util.Optional;

/**
 * Invoices of service providers in mails (spec service-invoices, „Recognise service invoices“; design D1): the PDF
 * read by rules only, kept as an invoice „zu prüfen“ with its positions. Neither mail nor PDF reaches the AI.
 */
@Component
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
class ServiceInvoiceImport {

    static final String KIND = "INVOICE";
    static final String CREATED = "INVOICE_CREATED";
    static final String CHOOSE_UNIT = "Einheit wählen";
    static final String SUM_DIFFERS = "Summe weicht ab";
    static final String ALREADY_RECORDED = "Rechnung bereits erfasst";

    private final ServiceInvoiceStore store;
    private final RentalAccess access;
    private final Documents documents;
    private final Clock clock;

    ServiceInvoiceImport(ServiceInvoiceStore store, RentalAccess access, Documents documents, Clock clock) {
        this.store = store;
        this.access = access;
        this.documents = documents;
        this.clock = clock;
    }

    /** The inbox outcome if the mail carries a service invoice; empty otherwise. */
    @Transactional
    Optional<Handled> handle(Long ownerId, MailContent mail, byte[] raw) {
        for (var attachment : MailAttachments.of(raw)) {
            if (!attachment.isPdf()) {
                continue;
            }
            var read = ServiceInvoiceReader.read(attachment.content());
            if (read.isPresent()) {
                return Optional.of(record(ownerId, mail, raw, attachment, read.get()));
            }
        }
        return Optional.empty();
    }

    private Handled record(Long ownerId, MailContent mail, byte[] raw, MailAttachments.Attachment pdf,
            ServiceInvoiceReader.Invoice read) {
        var name = providerName(mail, raw);
        var provider = store.provider(ownerId, name);
        var existing = store.findByNumber(provider.id(), read.number());
        if (existing.isPresent()) {
            return handled(BookingMailResult.ATTACHED.name(), ALREADY_RECORDED, provider.name(), read.number(),
                    existing.get());
        }
        var unitId = provider.unitId() != null && RentalAccess.canEdit(access.role(provider.unitId(), ownerId)
                .orElse(null)) ? provider.unitId() : null;
        var id = store.create(provider.id(), unitId, read, clock.instant());
        suggestCategories(provider.id(), id);
        var fileName = pdf.fileName() != null && !pdf.fileName().isBlank() ? pdf.fileName()
                : "Rechnung " + read.number() + ".pdf";
        documents.store(ServiceInvoiceService.DOCUMENT_TYPE, id, fileName, "application/pdf", pdf.content());
        var detail = unitId == null ? CHOOSE_UNIT : !read.sumMatches() ? SUM_DIFFERS : null;
        return handled(CREATED, detail, provider.name(), read.number(), id);
    }

    /** Categories from the positions with the same description in the provider's last confirmed invoice. */
    private void suggestCategories(Long providerId, Long invoiceId) {
        var last = store.lastConfirmed(providerId).filter(id -> !id.equals(invoiceId));
        if (last.isEmpty()) {
            return;
        }
        var known = new HashMap<String, Long>();
        store.positions(last.get()).stream().filter(p -> p.categoryId() != null)
                .forEach(p -> known.putIfAbsent(key(p.description()), p.categoryId()));
        for (var p : store.positions(invoiceId)) {
            var category = known.get(key(p.description()));
            if (!p.stay() && category != null) {
                store.setCategory(invoiceId, p.line(), category);
            }
        }
    }

    private static String key(String description) {
        return description.strip().replaceAll("\\s+", " ").toLowerCase(Locale.GERMAN);
    }

    /** The sender's display name, else the address. */
    private static String providerName(MailContent mail, byte[] raw) {
        var name = StatementMailImport.senderName(mail, raw);
        if (name == null || name.isBlank()) {
            name = mail.sender() == null || mail.sender().isBlank() ? "Unbekannt" : mail.sender();
        }
        name = name.strip();
        return name.length() > 128 ? name.substring(0, 128) : name;
    }

    private static Handled handled(String result, String detail, String provider, String number, Long id) {
        return new Handled(result, detail, KIND, provider, number, null, ServiceInvoiceService.DOCUMENT_TYPE, id,
                null, MailRecognizer.Source.RULE.name());
    }
}
