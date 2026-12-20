package app.logis.core.realestate;

import app.logis.core.auth.LogisPrincipal;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;

@RestController
@RequestMapping("/api")
class PropertyCostController {

    private final PropertyCostService service;

    PropertyCostController(PropertyCostService service) {
        this.service = service;
    }

    record CostRequest(Long unitId, LocalDate date, BigDecimal amount, Long categoryId, String counterparty,
            String note, CostAllocation allocation, Long version, Meters.Kind meterKind, Integer baseShare) {

        PropertyCostService.CostInput input() {
            return new PropertyCostService.CostInput(unitId, date, amount, categoryId, counterparty, note, allocation,
                    meterKind, baseShare);
        }
    }

    record SuggestionView(CostAllocation allocation, Meters.Kind meterKind, Integer baseShare) {
    }

    record CostView(Long id, Long propertyId, Long unitId, LocalDate date, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
            Long categoryId, String counterparty, String note, CostAllocation allocation, long version,
            Meters.Kind meterKind, Integer baseShare, Long transactionId) {

        static CostView of(PropertyCost c) {
            return new CostView(c.getId(), c.getPropertyId(), c.getUnitId(), c.getDate(), c.getAmount(),
                    c.getCategoryId(), c.getCounterparty(), c.getNote(), c.getAllocation(), c.getVersion(),
                    c.getMeterKind(), c.getBaseShare(), c.getTransactionId());
        }
    }

    @GetMapping("/properties/{propertyId}/costs/allocation-suggestion")
    SuggestionView suggestion(@PathVariable Long propertyId,
            @org.springframework.web.bind.annotation.RequestParam(required = false) Long categoryId,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "false") boolean onUnit,
            @AuthenticationPrincipal LogisPrincipal me) {
        var s = service.suggestion(me.userId(), propertyId, categoryId, onUnit);
        return new SuggestionView(s.allocation(), s.meterKind(), s.baseShare());
    }

    @PostMapping("/properties/{propertyId}/costs")
    @ResponseStatus(HttpStatus.CREATED)
    CostView create(@PathVariable Long propertyId, @RequestBody CostRequest body,
            @AuthenticationPrincipal LogisPrincipal me) {
        return CostView.of(service.create(me.userId(), propertyId, body.input()));
    }

    record FromTransactionRequest(Long transactionId) {
    }

    /** „Als Kosten übernehmen“ (change cost-from-transaction). */
    @PostMapping("/properties/{propertyId}/costs/from-transaction")
    @ResponseStatus(HttpStatus.CREATED)
    CostView fromTransaction(@PathVariable Long propertyId, @RequestBody FromTransactionRequest body,
            @AuthenticationPrincipal LogisPrincipal me) {
        if (body.transactionId() == null) {
            throw app.logis.core.web.ApiException.badRequest("Bitte eine Transaktion wählen.");
        }
        return CostView.of(service.createFromTransaction(me.userId(), propertyId, body.transactionId()));
    }

    /** The attributed transactions of the property that are already costs. */
    @GetMapping("/properties/{propertyId}/costs/taken-transactions")
    java.util.List<Long> takenTransactions(@PathVariable Long propertyId, @AuthenticationPrincipal LogisPrincipal me) {
        return service.takenTransactions(me.userId(), propertyId);
    }

    @GetMapping("/costs/{id}")
    CostView get(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return CostView.of(service.get(me.userId(), id));
    }

    @PutMapping("/costs/{id}")
    CostView update(@PathVariable Long id, @RequestBody CostRequest body,
            @AuthenticationPrincipal LogisPrincipal me) {
        return CostView.of(service.update(me.userId(), id, body.input(), body.version()));
    }

    @DeleteMapping("/costs/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        service.delete(me.userId(), id);
        return ResponseEntity.noContent().build();
    }
}
