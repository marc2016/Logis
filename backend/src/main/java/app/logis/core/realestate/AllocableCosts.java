package app.logis.core.realestate;

import app.logis.core.ledger.Categories;
import app.logis.core.ledger.LegalEntities;
import app.logis.core.sharing.ShareRole;
import app.logis.core.sharing.SharingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Public API for utility statements (change utility-statements, design D1): a property with its units and areas,
 * and its allocable costs. Modules never read core tables.
 */
@Service
@Transactional(readOnly = true)
public class AllocableCosts {

    /** An allocable cost; {@code unitId} only for costs of a unit („umlagefähig“). */
    public record Cost(Long id, LocalDate date, BigDecimal amount, String label, CostAllocation allocation,
            Long unitId, Meters.Kind meterKind, Integer baseShare) {
    }

    public record UnitBasis(Long id, String name, UnitUsage usage, BigDecimal livingArea, boolean archived) {
    }

    /**
     * A property as a user sees it: their role on the property (empty if they only see units) and the effective roles
     * on its units. {@code units} holds all units, for the distribution.
     */
    public record PropertyBasis(Long id, String name, boolean multiUnit, String landlord, String street,
            String postalCode, String city, Optional<ShareRole> role, Map<Long, ShareRole> unitRoles,
            List<UnitBasis> units) {

        public boolean canEdit() {
            return role.filter(r -> r.atLeast(ShareRole.EDITOR)).isPresent();
        }
    }

    private final PropertyRepository properties;
    private final UnitRepository units;
    private final PropertyCostRepository costs;
    private final SharingService sharing;
    private final Categories categories;
    private final LegalEntities legalEntities;

    AllocableCosts(PropertyRepository properties, UnitRepository units, PropertyCostRepository costs,
            SharingService sharing, Categories categories, LegalEntities legalEntities) {
        this.properties = properties;
        this.units = units;
        this.costs = costs;
        this.sharing = sharing;
        this.categories = categories;
        this.legalEntities = legalEntities;
    }

    /** Empty if the user has no role on the property and none on any of its units. */
    public Optional<PropertyBasis> property(Long propertyId, Long userId) {
        var property = properties.findById(propertyId).orElse(null);
        if (property == null) {
            return Optional.empty();
        }
        var role = sharing.roleOf(Property.SHARE_TYPE, propertyId, userId);
        var unitRoles = new LinkedHashMap<Long, ShareRole>();
        var list = units.findByProperty(propertyId);
        for (var unit : list) {
            sharing.roleOf(Unit.SHARE_TYPE, unit.getId(), userId).ifPresent(r -> unitRoles.put(unit.getId(), r));
        }
        if (role.isEmpty() && unitRoles.isEmpty()) {
            return Optional.empty();
        }
        var landlord = legalEntities.summaries(List.of(property.getLegalEntityId())).get(property.getLegalEntityId());
        var address = property.getAddress();
        return Optional.of(new PropertyBasis(property.getId(), property.getName(), property.isMultiUnit(),
                landlord == null ? null : landlord.name(), address.street(), address.postalCode(), address.city(), role,
                unitRoles, list.stream().map(u -> new UnitBasis(u.getId(), u.getName(), u.getUsage(), u.getLivingArea(),
                        u.isArchived())).toList()));
    }

    /** The costs of the property and its units dated in the period whose allocation is not „nicht umlagefähig“. */
    public List<Cost> of(Long propertyId, LocalDate from, LocalDate to) {
        var list = costs.findInPeriod(propertyId, from, to).stream()
                .filter(c -> c.getAllocation() != CostAllocation.NONE)
                .sorted(Comparator.comparing(PropertyCost::getDate).thenComparing(PropertyCost::getId))
                .toList();
        var names = categories.names(list.stream().map(PropertyCost::getCategoryId).filter(Objects::nonNull)
                .distinct().toList());
        return list.stream().map(c -> {
            var category = c.getCategoryId() == null ? null : names.get(c.getCategoryId());
            var label = category != null ? category : c.getCounterparty() != null ? c.getCounterparty() : "Kosten";
            return new Cost(c.getId(), c.getDate(), c.getAmount(), label, c.getAllocation(), c.getUnitId(),
                    c.getMeterKind(), c.getBaseShare());
        }).toList();
    }
}
