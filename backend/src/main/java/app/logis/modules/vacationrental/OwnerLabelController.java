package app.logis.modules.vacationrental;

import app.logis.core.auth.LogisPrincipal;
import app.logis.core.modules.ConditionalOnLogisModule;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The page „Labels“ (change owner-label-management, design D1). */
@RestController
@RequestMapping("/api/vacationrental/units/{unitId}/owner-labels/manage")
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
class OwnerLabelController {

    record RenameRequest(String name) {
    }

    record MergeRequest(Long targetId) {
    }

    private final OwnerLabelService service;

    OwnerLabelController(OwnerLabelService service) {
        this.service = service;
    }

    @GetMapping
    OwnerLabelService.Labels list(@PathVariable Long unitId, @AuthenticationPrincipal LogisPrincipal me) {
        return service.list(me.userId(), unitId);
    }

    @PutMapping("/{labelId}")
    OwnerLabelService.Labels rename(@PathVariable Long unitId, @PathVariable Long labelId,
            @RequestBody RenameRequest body, @AuthenticationPrincipal LogisPrincipal me) {
        return service.rename(me.userId(), unitId, labelId, body.name());
    }

    @PostMapping("/{labelId}/merge")
    OwnerLabelService.Labels merge(@PathVariable Long unitId, @PathVariable Long labelId,
            @RequestBody MergeRequest body, @AuthenticationPrincipal LogisPrincipal me) {
        return service.merge(me.userId(), unitId, labelId, body.targetId());
    }

    @DeleteMapping("/{labelId}")
    OwnerLabelService.Labels delete(@PathVariable Long unitId, @PathVariable Long labelId,
            @AuthenticationPrincipal LogisPrincipal me) {
        return service.delete(me.userId(), unitId, labelId);
    }
}
