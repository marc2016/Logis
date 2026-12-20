package app.logis.core.ledger;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import java.util.List;

/**
 * Public read access for other core packages to transactions attributed to a property or its units.
 */
@Service
@Transactional(readOnly = true)
public class TransactionAttributions {

    private final TransactionRepository transactions;

    TransactionAttributions(TransactionRepository transactions) {
        this.transactions = transactions;
    }

    /**
     * A transaction attributed to a property or a unit, as another core package may take it over (change
     * cost-from-transaction). {@code managed}: a module owns it; {@code transfer}: one side of a transfer.
     */
    public record Attributed(Long id, Long propertyId, Long unitId, LocalDate date, BigDecimal amount,
            Long categoryId, String counterparty, String purpose, boolean managed, boolean transfer) {
    }

    /** The transaction if it is attributed to the property itself or to one of the given units. */
    public Optional<Attributed> attributedTo(Long transactionId, Long propertyId, Collection<Long> unitIds) {
        return transactions.findById(transactionId)
                .filter(t -> propertyId.equals(t.getPropertyId())
                        || t.getUnitId() != null && unitIds.contains(t.getUnitId()))
                .map(t -> new Attributed(t.getId(), t.getPropertyId(), t.getUnitId(), t.getBookingDate(),
                        t.getAmount(), t.getCategoryId(), t.getCounterparty(), t.getPurpose(),
                        t.getSourceType() != null, t.getTransferId() != null));
    }

    /** Number of transactions attributed to the property itself or to one of the given units. */
    public long count(Long propertyId, Collection<Long> unitIds) {
        // "in ()" is not valid JPQL, so an ID that never exists stands in for an empty list.
        return transactions.countAttributed(propertyId, unitIds.isEmpty() ? List.of(-1L) : unitIds);
    }
}
