package app.logis.core.realestate;

/**
 * How a cost is passed on to tenants (spec property-finances, „Allocation of costs“). {@code DIRECT} is only for costs
 * on a unit, the keys only for costs on the property.
 */
public enum CostAllocation {
    /** „nicht umlagefähig“ */
    NONE,
    /** „nach Wohnfläche“ */
    AREA,
    /** „nach Personen“ */
    OCCUPANTS,
    /** „je Einheit gleich“ */
    UNITS,
    /** „umlagefähig“, charged to the unit's tenancy in full */
    DIRECT;

    boolean fitsUnitCost() {
        return this == NONE || this == DIRECT;
    }

    boolean fitsPropertyCost() {
        return this != DIRECT;
    }
}
