package app.logis.modules.vacationrental;

import app.logis.core.ledger.Categories;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Suggests the expense category of an invoice position (spec service-invoices, „Suggest categories“): from positions
 * of earlier invoices, else from keywords. Never asks the AI.
 */
class InvoiceCategorySuggester {

    /** A position of an earlier invoice and the category chosen for it. */
    record Known(String description, Long categoryId) {
    }

    private record Keywords(Pattern pattern, String category) {
    }

    private static final double SIMILAR = 0.6;

    /**
     * Matched in this order against the description in lower case without umlauts, so „Wasserhahn ersetzt“ is a
     * repair and not a utility. The names are those of the default categories.
     */
    private static final List<Keywords> KEYWORDS = List.of(
            new Keywords(Pattern.compile("reparatur|reparier|ersetz|ersatz|erneuer|austausch|ausgetauscht|instandhalt"
                    + "|instandsetz|(?<!er)wartung|gewartet|montage|montier|defekt"), "Instandhaltung"),
            new Keywords(Pattern.compile("grundsteuer"), "Grundsteuer"),
            new Keywords(Pattern.compile("versicherung"), "Versicherungen"),
            new Keywords(Pattern.compile("muell(?!er\\b)|abfall|leerung|garten|\\bhecke|rasen(?!d)|gruenschnitt"
                    + "|baumschnitt|boeschung|winterdienst|schneeraeum|hausmeister|hausbetreuung|verwaltung"
                    + "|verwaltervertrag|strom|wasser|heizung|heizkosten|schornstein"), "Nebenkosten"),
            new Keywords(Pattern.compile("gebuehr"), "Gebühren"));

    /** Words that say nothing about the kind of work; month names differ from invoice to invoice. */
    private static final Set<String> FILLERS = Set.of("und", "der", "die", "das", "den", "dem", "des", "fuer", "mit",
            "von", "vom", "zum", "zur", "bis", "inkl", "incl", "inklusive", "zzgl", "anteilig", "pauschal", "pauschale",
            "januar", "februar", "maerz", "april", "mai", "juni", "juli", "august", "september", "oktober",
            "november", "dezember");

    private final List<Known> known;
    private final List<Categories.Selectable> selectable;

    /** {@code known}: newest first. {@code selectable}: the categories that may be suggested. */
    InvoiceCategorySuggester(List<Known> known, List<Categories.Selectable> selectable) {
        var ids = selectable.stream().map(Categories.Selectable::id).collect(Collectors.toSet());
        this.known = known.stream().filter(k -> ids.contains(k.categoryId())).toList();
        this.selectable = selectable;
    }

    Optional<Long> suggest(String description) {
        return same(description).or(() -> similar(description)).or(() -> byKeyword(description));
    }

    private Optional<Long> same(String description) {
        var text = normalize(description);
        return known.stream().filter(k -> normalize(k.description()).equals(text)).map(Known::categoryId).findFirst();
    }

    private Optional<Long> similar(String description) {
        var words = words(description);
        Long best = null;
        var bestScore = 0.0;
        for (var k : known) {
            var score = similarity(words, words(k.description()));
            // Only a better score replaces an earlier entry, so the newest invoice wins a tie.
            if (score >= SIMILAR && score > bestScore) {
                best = k.categoryId();
                bestScore = score;
            }
        }
        return Optional.ofNullable(best);
    }

    private Optional<Long> byKeyword(String description) {
        var text = normalize(description);
        return KEYWORDS.stream().filter(k -> k.pattern().matcher(text).find()).findFirst()
                .flatMap(k -> selectable.stream().filter(c -> c.name().equalsIgnoreCase(k.category())).findFirst())
                .map(Categories.Selectable::id);
    }

    /** Shared words divided by all words. */
    private static double similarity(Set<String> a, Set<String> b) {
        var all = new HashSet<>(a);
        all.addAll(b);
        if (all.isEmpty()) {
            return 0;
        }
        return (double) (a.size() + b.size() - all.size()) / all.size();
    }

    private static Set<String> words(String description) {
        return Arrays.stream(normalize(description).split("[^a-z]+"))
                .filter(w -> w.length() > 2 && !FILLERS.contains(w)).collect(Collectors.toSet());
    }

    private static String normalize(String description) {
        return description.strip().replaceAll("\\s+", " ").toLowerCase(Locale.GERMAN).replace("ä", "ae")
                .replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
    }
}
