package app.logis.modules.vacationrental;

import app.logis.core.auth.LogisPrincipal;
import app.logis.core.mail.Mails;
import app.logis.core.modules.ConditionalOnLogisModule;
import app.logis.core.sharing.ShareRole;
import app.logis.core.web.ApiException;
import org.springframework.context.event.EventListener;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Booking-specific inbox action: map the agency's property name to a unit and process the waiting mails. */
@RestController
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
class BookingMailController {

    static final String OWNER_MAY_NOT_EDIT = "Wer das Postfach eingerichtet hat, darf diese Einheit nicht bearbeiten.";

    private final Mails mails;
    private final UnitMappingRepository mappings;
    private final RentalAccess access;
    private final AgencyService agencies;

    BookingMailController(Mails mails, UnitMappingRepository mappings, RentalAccess access, AgencyService agencies) {
        this.mails = mails;
        this.mappings = mappings;
        this.access = access;
        this.agencies = agencies;
    }

    record AssignRequest(Long unitId) {
    }

    /**
     * The units that can be assigned to all of the given mails: the user and the users who set up the mailboxes may
     * all edit them.
     */
    @GetMapping("/api/vacationrental/mail/assignable-units")
    Set<Long> assignableUnits(@RequestParam List<Long> mailIds, @AuthenticationPrincipal LogisPrincipal me) {
        var units = editableUnits(me.userId());
        mailIds.stream().map(id -> mails.getEditable(me.userId(), id).ownerUserId()).distinct()
                .filter(owner -> !owner.equals(me.userId())).forEach(owner -> units.retainAll(editableUnits(owner)));
        return units;
    }

    private Set<Long> editableUnits(Long userId) {
        return access.visibleUnits(userId).entrySet().stream().filter(e -> RentalAccess.canEdit(e.getValue()))
                .map(Map.Entry::getKey).collect(Collectors.toCollection(TreeSet::new));
    }

    @PostMapping("/api/vacationrental/mail/{mailId}/assign")
    ResponseEntity<Void> assign(@PathVariable Long mailId, @RequestBody AssignRequest body,
            @AuthenticationPrincipal LogisPrincipal me) {
        var mail = mails.getEditable(me.userId(), mailId);
        if (!BookingMailHandler.KEY.equals(mail.handler()) || mail.subjectName() == null) {
            throw ApiException.badRequest("Die Mail nennt kein Objekt.");
        }
        access.require(body.unitId(), me.userId(), ShareRole.EDITOR, BookingService.UNIT_NOT_FOUND);
        // The mail is processed with the rights of the user who set up the mailbox, so the mapping is theirs.
        var ownerId = mail.ownerUserId();
        if (!RentalAccess.canEdit(access.role(body.unitId(), ownerId).orElse(null))) {
            throw ApiException.badRequest(OWNER_MAY_NOT_EDIT);
        }
        var agencyId = agencies.resolve(mail.source()).map(Agency::getId)
                .orElseThrow(() -> ApiException.badRequest("Die Mail nennt keinen Vermittler."));
        var mapping = mappings.find(ownerId, agencyId, mail.subjectName())
                .orElseGet(() -> new UnitMapping(ownerId, agencyId, mail.subjectName(), body.unitId()));
        mapping.setUnitId(body.unitId());
        mappings.save(mapping);
        mails.reprocessWaiting(me.userId(), ownerId, BookingMailHandler.KEY,
                BookingMailResult.UNASSIGNED_UNIT.name(), mail.source(), mail.subjectName());
        return ResponseEntity.noContent().build();
    }

    @EventListener
    void onDiscarded(ImportedBookingDiscarded event) {
        mails.markByLink(Booking.DOCUMENT_TYPE, event.bookingId(), BookingMailResult.DISCARDED.name());
    }
}
