package app.logis.core.realestate;

import app.logis.core.documents.Documents;
import app.logis.core.ledger.Categories;
import app.logis.core.ledger.TransactionAttributions;
import app.logis.core.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;

/**
 * Costs on properties and units. Recording needs EDITOR on the target; seeing a cost needs any role on it.
 */
@Service
@Transactional
class PropertyCostService {

    static final String NOT_FOUND = "Kosten nicht gefunden";
    static final String STALE = "Die Kosten wurden inzwischen geändert";
    private static final BigDecimal MAX = new BigDecimal("999999999.99");

    private final PropertyCostRepository costs;
    private final UnitRepository units;
    private final PropertyAccess access;
    private final Categories categories;
    private final Documents documents;
    private final TransactionAttributions attributions;
    private final Clock clock;

    PropertyCostService(PropertyCostRepository costs, UnitRepository units, PropertyAccess access,
            Categories categories, Documents documents, TransactionAttributions attributions, Clock clock) {
        this.attributions = attributions;
        this.costs = costs;
        this.units = units;
        this.access = access;
        this.categories = categories;
        this.documents = documents;
        this.clock = clock;
    }

    /** {@code allocation} null means „nicht umlagefähig“; kind and base share only „nach Verbrauch“. */
    record CostInput(Long unitId, LocalDate date, BigDecimal amount, Long categoryId, String counterparty,
            String note, CostAllocation allocation, Meters.Kind meterKind, Integer baseShare) {

        CostInput(Long unitId, LocalDate date, BigDecimal amount, Long categoryId, String counterparty, String note,
                CostAllocation allocation) {
            this(unitId, date, amount, categoryId, counterparty, note, allocation, null, null);
        }
    }

    /** The suggested allocation with kind and base share for „nach Verbrauch“. */
    record Suggestion(CostAllocation allocation, Meters.Kind meterKind, Integer baseShare) {
    }

    static final String BASE_SHARE_HEAT = "Bei Heizung und Warmwasser liegt der Grundanteil zwischen 30 und 50 %.";

    /** The allocation of the latest cost with the category on the property and the same kind of target (design D2). */
    @Transactional(readOnly = true)
    Suggestion suggestion(Long userId, Long propertyId, Long categoryId, boolean onUnit) {
        access.require(propertyId, userId);
        var none = new Suggestion(CostAllocation.NONE, null, null);
        if (categoryId == null) {
            return none;
        }
        return costs.findLatestWithCategory(propertyId, categoryId).stream()
                .filter(c -> (c.getUnitId() != null) == onUnit)
                .map(c -> new Suggestion(c.getAllocation(), c.getMeterKind(), c.getBaseShare())).findFirst()
                .orElse(none);
    }

    PropertyCost create(Long userId, Long propertyId, CostInput input) {
        var view = access.require(propertyId, userId);
        var cost = new PropertyCost(propertyId, clock.instant());
        apply(view, cost, input);
        return costs.save(cost);
    }

    static final String TX_NOT_FOUND = "Transaktion nicht gefunden";
    static final String TX_TAKEN = "Diese Transaktion ist bereits als Kosten erfasst.";
    static final String TX_NOT_EXPENSE = "Nur Ausgaben können als Kosten übernommen werden.";

    /**
     * Takes over a transaction attributed to the property or one of its units as a cost (change cost-from-transaction):
     * date, amount, expense category, counterparty and purpose; the allocation as suggested for the category.
     */
    PropertyCost createFromTransaction(Long userId, Long propertyId, Long transactionId) {
        var view = access.require(propertyId, userId);
        var tx = attributions.attributedTo(transactionId, propertyId, view.unitRoles().keySet())
                .orElseThrow(() -> ApiException.notFound(TX_NOT_FOUND));
        if (tx.transfer() || tx.managed() || tx.amount().signum() >= 0) {
            throw ApiException.badRequest(TX_NOT_EXPENSE);
        }
        requireEditor(view, tx.unitId());
        if (costs.existsByTransactionId(transactionId)) {
            throw ApiException.conflict(TX_TAKEN);
        }
        var categoryId = expenseCategory(tx.categoryId());
        var suggestion = suggestion(userId, propertyId, categoryId, tx.unitId() != null);
        var note = tx.purpose() == null ? null
                : tx.purpose().length() > 2000 ? tx.purpose().substring(0, 2000) : tx.purpose();
        var counterparty = tx.counterparty() == null ? null
                : tx.counterparty().length() > 128 ? tx.counterparty().substring(0, 128) : tx.counterparty();
        var cost = new PropertyCost(propertyId, clock.instant());
        apply(view, cost, new CostInput(tx.unitId(), tx.date(), tx.amount().negate(), categoryId, counterparty, note,
                suggestion.allocation(), suggestion.meterKind(), suggestion.baseShare()));
        cost.takeOver(transactionId);
        try {
            return costs.saveAndFlush(cost);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            // Taken over at the same moment by someone else: the unique index decides.
            throw ApiException.conflict(TX_TAKEN);
        }
    }

    /** The ids of the transactions already taken over as costs of the property. */
    @Transactional(readOnly = true)
    java.util.List<Long> takenTransactions(Long userId, Long propertyId) {
        access.require(propertyId, userId);
        return costs.findTransactionIds(propertyId);
    }

    private Long expenseCategory(Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        try {
            return categories.requireSelectableExpense(categoryId);
        } catch (ApiException e) {
            return null;
        }
    }

    @Transactional(readOnly = true)
    PropertyCost get(Long userId, Long costId) {
        return requireVisible(userId, costId);
    }

    PropertyCost update(Long userId, Long costId, CostInput input, Long version) {
        var cost = requireVisible(userId, costId);
        var view = access.require(cost.getPropertyId(), userId);
        requireEditor(view, cost.getUnitId());
        if (version == null || version != cost.getVersion()) {
            throw ApiException.conflict(STALE);
        }
        apply(view, cost, input);
        return cost;
    }

    void delete(Long userId, Long costId) {
        var cost = requireVisible(userId, costId);
        requireEditor(access.require(cost.getPropertyId(), userId), cost.getUnitId());
        documents.deleteAll(PropertyCost.DOCUMENT_TYPE, costId);
        costs.delete(cost);
    }

    @Transactional(readOnly = true)
    boolean exists(Long costId) {
        return costs.existsById(costId);
    }

    /** Whether the user sees the cost (any role on its target). */
    @Transactional(readOnly = true)
    boolean canRead(Long costId, Long userId) {
        return costs.findById(costId).map(c -> visible(c, userId)).orElse(false);
    }

    /** Whether the user may change the cost (EDITOR on its target). */
    @Transactional(readOnly = true)
    boolean canWrite(Long costId, Long userId) {
        return costs.findById(costId)
                .map(c -> access.require(c.getPropertyId(), userId).canEdit(c.getUnitId()))
                .orElse(false);
    }

    private PropertyCost requireVisible(Long userId, Long costId) {
        var cost = costs.findById(costId).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
        if (!visible(cost, userId)) {
            throw ApiException.notFound(NOT_FOUND);
        }
        return cost;
    }

    private boolean visible(PropertyCost cost, Long userId) {
        try {
            return access.require(cost.getPropertyId(), userId).roleOn(cost.getUnitId()).isPresent();
        } catch (ApiException e) {
            return false;
        }
    }

    private void apply(PropertyAccess.View view, PropertyCost cost, CostInput input) {
        var unitId = input.unitId();
        if (unitId != null) {
            var unit = units.findById(unitId).filter(u -> u.getPropertyId().equals(view.property().getId()))
                    .orElseThrow(() -> ApiException.badRequest("Die Einheit gehört nicht zu diesem Objekt."));
            if (view.roleOn(unit.getId()).isEmpty()) {
                throw ApiException.notFound("Einheit nicht gefunden");
            }
        }
        requireEditor(view, unitId);
        if (input.date() == null) {
            throw ApiException.badRequest("Bitte ein Datum angeben.");
        }
        var categoryId = input.categoryId() == null ? null : categories.requireSelectableExpense(input.categoryId());
        var allocation = input.allocation() == null ? CostAllocation.NONE : input.allocation();
        if (unitId == null && !allocation.fitsPropertyCost()) {
            throw ApiException.badRequest("Kosten am Objekt brauchen einen Verteilerschlüssel.");
        }
        if (unitId != null && !allocation.fitsUnitCost()) {
            throw ApiException.badRequest("Kosten einer Einheit sind umlagefähig oder nicht umlagefähig.");
        }
        cost.setAllocation(allocation);
        if (allocation == CostAllocation.CONSUMPTION) {
            if (input.meterKind() == null) {
                throw ApiException.badRequest("Bitte die Zählerart wählen.");
            }
            var heat = input.meterKind() == Meters.Kind.HEAT || input.meterKind() == Meters.Kind.HOT_WATER;
            var share = input.baseShare() == null ? (heat ? 30 : 0) : input.baseShare();
            if (heat && (share < 30 || share > 50)) {
                throw ApiException.badRequest(BASE_SHARE_HEAT);
            }
            if (share < 0 || share > 100) {
                throw ApiException.badRequest("Der Grundanteil liegt zwischen 0 und 100 %.");
            }
            cost.setConsumption(input.meterKind(), share);
        } else {
            cost.setConsumption(null, null);
        }
        cost.apply(unitId, input.date(), requireAmount(input.amount()), categoryId,
                optional(input.counterparty(), 128, "Der Empfänger darf höchstens 128 Zeichen lang sein."),
                optional(input.note(), 2000, "Die Notiz darf höchstens 2000 Zeichen lang sein."));
    }

    private static void requireEditor(PropertyAccess.View view, Long unitId) {
        if (!view.canEdit(unitId)) {
            throw ApiException.forbidden("Dafür fehlt die Berechtigung.");
        }
    }

    static BigDecimal requireAmount(BigDecimal amount) {
        if (amount == null) {
            throw ApiException.badRequest("Bitte einen Betrag angeben.");
        }
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("Der Betrag muss größer als 0 sein.");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw ApiException.badRequest("Der Betrag darf höchstens zwei Nachkommastellen haben.");
        }
        if (amount.compareTo(MAX) > 0) {
            throw ApiException.badRequest("Der Betrag ist zu groß.");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static String optional(String value, int maxLength, String tooLong) {
        if (value == null || value.isBlank()) {
            return null;
        }
        var clean = value.trim();
        if (clean.length() > maxLength) {
            throw ApiException.badRequest(tooLong);
        }
        return clean;
    }
}
