package app.logis.modules.longtermrental;

import app.logis.core.auth.LogisPrincipal;
import app.logis.core.modules.ConditionalOnLogisModule;
import app.logis.core.realestate.CostAllocation;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Utility statements (change utility-statements, design D6). */
@RestController
@RequestMapping("/api/longtermrental/utility-statements")
@ConditionalOnLogisModule(LongTermRentalConfiguration.MODULE_ID)
class UtilityStatementController {

    record StartRequest(Long propertyId, LocalDate periodFrom, LocalDate periodTo) {
    }

    record SummaryView(Long id, Long propertyId, String propertyName, LocalDate periodFrom, LocalDate periodTo,
            String periodLabel, String state, LocalDate settledOn, boolean canEdit) {

        static SummaryView of(UtilityStatementService.Summary s) {
            var st = s.statement();
            return new SummaryView(st.id(), st.propertyId(), s.propertyName(), st.from(), st.to(),
                    UtilityCalculation.periodLabel(st.from(), st.to()), st.state().name(), st.settledOn(), s.canEdit());
        }
    }

    record CostView(Long costId, LocalDate date, String label, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
            CostAllocation allocation, Long unitId, String unitName,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal ownerShare,
            app.logis.core.realestate.Meters.Kind meterKind, Integer baseShare) {
    }

    /** {@code shares}: cost id (as string key) to the share; {@code result} positive is an additional payment. */
    record ResultView(Long tenancyId, Long unitId, String unitName, List<String> tenants, LocalDate startDate,
            LocalDate endDate, Integer occupants, int days, Map<String, String> shares,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal share,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal advances,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal result, Long documentId,
            java.time.Instant sentAt, String sentTo, List<String> emails, List<String> withoutEmail) {
    }

    record StatementView(Long id, Long propertyId, String propertyName, boolean multiUnit, LocalDate periodFrom,
            LocalDate periodTo, String periodLabel, String state, LocalDate settledOn, boolean canEdit,
            List<CostView> costs, List<ResultView> results, List<String> missing, List<String> hints) {

        static StatementView of(UtilityStatementService.View v) {
            var s = v.statement();
            var p = v.property();
            return new StatementView(s.id(), p.id(), p.name(), p.multiUnit(), s.from(), s.to(),
                    UtilityCalculation.periodLabel(s.from(), s.to()), s.state().name(), s.settledOn(), v.canEdit(),
                    v.costs().stream().map(c -> new CostView(c.costId(), c.date(), c.label(), c.amount(),
                            c.allocation(), c.unitId(), c.unitName(), c.ownerShare(), c.meterKind(), c.baseShare()))
                            .toList(),
                    v.results().stream().map(r -> {
                        var shares = new LinkedHashMap<String, String>();
                        r.shares().forEach((k, a) -> shares.put(String.valueOf(k), a.toPlainString()));
                        // Addresses are contact data: only for editors (spec tenancies).
                        return new ResultView(r.tenancyId(), r.unitId(), r.unitName(), r.tenants(), r.start(), r.end(),
                                r.occupants(), r.days(), shares, r.share(), r.advances(), r.result(), r.documentId(),
                                r.sentAt(), v.canEdit() ? r.sentTo() : null, v.canEdit() ? r.emails() : List.of(),
                                v.canEdit() ? r.withoutEmail() : List.of());
                    }).toList(),
                    v.missing(), v.hints());
        }
    }

    record PropertyView(Long id, String name) {
    }

    private final UtilityStatementService service;

    UtilityStatementController(UtilityStatementService service) {
        this.service = service;
    }

    @GetMapping
    List<SummaryView> list(@AuthenticationPrincipal LogisPrincipal me) {
        return service.list(me.userId()).stream().map(SummaryView::of).toList();
    }

    @GetMapping("/properties")
    List<PropertyView> properties(@AuthenticationPrincipal LogisPrincipal me) {
        return service.startable(me.userId()).stream().map(p -> new PropertyView(p.id(), p.name())).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    StatementView start(@RequestBody StartRequest request, @AuthenticationPrincipal LogisPrincipal me) {
        return StatementView.of(service.start(me.userId(), request.propertyId(), request.periodFrom(),
                request.periodTo()));
    }

    @GetMapping("/{id}")
    StatementView get(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return StatementView.of(service.get(me.userId(), id));
    }

    @PostMapping("/{id}/settle")
    StatementView settle(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return StatementView.of(service.settle(me.userId(), id));
    }

    record SendRequest(List<Long> tenancyIds) {
    }

    record SentView(StatementView statement, List<String> problems) {
    }

    @PostMapping("/{id}/send")
    SentView send(@PathVariable Long id, @RequestBody SendRequest request, @AuthenticationPrincipal LogisPrincipal me) {
        var sent = service.send(me.userId(), id, request.tenancyIds());
        return new SentView(StatementView.of(sent.view()), sent.problems());
    }

    @PostMapping("/{id}/cancel")
    StatementView cancel(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return StatementView.of(service.cancel(me.userId(), id));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        service.delete(me.userId(), id);
    }
}
