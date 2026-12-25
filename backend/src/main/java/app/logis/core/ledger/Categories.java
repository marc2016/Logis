package app.logis.core.ledger;

import app.logis.core.web.ApiException;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Public facade for other core packages (e.g. real estate costs) and modules that refer to categories.
 */
@Service
@NamedInterface("ledger")
@Transactional(readOnly = true)
public class Categories {

    private final CategoryService service;
    private final CategoryRepository categories;

    Categories(CategoryService service, CategoryRepository categories) {
        this.service = service;
        this.categories = categories;
    }

    /** The ID if the category is selectable (active, its module enabled) and an expense category; otherwise 400. */
    public Long requireSelectableExpense(Long id) {
        var category = service.requireSelectable(id);
        if (category.getKind() != CategoryKind.EXPENSE) {
            throw ApiException.badRequest(CategoryService.NOT_AVAILABLE);
        }
        return category.getId();
    }

    @NamedInterface("ledger")
    public record Selectable(Long id, String name) {
    }

    /** The selectable expense categories in the order of the selection: each category followed by its children. */
    public List<Selectable> selectableExpenses() {
        return service.selectableTree().stream().filter(n -> n.category().getKind() == CategoryKind.EXPENSE)
                .flatMap(n -> Stream.concat(Stream.of(n), n.children().stream()))
                .map(n -> new Selectable(n.category().getId(), n.category().getName())).toList();
    }

    /** Display names of the given categories; unknown IDs are left out. */
    public Map<Long, String> names(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return categories.findAllById(ids).stream().collect(Collectors.toMap(Category::getId, Category::getName));
    }
}
