package app.logis.core.realestate;

import app.logis.core.documents.DocumentOwnerType;
import app.logis.core.sharing.ShareRole;
import app.logis.core.sharing.SharingService;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Documents of a unit such as condition photos or floor plans (spec properties, „Documents of a unit“): visible with
 * any effective role on the unit, changeable with EDITOR. They hold no tenant data.
 */
@Component
class UnitDocumentOwner implements DocumentOwnerType {

    static final String TYPE = "realestate.unit";
    static final List<String> CATEGORIES = List.of("PHOTOS", "METERS", "PLANS", "OTHER");

    private final SharingService sharing;

    UnitDocumentOwner(SharingService sharing) {
        this.sharing = sharing;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public boolean canRead(Long ownerId, Long userId) {
        return sharing.roleOf(Unit.SHARE_TYPE, ownerId, userId).isPresent();
    }

    @Override
    public boolean canWrite(Long ownerId, Long userId) {
        return sharing.roleOf(Unit.SHARE_TYPE, ownerId, userId).filter(r -> r.atLeast(ShareRole.EDITOR)).isPresent();
    }

    @Override
    public List<String> categories() {
        return CATEGORIES;
    }
}
