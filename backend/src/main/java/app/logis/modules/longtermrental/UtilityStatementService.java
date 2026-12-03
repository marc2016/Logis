package app.logis.modules.longtermrental;

import app.logis.core.documents.Documents;
import app.logis.core.modules.ConditionalOnLogisModule;
import app.logis.core.realestate.AllocableCosts;
import app.logis.core.realestate.AllocableCosts.PropertyBasis;
import app.logis.core.realestate.CostAllocation;
import app.logis.core.realestate.UnitAccess;
import app.logis.core.realestate.UnitSummary;
import app.logis.core.realestate.UnitUsage;
import app.logis.core.sharing.ShareRole;
import app.logis.core.web.ApiException;
import app.logis.modules.longtermrental.UtilityStatementStore.State;
import app.logis.modules.longtermrental.UtilityStatementStore.Statement;
import app.logis.shared.GermanTime;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Utility statements of a property (spec utility-statements). Visible with any role on the property or one of its
 * units; started, settled and cancelled with at least EDITOR on the property.
 */
@Service
@ConditionalOnLogisModule(LongTermRentalConfiguration.MODULE_ID)
class UtilityStatementService {

    static final String NOT_FOUND = "Nebenkostenabrechnung nicht gefunden";
    static final String PROPERTY_NOT_FOUND = "Objekt nicht gefunden";
    static final String OVERLAP = "Für diesen Zeitraum gibt es bereits eine Nebenkostenabrechnung";
    static final String NO_RENTAL_UNIT = "Das Objekt hat keine Einheit mit Dauermiete.";
    static final String NOT_DRAFT = "Die Nebenkostenabrechnung ist bereits abgerechnet";
    static final String NOT_SETTLED = "Die Nebenkostenabrechnung ist nicht abgerechnet";

    /** A cost line as shown: live in a draft, frozen once settled. */
    record Line(Long costId, LocalDate date, String label, BigDecimal amount, CostAllocation allocation, Long unitId,
            String unitName, BigDecimal ownerShare, app.logis.core.realestate.Meters.Kind meterKind, Integer baseShare) {
    }

    record TenancyResult(Long tenancyId, Long unitId, String unitName, List<String> tenants, LocalDate start,
            LocalDate end, Integer occupants, int days, Map<Long, BigDecimal> shares, BigDecimal share,
            BigDecimal advances, BigDecimal result, Long documentId, java.time.Instant sentAt, String sentTo,
            List<String> emails, List<String> withoutEmail) {
    }

    /** The statement after sending, with what could not be sent per tenancy. */
    record Sent(View view, List<String> problems) {
    }

    /** {@code results}: only those of tenancies the user may see. */
    record View(Statement statement, PropertyBasis property, List<Line> costs, List<TenancyResult> results,
            List<String> missing, List<String> hints) {

        boolean canEdit() {
            return property.canEdit();
        }
    }

    record Summary(Statement statement, String propertyName, boolean canEdit) {
    }

    record PropertyOption(Long id, String name) {
    }

    private final UtilityStatementStore store;
    private final TenancyStore tenancies;
    private final AllocableCosts allocable;
    private final UnitAccess units;
    private final Documents documents;
    private final Clock clock;
    private final app.logis.core.mail.MailSender mail;
    private final app.logis.core.users.UserContacts contacts;
    private final app.logis.core.realestate.Meters meters;

    UtilityStatementService(UtilityStatementStore store, TenancyStore tenancies, AllocableCosts allocable,
            UnitAccess units, Documents documents, Clock clock, app.logis.core.mail.MailSender mail,
            app.logis.core.users.UserContacts contacts, app.logis.core.realestate.Meters meters) {
        this.meters = meters;
        this.mail = mail;
        this.contacts = contacts;
        this.store = store;
        this.tenancies = tenancies;
        this.allocable = allocable;
        this.units = units;
        this.documents = documents;
        this.clock = clock;
    }

    // --- Reading ----------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    List<Summary> list(Long userId) {
        var properties = visibleProperties(userId);
        var bases = new LinkedHashMap<Long, PropertyBasis>();
        return store.ofProperties(properties.keySet()).stream().map(s -> {
            var basis = bases.computeIfAbsent(s.propertyId(), id -> allocable.property(id, userId).orElse(null));
            return basis == null ? null : new Summary(s, basis.name(), basis.canEdit());
        }).filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparing((Summary s) -> s.propertyName().toLowerCase())
                        .thenComparing(s -> s.statement().from(), Comparator.reverseOrder()))
                .toList();
    }

    /** Properties with a long-term unit on which the user may start a statement. */
    @Transactional(readOnly = true)
    List<PropertyOption> startable(Long userId) {
        return visibleProperties(userId).keySet().stream()
                .map(id -> allocable.property(id, userId).orElse(null))
                .filter(p -> p != null && p.canEdit() && hasRentalUnit(p))
                .map(p -> new PropertyOption(p.id(), p.name()))
                .sorted(Comparator.comparing(p -> p.name().toLowerCase())).toList();
    }

    @Transactional(readOnly = true)
    View get(Long userId, Long id) {
        var statement = store.byId(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        var property = allocable.property(statement.propertyId(), userId)
                .orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        return view(statement, property);
    }

    // --- Writing ----------------------------------------------------------------------------------

    @Transactional
    View start(Long userId, Long propertyId, LocalDate from, LocalDate to) {
        var property = propertyId == null ? null : allocable.property(propertyId, userId).orElse(null);
        if (property == null) {
            throw ApiException.notFound(PROPERTY_NOT_FOUND);
        }
        requireEditor(property);
        if (!hasRentalUnit(property)) {
            throw ApiException.badRequest(NO_RENTAL_UNIT);
        }
        if (from == null && to == null) {
            var lastYear = GermanTime.today(clock).getYear() - 1;
            from = LocalDate.of(lastYear, 1, 1);
            to = LocalDate.of(lastYear, 12, 31);
        }
        if (from == null || to == null) {
            throw ApiException.badRequest("Bitte Beginn und Ende des Zeitraums angeben.");
        }
        if (to.isBefore(from)) {
            throw ApiException.badRequest("Das Ende liegt vor dem Beginn");
        }
        if (to.isAfter(from.plusYears(1).minusDays(1))) {
            throw ApiException.badRequest("Der Zeitraum darf höchstens ein Jahr umfassen.");
        }
        Long id;
        try {
            id = store.insert(propertyId, from, to);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict(OVERLAP);
        }
        return get(userId, id);
    }

    @Transactional
    View settle(Long userId, Long id) {
        var view = get(userId, id);
        requireEditor(view.property());
        if (view.statement().state() != State.DRAFT) {
            throw ApiException.conflict(NOT_DRAFT);
        }
        if (!view.missing().isEmpty()) {
            throw ApiException.conflict("Es fehlen noch Angaben: " + String.join(", ", view.missing()));
        }
        var statement = view.statement();
        var calculation = calculate(statement, view.property());
        var today = GermanTime.today(clock);
        if (!store.settle(id, today)) {
            throw ApiException.conflict(NOT_DRAFT);
        }
        var lineIds = new LinkedHashMap<Long, Long>();
        for (int i = 0; i < calculation.costs().size(); i++) {
            var line = calculation.costs().get(i);
            lineIds.put(line.cost().id(), store.insertCost(id, i, line));
        }
        var settled = new Statement(statement.id(), statement.propertyId(), statement.from(), statement.to(),
                State.SETTLED, today, statement.version() + 1);
        var unitNames = unitNames(view.property());
        var tenants = tenancies.tenants(calculation.results().stream()
                .map(UtilityCalculation.TenancyResult::tenancyId).toList());
        var rows = tenancies.ofUnits(calculation.results().stream().map(UtilityCalculation.TenancyResult::unitId)
                .distinct().toList()).stream().collect(Collectors.toMap(TenancyStore.Tenancy::id, Function.identity()));
        for (var r : calculation.results()) {
            var resultId = store.insertResult(id, r);
            r.shares().forEach((costId, amount) -> store.insertShare(resultId, lineIds.get(costId), amount));
            var tenancy = rows.get(r.tenancyId());
            var names = tenancy.tenantsDeleted() ? List.<String>of()
                    : tenants.getOrDefault(r.tenancyId(), List.of()).stream().map(TenancyStore.Tenant::name).toList();
            var pdf = UtilityStatementPdf.render(new UtilityStatementPdf.Data(view.property(),
                    unitNames.get(r.unitId()), names, settled, calculation.costs(), unitNames, r));
            var documentId = documents.store(TenancyDocumentOwner.TYPE, r.tenancyId(),
                    "Nebenkostenabrechnung " + UtilityCalculation.periodLabel(statement.from(), statement.to())
                            .replace(" – ", " bis ") + ".pdf", "application/pdf", pdf, "UTILITY_STATEMENT");
            store.setDocument(resultId, documentId);
        }
        return get(userId, id);
    }

    @Transactional
    View cancel(Long userId, Long id) {
        var view = get(userId, id);
        requireEditor(view.property());
        if (view.statement().state() != State.SETTLED) {
            throw ApiException.conflict(NOT_SETTLED);
        }
        for (var r : store.results(id)) {
            if (r.documentId() != null) {
                documents.delete(TenancyDocumentOwner.TYPE, r.tenancyId(), r.documentId());
            }
        }
        if (!store.unsettle(id)) {
            throw ApiException.conflict(NOT_SETTLED);
        }
        return get(userId, id);
    }

    @Transactional
    void delete(Long userId, Long id) {
        var view = get(userId, id);
        requireEditor(view.property());
        if (!store.deleteDraft(id)) {
            throw ApiException.conflict(NOT_DRAFT);
        }
    }

    // --- Helpers ----------------------------------------------------------------------------------

    private View view(Statement statement, PropertyBasis property) {
        var unitNames = unitNames(property);
        var visibleUnits = visibleUnits(property);
        List<Line> lines;
        List<TenancyResult> results;
        List<String> missing;
        List<String> hints;
        if (statement.state() == State.SETTLED) {
            lines = store.costs(statement.id()).stream().map(c -> new Line(c.costId(), c.date(), c.label(), c.amount(),
                    c.allocation(), c.unitId(), c.unitId() == null ? null : unitNames.get(c.unitId()), c.ownerShare(), c.meterKind(), c.baseShare()))
                    .toList();
            var frozen = store.results(statement.id()).stream().filter(r -> visibleUnits.contains(r.unitId())).toList();
            var rows = tenancyRows(frozen.stream().map(UtilityStatementStore.Result::tenancyId).toList(),
                    frozen.stream().map(UtilityStatementStore.Result::unitId).distinct().toList());
            results = frozen.stream().map(r -> result(rows.get(r.tenancyId()), unitNames, r.days(), r.shares(),
                    r.share(), r.advances(), r.result(), r.documentId(), r.sentAt(), r.sentTo())).toList();
            missing = List.of();
            hints = List.of();
        } else {
            var calculation = calculate(statement, property);
            lines = calculation.costs().stream().map(l -> {
                var c = l.cost();
                return new Line(c.id(), c.date(), c.label(), c.amount(), c.allocation(), c.unitId(),
                        c.unitId() == null ? null : unitNames.get(c.unitId()), l.ownerShare(), c.meterKind(),
                        c.baseShare());
            }).toList();
            var visible = calculation.results().stream().filter(r -> visibleUnits.contains(r.unitId())).toList();
            var rows = tenancyRows(visible.stream().map(UtilityCalculation.TenancyResult::tenancyId).toList(),
                    visible.stream().map(UtilityCalculation.TenancyResult::unitId).distinct().toList());
            results = visible.stream().map(r -> result(rows.get(r.tenancyId()), unitNames, r.days(), r.shares(),
                    r.share(), r.advances(), r.result(), null, null, null)).toList();
            missing = calculation.missing();
            hints = calculation.hints();
        }
        return new View(statement, property, lines, results, missing, hints);
    }

    /** {@code emails}: addresses of the tenants; {@code withoutEmail}: names of tenants without one. */
    private record TenancyRow(TenancyStore.Tenancy tenancy, List<String> tenants, List<String> emails,
            List<String> withoutEmail) {
    }

    private Map<Long, TenancyRow> tenancyRows(List<Long> tenancyIds, List<Long> unitIds) {
        var tenants = tenancies.tenants(tenancyIds);
        var result = new LinkedHashMap<Long, TenancyRow>();
        for (var t : tenancies.ofUnits(unitIds)) {
            if (tenancyIds.contains(t.id())) {
                var own = t.tenantsDeleted() ? List.<TenancyStore.Tenant>of() : tenants.getOrDefault(t.id(), List.of());
                result.put(t.id(), new TenancyRow(t, own.stream().map(TenancyStore.Tenant::name).toList(),
                        own.stream().map(TenancyStore.Tenant::email).filter(e -> e != null && !e.isBlank()).toList(),
                        own.stream().filter(x -> x.email() == null || x.email().isBlank())
                                .map(TenancyStore.Tenant::name).toList()));
            }
        }
        return result;
    }

    private static TenancyResult result(TenancyRow row, Map<Long, String> unitNames, int days,
            Map<Long, BigDecimal> shares, BigDecimal share, BigDecimal advances, BigDecimal result, Long documentId,
            java.time.Instant sentAt, String sentTo) {
        var t = row.tenancy();
        return new TenancyResult(t.id(), t.unitId(), unitNames.get(t.unitId()), row.tenants(), t.startDate(),
                t.endDate(), t.occupants(), days, shares, share, advances, result, documentId, sentAt, sentTo,
                row.emails(), row.withoutEmail());
    }

    // --- Sending (change utility-statement-mail) ---------------------------------------------------

    static final String NO_MAIL = "Für den Versand bitte zuerst den Mailserver einrichten.";

    /** Mails the PDF of each chosen visible tenancy (all if empty) to its tenants, with a copy to the sender. */
    @Transactional
    Sent send(Long userId, Long id, List<Long> tenancyIds) {
        var view = get(userId, id);
        requireEditor(view.property());
        if (view.statement().state() != State.SETTLED) {
            throw ApiException.conflict(NOT_SETTLED);
        }
        if (!mail.configured()) {
            throw ApiException.conflict(NO_MAIL);
        }
        var copy = contacts.ownEmail(userId);
        var period = UtilityCalculation.periodLabel(view.statement().from(), view.statement().to());
        var frozen = store.results(id);
        var problems = new java.util.ArrayList<String>();
        for (var r : view.results()) {
            if (tenancyIds != null && !tenancyIds.isEmpty() && !tenancyIds.contains(r.tenancyId())) {
                continue;
            }
            var label = r.tenants().isEmpty() ? r.unitName() : String.join(", ", r.tenants());
            if (r.emails().isEmpty()) {
                problems.add(label + ": keine E-Mail-Adresse");
                continue;
            }
            var stored = frozen.stream().filter(f -> f.tenancyId().equals(r.tenancyId())).findFirst().orElseThrow();
            var pdf = documents.contents(TenancyDocumentOwner.TYPE, r.tenancyId(), "application/pdf").stream()
                    .filter(d -> d.id().equals(stored.documentId())).findFirst().orElse(null);
            if (pdf == null) {
                problems.add(label + ": PDF fehlt");
                continue;
            }
            try {
                mail.send(new app.logis.core.mail.MailSender.Message(r.emails(),
                        copy.filter(c -> !r.emails().contains(c)).map(List::of).orElse(List.of()),
                        "Nebenkostenabrechnung " + period, text(view.property(), r, period),
                        List.of(new app.logis.core.mail.MailSender.Attachment(pdf.fileName(), "application/pdf",
                                pdf.content()))));
                store.markSent(stored.id(), clock.instant(), String.join(", ", r.emails()));
            } catch (app.logis.core.mail.MailSender.MailSendException ex) {
                problems.add(label + ": Versand fehlgeschlagen");
            }
        }
        return new Sent(get(userId, id), problems);
    }

    private static String text(PropertyBasis property, TenancyResult r, String period) {
        var amount = UtilityStatementPdf.money(r.result().abs());
        var outcome = r.result().signum() > 0 ? "eine Nachzahlung von " + amount
                : r.result().signum() < 0 ? "ein Guthaben von " + amount : "kein offener Betrag";
        var greeting = r.tenants().isEmpty() ? "Guten Tag" : "Guten Tag " + String.join(", ", r.tenants());
        var place = property.multiUnit() ? property.name() + " · " + r.unitName() : property.name();
        return """
                %s,

                anbei erhalten Sie die Nebenkostenabrechnung %s für %s.
                Das Ergebnis ist %s. Alle Einzelheiten stehen in der angehängten PDF-Datei.

                Mit freundlichen Grüßen
                %s
                """.formatted(greeting, period, place, outcome,
                property.landlord() == null ? "" : property.landlord());
    }

    private UtilityCalculation.Result calculate(Statement statement, PropertyBasis property) {
        var longTerm = property.units().stream().filter(u -> u.usage() == UnitUsage.LONG_TERM_RENTAL)
                .map(AllocableCosts.UnitBasis::id).toList();
        var rows = tenancies.ofUnits(longTerm).stream()
                .filter(t -> UtilityCalculation.days(statement.from(), statement.to(), t.startDate(), t.endDate()) > 0)
                .toList();
        var ids = rows.stream().map(TenancyStore.Tenancy::id).toList();
        var terms = tenancies.rentTerms(ids);
        var tenants = tenancies.tenants(ids);
        var unitNames = unitNames(property);
        var rented = new HashSet<Long>();
        rows.forEach(t -> rented.add(t.unitId()));
        // Archived units count only while they were let in the period.
        var calcUnits = property.units().stream().filter(u -> !u.archived() || rented.contains(u.id()))
                .map(u -> new UtilityCalculation.Unit(u.id(), u.name(), u.usage() == UnitUsage.LONG_TERM_RENTAL,
                        u.livingArea()))
                .toList();
        var calcTenancies = rows.stream().map(t -> {
            var names = t.tenantsDeleted() ? List.<String>of()
                    : tenants.getOrDefault(t.id(), List.of()).stream().map(TenancyStore.Tenant::name).toList();
            var label = unitNames.get(t.unitId()) + (names.isEmpty() ? "" : ", " + String.join(", ", names));
            return new UtilityCalculation.Tenancy(t.id(), t.unitId(), t.startDate(), t.endDate(), t.occupants(),
                    terms.getOrDefault(t.id(), List.of()), label);
        }).toList();
        var costs = allocable.of(property.id(), statement.from(), statement.to()).stream()
                .map(c -> new UtilityCalculation.Cost(c.id(), c.date(), c.label(), c.amount(), c.allocation(),
                        c.unitId(), c.meterKind(), c.baseShare()))
                .toList();
        // Consumption per meter kind of the costs „nach Verbrauch“ (change consumption-costs).
        var kinds = costs.stream().filter(c -> c.allocation() == CostAllocation.CONSUMPTION)
                .map(UtilityCalculation.Cost::meterKind).distinct().toList();
        var consumption = new java.util.LinkedHashMap<app.logis.core.realestate.Meters.Kind,
                ConsumptionReader.Consumption>();
        var missing = new java.util.ArrayList<String>();
        var hints = new java.util.ArrayList<String>();
        if (!kinds.isEmpty()) {
            var meterList = meters.ofProperty(property.id());
            for (var kind : kinds) {
                var reading = ConsumptionReader.read(kind, statement.from(), statement.to(), meterList, calcUnits,
                        calcTenancies);
                consumption.put(kind, reading.consumption());
                missing.addAll(reading.missing());
                hints.addAll(reading.hints());
            }
        }
        var result = UtilityCalculation.compute(statement.from(), statement.to(), calcUnits, calcTenancies, costs,
                consumption);
        missing.addAll(0, result.missing());
        return new UtilityCalculation.Result(result.costs(), result.results(), missing, hints);
    }

    private Map<Long, ShareRole> visibleProperties(Long userId) {
        var roles = units.units(userId, ShareRole.VIEWER);
        var result = new LinkedHashMap<Long, ShareRole>();
        for (UnitSummary u : units.summaries(roles.keySet()).values()) {
            result.putIfAbsent(u.propertyId(), roles.get(u.id()));
        }
        return result;
    }

    private static Set<Long> visibleUnits(PropertyBasis property) {
        if (property.role().isPresent()) {
            return property.units().stream().map(AllocableCosts.UnitBasis::id).collect(Collectors.toSet());
        }
        return property.unitRoles().keySet();
    }

    private static Map<Long, String> unitNames(PropertyBasis property) {
        var names = new LinkedHashMap<Long, String>();
        property.units().forEach(u -> names.put(u.id(), u.name()));
        return names;
    }

    private static boolean hasRentalUnit(PropertyBasis property) {
        return property.units().stream().anyMatch(u -> u.usage() == UnitUsage.LONG_TERM_RENTAL && !u.archived());
    }

    private static void requireEditor(PropertyBasis property) {
        if (!property.canEdit()) {
            throw ApiException.forbidden(TenancyService.FORBIDDEN);
        }
    }
}
