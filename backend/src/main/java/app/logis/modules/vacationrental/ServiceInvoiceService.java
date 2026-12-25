package app.logis.modules.vacationrental;

import app.logis.core.documents.Documents;
import app.logis.core.ledger.Categories;
import app.logis.core.realestate.PropertyCosts;
import app.logis.core.realestate.UnitSummary;
import app.logis.core.sharing.ShareRole;
import app.logis.core.web.ApiException;
import app.logis.modules.vacationrental.ServiceInvoiceStore.Invoice;
import app.logis.modules.vacationrental.ServiceInvoiceStore.Position;
import app.logis.modules.vacationrental.ServiceInvoiceStore.State;
import app.logis.core.modules.ConditionalOnLogisModule;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Review of service invoices (spec service-invoices; design D3, D4): unit, matching with bookings, categories, and
 * confirming into costs of the unit. Every invoice needs EDITOR on its unit; without unit only its mail's owner sees
 * it.
 */
@Service
@Transactional
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
class ServiceInvoiceService {

    static final String DOCUMENT_TYPE = "vacationrental.invoice";
    static final String NOT_FOUND = "Rechnung nicht gefunden";
    static final String STALE = "Die Rechnung wurde inzwischen geändert";
    static final String NO_STAY = "kein Aufenthalt in Logis";
    static final String NO_CLEANING = "ohne Reinigung in dieser Rechnung";
    static final String NOT_OPEN = "Die Rechnung ist nicht mehr zu prüfen.";
    static final String CHOOSE_UNIT = "Bitte zuerst die Einheit wählen.";
    static final String CHOOSE_CATEGORY = "Bitte für jede Position eine Kategorie wählen.";
    static final String NEGATIVE = "Positionen mit negativer Summe lassen sich nicht als Kosten erfassen.";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final ServiceInvoiceStore store;
    private final RentalAccess access;
    private final BookingRepository bookings;
    private final PropertyCosts costs;
    private final Documents documents;
    private final Categories categories;

    ServiceInvoiceService(ServiceInvoiceStore store, RentalAccess access, BookingRepository bookings,
            PropertyCosts costs, Documents documents, Categories categories) {
        this.store = store;
        this.access = access;
        this.bookings = bookings;
        this.costs = costs;
        this.documents = documents;
        this.categories = categories;
    }

    /** One line of a stay: the positions of one period, with the booking of that period if there is one. */
    record Stay(LocalDate from, LocalDate to, Long bookingId, String guest, BigDecimal net, List<Integer> lines) {
    }

    record Details(Invoice invoice, UnitSummary unit, List<Position> positions, List<Stay> stays,
            List<String> notes, List<ServiceInvoiceStore.Cost> costs, Long documentId,
            Map<Integer, Long> suggestions) {
    }

    record Summary(Invoice invoice, UnitSummary unit) {
    }

    record BookingCosts(BigDecimal total, List<ServiceInvoiceStore.BookingCost> items) {
    }

    // --- Reading -------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    List<Summary> list(Long userId) {
        var units = editableUnits(userId);
        var invoices = store.list(units, userId);
        var summaries = access.summaries(invoices.stream().map(Invoice::unitId).filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        return invoices.stream().map(i -> new Summary(i, i.unitId() == null ? null : summaries.get(i.unitId())))
                .toList();
    }

    @Transactional(readOnly = true)
    Details get(Long userId, Long id) {
        return details(userId, require(userId, id));
    }

    @Transactional(readOnly = true)
    boolean canAccess(Long id, Long userId) {
        return store.find(id).map(i -> visible(i, userId)).orElse(false);
    }

    @Transactional(readOnly = true)
    BookingCosts ofBooking(Long userId, Long bookingId) {
        var booking = bookings.findById(bookingId).orElse(null);
        if (booking == null || !RentalAccess.canEdit(access.role(booking.getUnitId(), userId).orElse(null))) {
            return new BookingCosts(BigDecimal.ZERO.setScale(2), List.of());
        }
        var items = store.ofBooking(bookingId);
        return new BookingCosts(items.stream().map(ServiceInvoiceStore.BookingCost::amount)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add), items);
    }

    private Details details(Long userId, Invoice invoice) {
        var positions = store.positions(invoice.id());
        var unit = invoice.unitId() == null ? null
                : access.summaries(List.of(invoice.unitId())).get(invoice.unitId());
        var stays = stays(invoice, positions);
        var notes = new ArrayList<String>();
        stays.stream().filter(s -> s.bookingId() == null && invoice.unitId() != null)
                .forEach(s -> notes.add(period(s.from(), s.to()) + ": " + NO_STAY));
        if (invoice.unitId() != null) {
            var matched = stays.stream().map(Stay::bookingId).filter(Objects::nonNull).collect(Collectors.toSet());
            var month = invoicedMonth(invoice.date());
            bookings.findForUnits(List.of(invoice.unitId()), month.atDay(1).minusDays(1), month.atEndOfMonth())
                    .stream()
                    .filter(b -> guestStay(b) && YearMonth.from(b.getDeparture()).equals(month)
                            && !matched.contains(b.getId()))
                    .sorted(Comparator.comparing(Booking::getArrival))
                    .forEach(b -> notes.add(period(b.getArrival(), b.getDeparture()) + ": " + NO_CLEANING));
        }
        var pdf = documents.contents(DOCUMENT_TYPE, invoice.id(), "application/pdf").stream().findFirst()
                .map(Documents.Stored::id).orElse(null);
        return new Details(invoice, unit, positions, stays, notes, store.costs(invoice.id()), pdf,
                suggestions(userId, invoice, positions));
    }

    /** Suggested category per line of the positions of an open invoice that still need one. */
    private Map<Integer, Long> suggestions(Long userId, Invoice invoice, List<Position> positions) {
        var open = positions.stream().filter(p -> !p.stay() && p.categoryId() == null).toList();
        if (invoice.state() != State.OPEN || open.isEmpty()) {
            return Map.of();
        }
        var suggester = new InvoiceCategorySuggester(store.knownCategories(invoice.providerId(),
                editableUnits(userId)), categories.selectableExpenses());
        var result = new HashMap<Integer, Long>();
        open.forEach(p -> suggester.suggest(p.description()).ifPresent(c -> result.put(p.line(), c)));
        return result;
    }

    /** Stay positions grouped by period, in order of the invoice, each with the matching booking. */
    private List<Stay> stays(Invoice invoice, List<Position> positions) {
        var byPeriod = new LinkedHashMap<List<LocalDate>, List<Position>>();
        positions.stream().filter(Position::stay)
                .forEach(p -> byPeriod.computeIfAbsent(List.of(p.stayFrom(), p.stayTo()), k -> new ArrayList<>())
                        .add(p));
        var result = new ArrayList<Stay>();
        byPeriod.forEach((period, own) -> {
            var booking = invoice.unitId() == null ? null
                    : bookings.findByUnitIdAndArrivalAndDeparture(invoice.unitId(), period.get(0), period.get(1))
                            .stream().filter(ServiceInvoiceService::guestStay).findFirst().orElse(null);
            result.add(new Stay(period.get(0), period.get(1), booking == null ? null : booking.getId(),
                    booking == null || booking.isGuestDeleted() ? null : booking.getGuest().name(),
                    own.stream().map(Position::net).reduce(BigDecimal.ZERO, BigDecimal::add),
                    own.stream().map(Position::line).toList()));
        });
        return result;
    }

    private static boolean guestStay(Booking booking) {
        return !booking.isOwnerUse() && !booking.isCancelled();
    }

    /** The month before the invoice date if that date is in the first ten days of a month, else its month. */
    static YearMonth invoicedMonth(LocalDate date) {
        var month = YearMonth.from(date);
        return date.getDayOfMonth() <= 10 ? month.minusMonths(1) : month;
    }

    static String period(LocalDate from, LocalDate to) {
        return DATE.format(from) + " – " + DATE.format(to);
    }

    // --- Review --------------------------------------------------------------------------------

    Details setUnit(Long userId, Long id, Long version, Long unitId) {
        var invoice = require(userId, id);
        requireOpen(invoice, version);
        if (unitId == null) {
            throw ApiException.badRequest(CHOOSE_UNIT);
        }
        access.require(unitId, userId, ShareRole.EDITOR, "Einheit nicht gefunden");
        if (!store.setUnit(id, invoice.version(), unitId)) {
            throw ApiException.conflict(STALE);
        }
        store.rememberUnit(invoice.providerId(), unitId);
        return details(userId, store.find(id).orElseThrow());
    }

    /** {@code categories}: category per line of the positions that are not stays. */
    Details confirm(Long userId, Long id, Long version, Map<Integer, Long> categories) {
        var invoice = require(userId, id);
        requireOpen(invoice, version);
        if (invoice.unitId() == null) {
            throw ApiException.badRequest(CHOOSE_UNIT);
        }
        var positions = store.positions(id);
        for (var p : positions) {
            var category = categories == null ? null : categories.get(p.line());
            if (!p.stay() && category != null && !category.equals(p.categoryId())) {
                store.setCategory(id, p.line(), category);
            }
        }
        positions = store.positions(id);
        if (positions.stream().anyMatch(p -> !p.stay() && p.categoryId() == null)) {
            throw ApiException.badRequest(CHOOSE_CATEGORY);
        }
        if (!store.setState(id, invoice.version(), State.CONFIRMED)) {
            throw ApiException.conflict(STALE);
        }
        var groups = groups(invoice, positions);
        gross(invoice, groups);
        var pdf = documents.contents(DOCUMENT_TYPE, id, "application/pdf").stream().findFirst().orElse(null);
        for (var g : groups) {
            if (g.amount.signum() == 0) {
                continue;
            }
            var costId = costs.createForUnit(userId, invoice.unitId(), invoice.date(), g.amount, g.categoryId,
                    invoice.provider(), g.note);
            if (pdf != null) {
                costs.attachReceipt(costId, pdf.fileName(), "application/pdf", pdf.content());
            }
            store.addCost(id, costId, g.bookingId, g.amount);
        }
        return details(userId, store.find(id).orElseThrow());
    }

    Details discard(Long userId, Long id, Long version) {
        var invoice = require(userId, id);
        requireOpen(invoice, version);
        if (!store.setState(id, invoice.version(), State.DISCARDED)) {
            throw ApiException.conflict(STALE);
        }
        return details(userId, store.find(id).orElseThrow());
    }

    Details reopen(Long userId, Long id, Long version) {
        var invoice = require(userId, id);
        if (version == null || version != invoice.version()) {
            throw ApiException.conflict(STALE);
        }
        if (invoice.state() == State.OPEN) {
            return details(userId, invoice);
        }
        for (var cost : store.costs(id)) {
            costs.delete(userId, cost.costId());
        }
        store.deleteCosts(id);
        if (!store.setState(id, invoice.version(), State.OPEN)) {
            throw ApiException.conflict(STALE);
        }
        return details(userId, store.find(id).orElseThrow());
    }

    // --- Costs (design D3) ---------------------------------------------------------------------

    private static final class Group {
        final Long bookingId;
        final Long categoryId;
        final String note;
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal amount;

        Group(Long bookingId, Long categoryId, String note) {
            this.bookingId = bookingId;
            this.categoryId = categoryId;
            this.note = note;
        }
    }

    /** One group per booking, one for stays without booking, one per category. */
    private List<Group> groups(Invoice invoice, List<Position> positions) {
        var suffix = " · Rechnung " + invoice.number();
        var groups = new ArrayList<Group>();
        var unmatched = new ArrayList<Stay>();
        for (var stay : stays(invoice, positions)) {
            if (stay.bookingId() == null) {
                unmatched.add(stay);
                continue;
            }
            var g = new Group(stay.bookingId(), null, "Reinigung " + period(stay.from(), stay.to()) + suffix);
            g.net = stay.net();
            groups.add(g);
        }
        if (!unmatched.isEmpty()) {
            var note = "Reinigung " + unmatched.stream().map(s -> period(s.from(), s.to()))
                    .collect(Collectors.joining(", ")) + " (" + NO_STAY + ")" + suffix;
            var g = new Group(null, null, note.length() > 2000 ? note.substring(0, 2000) : note);
            g.net = unmatched.stream().map(Stay::net).reduce(BigDecimal.ZERO, BigDecimal::add);
            groups.add(g);
        }
        var byCategory = new LinkedHashMap<Long, Group>();
        for (var p : positions) {
            if (!p.stay()) {
                var g = byCategory.computeIfAbsent(p.categoryId(), c -> new Group(null, c, "Rechnung " + invoice.number()));
                g.net = g.net.add(p.net());
            }
        }
        groups.addAll(byCategory.values());
        if (groups.stream().anyMatch(g -> g.net.signum() < 0)) {
            throw ApiException.badRequest(NEGATIVE);
        }
        return groups;
    }

    /** Gross per group, rounded; if the positions add up, the rounding difference goes to the largest group. */
    private static void gross(Invoice invoice, List<Group> groups) {
        var factor = HUNDRED.add(invoice.vatRate()).divide(HUNDRED);
        groups.forEach(g -> g.amount = g.net.multiply(factor).setScale(2, RoundingMode.HALF_UP));
        if (invoice.sumDiffers() || groups.isEmpty()) {
            return;
        }
        var sum = groups.stream().map(g -> g.amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        var largest = groups.stream().max(Comparator.comparing(g -> g.amount)).orElseThrow();
        largest.amount = largest.amount.add(invoice.gross().subtract(sum));
    }

    // --- Access --------------------------------------------------------------------------------

    private Invoice require(Long userId, Long id) {
        var invoice = store.find(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!visible(invoice, userId)) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return invoice;
    }

    private boolean visible(Invoice invoice, Long userId) {
        if (invoice.unitId() == null) {
            return invoice.ownerUserId().equals(userId);
        }
        return RentalAccess.canEdit(access.role(invoice.unitId(), userId).orElse(null));
    }

    private static void requireOpen(Invoice invoice, Long version) {
        if (version == null || version != invoice.version()) {
            throw ApiException.conflict(STALE);
        }
        if (invoice.state() != State.OPEN) {
            throw ApiException.badRequest(NOT_OPEN);
        }
    }

    private java.util.Set<Long> editableUnits(Long userId) {
        var result = new HashSet<Long>();
        access.visibleUnits(userId).forEach((unit, role) -> {
            if (RentalAccess.canEdit(role)) {
                result.add(unit);
            }
        });
        return result;
    }
}
