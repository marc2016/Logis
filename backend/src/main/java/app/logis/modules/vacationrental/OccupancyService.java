package app.logis.modules.vacationrental;

import app.logis.core.modules.ConditionalOnLogisModule;
import app.logis.core.realestate.UnitUsage;
import app.logis.core.sharing.ShareRole;
import app.logis.core.web.ApiException;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** Calendar and yearly overview, derived from bookings and statements. */
@Service
@Transactional(readOnly = true)
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
class OccupancyService {

    private final BookingRepository bookings;
    private final StatementRepository statements;
    private final StatementLineRepository lines;
    private final BookingService bookingService;
    private final RentalAccess access;
    private final OwnerLabelStore labels;

    OccupancyService(BookingRepository bookings, StatementRepository statements, StatementLineRepository lines,
            BookingService bookingService, RentalAccess access, OwnerLabelStore labels) {
        this.labels = labels;
        this.bookings = bookings;
        this.statements = statements;
        this.lines = lines;
        this.bookingService = bookingService;
        this.access = access;
    }

    record CalendarBooking(Long id, LocalDate arrival, LocalDate departure, BookingStatus status, String guestName,
            String externalRef, ReviewState reviewState, BookingKind kind, boolean cancellationReported,
            List<String> labels) {
    }

    record CalendarUnit(Long id, String name, boolean archived, boolean canEdit, List<CalendarBooking> bookings) {
    }

    /** One year from {@code from} (December of the previous year) to {@code to} (January of the next year). */
    record Calendar(Long propertyId, String propertyName, int year, YearMonth from, YearMonth to,
            List<CalendarUnit> units) {
    }

    /** {@code nights} and {@code occupancy} count guest stays only; owner uses are in {@code ownerNights}. */
    record MonthFigures(int month, int nights, int occupancy, int ownerNights,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal settledNet,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal plannedRent) {
    }

    /** Owner-use nights of a label in the year; {@code label} null for owner uses without a label. */
    record LabelNights(String label, int nights) {
    }

    record Overview(Long unitId, int year, List<MonthFigures> months, MonthFigures total,
            List<LabelNights> ownerLabels) {
    }

    /**
     * Rows: the property's vacation rental units visible to the user; bars: stays that are not cancelled and
     * overlap the year with its neighbouring months.
     */
    Calendar calendar(Long userId, Long propertyId, int year) {
        var from = YearMonth.of(year - 1, 12);
        var to = YearMonth.of(year + 1, 1);
        var roles = access.visibleUnits(userId);
        var units = access.summaries(roles.keySet()).values().stream()
                .filter(u -> u.propertyId().equals(propertyId) && u.usage() == UnitUsage.VACATION_RENTAL)
                .sorted(Comparator.comparing(u -> u.name().toLowerCase()))
                .toList();
        if (units.isEmpty()) {
            throw ApiException.notFound("Objekt nicht gefunden");
        }
        var unitIds = units.stream().map(u -> u.id()).toList();
        var found = bookings.findForUnits(unitIds, from.atDay(1), to.atEndOfMonth()).stream()
                .filter(b -> !b.isCancelled())
                .map(b -> b.getId())
                .toList();
        var byUnit = bookingService.details(found, roles).stream()
                .collect(Collectors.groupingBy(d -> d.booking().getUnitId()));
        var rows = units.stream()
                .map(u -> new CalendarUnit(u.id(), u.name(), u.archived() || u.propertyArchived(),
                        RentalAccess.canEdit(roles.get(u.id())),
                        byUnit.getOrDefault(u.id(), List.of()).stream()
                                .sorted(Comparator.comparing(d -> d.booking().getArrival()))
                                .map(d -> new CalendarBooking(d.booking().getId(), d.booking().getArrival(),
                                        d.booking().getDeparture(), d.status(), d.guest().name(),
                                        d.booking().getExternalRef(), d.booking().getReviewState(),
                                        d.booking().getKind(), d.booking().getProposal() != null
                                                && d.booking().getProposal().type()
                                                        == BookingProposal.Type.CANCELLATION, d.labels()))
                                .toList()))
                .toList();
        return new Calendar(propertyId, units.getFirst().propertyName(), year, from, to, rows);
    }

    Overview overview(Long userId, Long unitId, int year) {
        access.require(unitId, userId, ShareRole.VIEWER, BookingService.UNIT_NOT_FOUND);
        return compute(unitId, year);
    }

    /** Year totals of one unit in the comparison „Alle Einheiten“, labelled with its property. */
    record UnitTotal(Long unitId, String unitName, Long propertyId, String propertyName, boolean propertyMultiUnit,
            boolean archived, MonthFigures total) {
    }

    /**
     * Year totals of every vacation rental unit the user can see, across properties (design D4 of
     * occupancy-charts). Archived units only appear with figures in that year.
     */
    List<UnitTotal> unitsOverview(Long userId, int year) {
        var visible = access.visibleUnits(userId).keySet();
        return access.summaries(visible).values().stream()
                .filter(u -> u.usage() == UnitUsage.VACATION_RENTAL)
                .map(u -> new UnitTotal(u.id(), u.name(), u.propertyId(), u.propertyName(), u.propertyMultiUnit(),
                        u.archived() || u.propertyArchived(), compute(u.id(), year).total()))
                .filter(t -> !t.archived() || hasFigures(t.total()))
                .sorted(java.util.Comparator.comparing((UnitTotal t) -> t.propertyName().toLowerCase())
                        .thenComparing(t -> t.unitName().toLowerCase()))
                .toList();
    }

    private static boolean hasFigures(MonthFigures f) {
        return f.nights() > 0 || f.ownerNights() > 0 || f.settledNet().signum() != 0 || f.plannedRent().signum() != 0;
    }

    /** The yearly overview of one unit; the caller has checked access. */
    private Overview compute(Long unitId, int year) {
        var nights = new int[12];
        var ownerNights = new int[12];
        var settled = zeros();
        var planned = zeros();

        var stays = bookings.findForUnits(List.of(unitId), LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
        var settledIds = lines.findByBookingIdIn(stays.stream().map(Booking::getId).toList()).stream()
                .map(StatementLine::getBookingId).collect(Collectors.toSet());
        var labelsByBooking = labels.ofBookings(stays.stream().filter(b -> b.isOwnerUse() && !b.isCancelled())
                .map(Booking::getId).toList());
        var nightsByLabel = new java.util.LinkedHashMap<String, Integer>();
        for (var b : stays) {
            if (b.isCancelled()) {
                continue;
            }
            var perMonth = Occupancy.nightsPerMonth(b.getArrival(), b.getDeparture(), year);
            if (b.isOwnerUse()) {
                var inYear = java.util.Arrays.stream(perMonth).sum();
                var own = labelsByBooking.getOrDefault(b.getId(), List.of());
                if (inYear > 0) {
                    (own.isEmpty() ? java.util.Collections.<String>singletonList(null) : own)
                            .forEach(l -> nightsByLabel.merge(l, inYear, Integer::sum));
                }
            }
            var target = b.isOwnerUse() ? ownerNights : nights;
            for (int m = 0; m < 12; m++) {
                target[m] += perMonth[m];
            }
            if (!settledIds.contains(b.getId()) && b.getExpectedRent() != null && b.getArrival().getYear() == year) {
                var m = b.getArrival().getMonthValue() - 1;
                planned.set(m, planned.get(m).add(b.getExpectedRent()));
            }
        }
        var inYear = statements.findForUnitsInPeriod(List.of(unitId), LocalDate.of(year, 1, 1),
                LocalDate.of(year, 12, 31));
        var dateByStatement = inYear.stream().collect(Collectors.toMap(Statement::getId, Statement::getStatementDate));
        for (var line : lines.findByStatementIdIn(dateByStatement.keySet())) {
            var m = dateByStatement.get(line.getStatementId()).getMonthValue() - 1;
            settled.set(m, settled.get(m).add(line.net()));
        }

        var months = new ArrayList<MonthFigures>();
        for (int m = 0; m < 12; m++) {
            var days = YearMonth.of(year, m + 1).lengthOfMonth();
            months.add(new MonthFigures(m + 1, nights[m], Occupancy.rate(nights[m], days), ownerNights[m],
                    settled.get(m),
                    planned.get(m)));
        }
        var totalNights = months.stream().mapToInt(MonthFigures::nights).sum();
        var total = new MonthFigures(0, totalNights, Occupancy.rate(totalNights, Occupancy.daysInYear(year)),
                months.stream().mapToInt(MonthFigures::ownerNights).sum(),
                settled.stream().reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add),
                planned.stream().reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add));
        var ownerLabels = nightsByLabel.entrySet().stream()
                .map(e -> new LabelNights(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingInt(LabelNights::nights).reversed()
                        .thenComparing(l -> l.label() == null ? "\uffff" : l.label().toLowerCase()))
                .toList();
        return new Overview(unitId, year, months, total, ownerLabels);
    }

    private static List<BigDecimal> zeros() {
        var list = new ArrayList<BigDecimal>();
        for (int m = 0; m < 12; m++) {
            list.add(BigDecimal.ZERO.setScale(2));
        }
        return list;
    }
}
