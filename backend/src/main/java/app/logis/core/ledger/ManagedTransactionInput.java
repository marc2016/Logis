package app.logis.core.ledger;

import org.springframework.modulith.NamedInterface;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * What a module sets on a transaction it manages (see {@link ManagedTransactions}): the target is a unit, the
 * category is looked up by name among active income categories.
 */
@NamedInterface("ledger")
public record ManagedTransactionInput(Long accountId, LocalDate date, BigDecimal amount, String category,
        String counterparty, String purpose, Long unitId) {
}
