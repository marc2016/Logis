package app.logis.core.realestate;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Change cost-from-transaction: „Als Kosten übernehmen“. */
class CostFromTransactionTest extends RealestateTest {

    private Long expenseCategory(String name) {
        return jdbc.queryForObject("SELECT id FROM core.categories WHERE kind = 'EXPENSE' AND name = ? "
                + "AND parent_id IS NULL", Long.class, name);
    }

    private Map<String, Object> tx(Long account, String amount, String key, Long target) {
        var body = new HashMap<String, Object>(Map.of("accountId", account, "amount", amount,
                "bookingDate", "2026-08-15", "counterparty", "Stadtkasse Musterstadt", "purpose", "Grundsteuer Q3"));
        body.put(key, target);
        return body;
    }

    private String url(Long property) {
        return "/api/properties/" + property + "/costs/from-transaction";
    }

    @Test
    void takesOverAnAttributedExpenseOnce() throws Exception {
        var anna = actor();
        var property = singleUnitProperty(anna, "Haus Waldeck");
        var account = account(anna, "Giro");
        var body = tx(account, "-182.40", "propertyId", property);
        body.put("categoryId", expenseCategory("Wohnen"));
        var txId = transaction(anna, body);

        postJson(url(property), Map.of("transactionId", txId), anna.session())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value("182.40"))
                .andExpect(jsonPath("$.date").value("2026-08-15"))
                .andExpect(jsonPath("$.counterparty").value("Stadtkasse Musterstadt"))
                .andExpect(jsonPath("$.note").value("Grundsteuer Q3"))
                .andExpect(jsonPath("$.categoryId").value(expenseCategory("Wohnen")))
                .andExpect(jsonPath("$.allocation").value("NONE"))
                .andExpect(jsonPath("$.transactionId").value(txId));
        getWith("/api/properties/" + property + "/costs/taken-transactions", anna.session())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value(txId));
        getWith("/api/properties/" + property + "/finances?year=2026", anna.session())
                .andExpect(jsonPath("$.total.expenses").value("182.40"));

        postJson(url(property), Map.of("transactionId", txId), anna.session())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Diese Transaktion ist bereits als Kosten erfasst."));
    }

    @Test
    void onlyExpensesAttributedToTheProperty() throws Exception {
        var anna = actor();
        var property = singleUnitProperty(anna, "Haus Waldeck");
        var other = singleUnitProperty(anna, "Haus Talblick");
        var account = account(anna, "Giro");
        var income = transaction(anna, tx(account, "95.00", "propertyId", property));
        postJson(url(property), Map.of("transactionId", income), anna.session())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Nur Ausgaben können als Kosten übernommen werden."));
        var elsewhere = transaction(anna, tx(account, "-40.00", "propertyId", other));
        postJson(url(property), Map.of("transactionId", elsewhere), anna.session())
                .andExpect(status().isNotFound());
    }

    @Test
    void unitTransactionBecomesUnitCostAndNeedsEditor() throws Exception {
        var anna = actor();
        var bert = actor();
        var property = singleUnitProperty(anna, "Haus Waldeck");
        var unit = unitIds(property).getFirst();
        var account = account(anna, "Giro");
        var txId = transaction(anna, tx(account, "-60.00", "unitId", unit));
        share(anna, "property", property, bert, "VIEWER");
        postJson(url(property), Map.of("transactionId", txId), bert.session()).andExpect(status().isForbidden());
        postJson(url(property), Map.of("transactionId", txId), anna.session())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unitId").value(unit));
    }
}
