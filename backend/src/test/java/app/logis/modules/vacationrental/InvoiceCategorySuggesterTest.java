package app.logis.modules.vacationrental;

import app.logis.core.ledger.Categories.Selectable;
import app.logis.modules.vacationrental.InvoiceCategorySuggester.Known;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Suggested categories (spec service-invoices, „Suggest categories“), with invented descriptions. */
class InvoiceCategorySuggesterTest {

    private static final long NEBENKOSTEN = 1;
    private static final long INSTANDHALTUNG = 2;
    private static final long GEBUEHREN = 3;
    private static final long ARCHIVED = 9;

    private static final List<Selectable> SELECTABLE = List.of(new Selectable(NEBENKOSTEN, "Nebenkosten"),
            new Selectable(INSTANDHALTUNG, "Instandhaltung"), new Selectable(GEBUEHREN, "Gebühren"));

    private static InvoiceCategorySuggester suggester(Known... known) {
        return new InvoiceCategorySuggester(List.of(known), SELECTABLE);
    }

    @ParameterizedTest
    @CsvSource({"Mülltonnen anteilig, 1", "Hausbetreuung und Garten, 1", "Hecke geschnitten, 1",
            "Türschloss ersetzt, 2", "Wasserhahn ersetzt, 2", "Reparatur Gartentor, 2", "Bearbeitungsgebühr, 3"})
    void keywordsLeadToACategory(String description, long category) {
        assertThat(suggester().suggest(description)).contains(category);
    }

    @Test
    void unknownWordsAndMissingCategoriesGiveNoSuggestion() {
        assertThat(suggester().suggest("Sonderposten")).isEmpty();
        assertThat(suggester().suggest("Schlüssel an Familie Müller übergeben")).isEmpty();
        assertThat(suggester().suggest("Haftpflichtversicherung")).isEmpty();
        assertThat(suggester().suggest("")).isEmpty();
    }

    @Test
    void earlierInvoicesWinOverKeywords() {
        var suggester = suggester(new Known("Hecke geschnitten", GEBUEHREN));
        assertThat(suggester.suggest("hecke  geschnitten")).contains(GEBUEHREN);
        assertThat(suggester.suggest("Hecke geschnitten Oktober 2026")).contains(GEBUEHREN);
        assertThat(suggester.suggest("Rasen geschnitten")).contains(NEBENKOSTEN);
    }

    @Test
    void theSameDescriptionWinsThenTheNewestInvoice() {
        var suggester = suggester(new Known("Hecke geschnitten 2026", GEBUEHREN),
                new Known("Hecke geschnitten", INSTANDHALTUNG), new Known("Hecke geschnitten", NEBENKOSTEN));
        assertThat(suggester.suggest("Hecke geschnitten")).contains(INSTANDHALTUNG);
        assertThat(suggester.suggest("Hecke geschnitten 2027")).contains(GEBUEHREN);
    }

    @Test
    void categoriesThatCannotBeChosenAreSkipped() {
        assertThat(suggester(new Known("Sonderposten", ARCHIVED)).suggest("Sonderposten")).isEmpty();
        assertThat(suggester(new Known("Sonderposten", ARCHIVED), new Known("Sonderposten", GEBUEHREN))
                .suggest("Sonderposten")).contains(GEBUEHREN);
    }
}
