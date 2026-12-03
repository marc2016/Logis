package app.logis.core.realestate;

import app.logis.core.documents.Documents;
import app.logis.core.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Costs of units for modules (change service-invoices, design D3): created and deleted with the usual access checks
 * (EDITOR on the unit), receipts stored as documents of the cost.
 */
@Service
@Transactional
public class PropertyCosts {

    private final PropertyCostService costs;
    private final UnitRepository units;
    private final Documents documents;

    PropertyCosts(PropertyCostService costs, UnitRepository units, Documents documents) {
        this.costs = costs;
        this.units = units;
        this.documents = documents;
    }

    /** A cost of the unit that is not allocable; returns its id. */
    public Long createForUnit(Long userId, Long unitId, LocalDate date, BigDecimal amount, Long categoryId,
            String counterparty, String note) {
        var unit = units.findById(unitId).orElseThrow(() -> ApiException.notFound("Einheit nicht gefunden"));
        return costs.create(userId, unit.getPropertyId(), new PropertyCostService.CostInput(unitId, date, amount,
                categoryId, counterparty, note, CostAllocation.NONE)).getId();
    }

    /** Stores a receipt with the cost. */
    public void attachReceipt(Long costId, String fileName, String contentType, byte[] content) {
        documents.store(PropertyCost.DOCUMENT_TYPE, costId, fileName, contentType, content);
    }

    /** Deletes the cost with its receipts; a cost deleted before is ignored. */
    public void delete(Long userId, Long costId) {
        if (!costs.exists(costId)) {
            return;
        }
        costs.delete(userId, costId);
    }
}
