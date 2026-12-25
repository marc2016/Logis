package app.logis.modules.vacationrental;

import app.logis.core.auth.LogisPrincipal;
import app.logis.core.modules.ConditionalOnLogisModule;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Service invoices: list, review, confirm, discard, reopen (spec service-invoices). */
@RestController
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
class ServiceInvoiceController {

    private static final String BASE = "/api/vacationrental/invoices";

    private final ServiceInvoiceService service;

    ServiceInvoiceController(ServiceInvoiceService service) {
        this.service = service;
    }

    record UnitView(Long id, String name, String propertyName, boolean propertyMultiUnit) {
    }

    record SummaryView(Long id, String provider, String number, LocalDate date,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal gross, String state, boolean sumDiffers,
            UnitView unit) {

        static SummaryView of(ServiceInvoiceService.Summary s) {
            var i = s.invoice();
            return new SummaryView(i.id(), i.provider(), i.number(), i.date(), i.gross(), i.state().name(),
                    i.sumDiffers(), unitView(s.unit()));
        }
    }

    static UnitView unitView(app.logis.core.realestate.UnitSummary u) {
        return u == null ? null : new UnitView(u.id(), u.name(), u.propertyName(), u.propertyMultiUnit());
    }

    record PositionView(int line, int position, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal quantity,
            String description, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal net, LocalDate stayFrom,
            LocalDate stayTo, Long categoryId, Long suggestedCategoryId) {
    }

    record StayView(LocalDate from, LocalDate to, Long bookingId, String guest,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal net, List<Integer> lines) {
    }

    record CostView(Long costId, Long bookingId, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount) {
    }

    record DetailsView(Long id, String provider, String number, LocalDate date,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal net,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal vatRate,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal vat,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal gross, boolean sumDiffers, String state,
            long version, UnitView unit, List<PositionView> positions, List<StayView> stays, List<String> notes,
            List<CostView> costs, Long documentId) {

        static DetailsView of(ServiceInvoiceService.Details d) {
            var i = d.invoice();
            return new DetailsView(i.id(), i.provider(), i.number(), i.date(), i.net(), i.vatRate(), i.vat(),
                    i.gross(), i.sumDiffers(), i.state().name(), i.version(), unitView(d.unit()),
                    d.positions().stream().map(p -> new PositionView(p.line(), p.position(), p.quantity(),
                            p.description(), p.net(), p.stayFrom(), p.stayTo(), p.categoryId(),
                            d.suggestions().get(p.line()))).toList(),
                    d.stays().stream().map(s -> new StayView(s.from(), s.to(), s.bookingId(), s.guest(), s.net(),
                            s.lines())).toList(),
                    d.notes(),
                    d.costs().stream().map(c -> new CostView(c.costId(), c.bookingId(), c.amount())).toList(),
                    d.documentId());
        }
    }

    record UnitRequest(Long unitId, Long version) {
    }

    record VersionRequest(Long version) {
    }

    record ConfirmRequest(Long version, Map<Integer, Long> categories) {
    }

    record BookingCostView(Long invoiceId, String invoiceNumber, String provider, LocalDate invoiceDate,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount) {
    }

    record BookingCostsView(@JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal total,
            List<BookingCostView> items) {
    }

    @GetMapping(BASE)
    List<SummaryView> list(@AuthenticationPrincipal LogisPrincipal me) {
        return service.list(me.userId()).stream().map(SummaryView::of).toList();
    }

    @GetMapping(BASE + "/{id}")
    DetailsView get(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return DetailsView.of(service.get(me.userId(), id));
    }

    @PutMapping(BASE + "/{id}/unit")
    DetailsView unit(@PathVariable Long id, @RequestBody UnitRequest request,
            @AuthenticationPrincipal LogisPrincipal me) {
        return DetailsView.of(service.setUnit(me.userId(), id, request.version(), request.unitId()));
    }

    @PostMapping(BASE + "/{id}/confirm")
    DetailsView confirm(@PathVariable Long id, @RequestBody ConfirmRequest request,
            @AuthenticationPrincipal LogisPrincipal me) {
        return DetailsView.of(service.confirm(me.userId(), id, request.version(), request.categories()));
    }

    @PostMapping(BASE + "/{id}/discard")
    DetailsView discard(@PathVariable Long id, @RequestBody VersionRequest request,
            @AuthenticationPrincipal LogisPrincipal me) {
        return DetailsView.of(service.discard(me.userId(), id, request.version()));
    }

    @PostMapping(BASE + "/{id}/reopen")
    DetailsView reopen(@PathVariable Long id, @RequestBody VersionRequest request,
            @AuthenticationPrincipal LogisPrincipal me) {
        return DetailsView.of(service.reopen(me.userId(), id, request.version()));
    }

    @GetMapping("/api/vacationrental/bookings/{id}/invoice-costs")
    BookingCostsView bookingCosts(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        var costs = service.ofBooking(me.userId(), id);
        return new BookingCostsView(costs.total(), costs.items().stream().map(c -> new BookingCostView(c.invoiceId(),
                c.invoiceNumber(), c.provider(), c.invoiceDate(), c.amount())).toList());
    }
}
