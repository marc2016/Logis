package app.logis.modules.vacationrental;

import app.logis.core.modules.ConditionalOnLogisModule;
import app.logis.core.sharing.ShareRole;
import app.logis.core.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Renaming, merging and deleting the owner-use labels of a unit (spec bookings, „Manage owner-use labels“). */
@Service
@Transactional
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
class OwnerLabelService {

    static final String NOT_FOUND = "Label nicht gefunden";
    static final String EXISTS = "Dieses Label gibt es schon. Bitte zusammenführen.";

    record Labels(List<OwnerLabelStore.Managed> labels, boolean canEdit) {
    }

    private final OwnerLabelStore store;
    private final RentalAccess access;

    OwnerLabelService(OwnerLabelStore store, RentalAccess access) {
        this.store = store;
        this.access = access;
    }

    @Transactional(readOnly = true)
    Labels list(Long userId, Long unitId) {
        var role = access.require(unitId, userId, ShareRole.VIEWER, BookingService.UNIT_NOT_FOUND);
        return new Labels(store.manage(unitId), RentalAccess.canEdit(role));
    }

    Labels rename(Long userId, Long unitId, Long labelId, String name) {
        requireLabel(userId, unitId, labelId);
        var clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) {
            throw ApiException.badRequest("Bitte einen Namen angeben.");
        }
        if (clean.length() > 64) {
            throw ApiException.badRequest("Ein Label darf höchstens 64 Zeichen lang sein.");
        }
        if (!store.rename(labelId, unitId, clean)) {
            throw ApiException.conflict(EXISTS);
        }
        return list(userId, unitId);
    }

    Labels merge(Long userId, Long unitId, Long labelId, Long targetId) {
        requireLabel(userId, unitId, labelId);
        if (targetId == null || targetId.equals(labelId) || !store.belongsTo(targetId, unitId)) {
            throw ApiException.badRequest("Bitte ein anderes Label dieser Einheit wählen.");
        }
        store.merge(labelId, targetId);
        return list(userId, unitId);
    }

    Labels delete(Long userId, Long unitId, Long labelId) {
        requireLabel(userId, unitId, labelId);
        store.delete(labelId);
        return list(userId, unitId);
    }

    private void requireLabel(Long userId, Long unitId, Long labelId) {
        var role = access.require(unitId, userId, ShareRole.VIEWER, BookingService.UNIT_NOT_FOUND);
        if (!store.belongsTo(labelId, unitId)) {
            throw ApiException.notFound(NOT_FOUND);
        }
        if (!RentalAccess.canEdit(role)) {
            throw ApiException.forbidden("Dafür fehlt die Berechtigung.");
        }
    }
}
