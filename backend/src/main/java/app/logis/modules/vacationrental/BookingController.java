package app.logis.modules.vacationrental;

import app.logis.core.auth.LogisPrincipal;
import app.logis.core.modules.ConditionalOnLogisModule;
import app.logis.core.sharing.ShareRole;
import app.logis.core.web.ApiException;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/vacationrental")
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
class BookingController {

    private static final int MAX_PAGE_SIZE = 100;

    private final BookingService service;
    private final OwnerBlockRequests blockRequests;

    BookingController(BookingService service, OwnerBlockRequests blockRequests) {
        this.service = service;
        this.blockRequests = blockRequests;
    }

    /** {@code kind} defaults to a guest booking and cannot change later. */
    record BookingRequest(Long unitId, LocalDate arrival, LocalDate departure, String externalRef,
            Integer adults, Integer children, BigDecimal expectedRent, Guest guest, Long agencyId, Integer pets,
            Long version, BookingKind kind, String note, List<String> labels) {

        BookingService.Extras extras() {
            return new BookingService.Extras(note, labels);
        }

        BookingService.BookingInput input() {
            return new BookingService.BookingInput(unitId, arrival, departure, externalRef, adults, children,
                    expectedRent, guest, agencyId, pets, kind);
        }
    }

    record AgencyRef(Long id, String name, boolean archived) {

        static AgencyRef of(Agency a) {
            return a == null ? null : new AgencyRef(a.getId(), a.getName(), a.isArchived());
        }
    }

    record UnitRef(Long id, String name, Long propertyId, String propertyName, boolean propertyMultiUnit) {
    }

    /** {@code guest} carries contact data only for editors; {@code guestDeleted} marks deleted guest data. */
    record BookingView(Long id, BookingKind kind, UnitRef unit, LocalDate arrival, LocalDate departure, long nights,
            String externalRef, int adults, int children,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal expectedRent, BookingStatus status,
            Long statementId, Guest guest, boolean guestDeleted, boolean canEdit, long version, AgencyRef agency,
            int pets, ReviewState reviewState, ProposalView proposal, String note, List<String> labels,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<BookingSources.SourceRef> sources,
            @JsonInclude(JsonInclude.Include.NON_NULL) Map<String, BookingSources.LocationView> locations,
            @JsonInclude(JsonInclude.Include.NON_NULL) Map<String, BookingSources.LocationView> proposalLocations) {

        /** For lists: without sources and locations. */
        static BookingView of(BookingService.BookingDetails d) {
            return of(d, null);
        }

        static BookingView of(BookingService.BookingDetails d, BookingSources.SourcesView sources) {
            var b = d.booking();
            var u = d.unit();
            return new BookingView(b.getId(), b.getKind(),
                    new UnitRef(u.id(), u.name(), u.propertyId(), u.propertyName(), u.propertyMultiUnit()),
                    b.getArrival(), b.getDeparture(), b.nights(), b.getExternalRef(),
                    b.getAdults(), b.getChildren(), b.getExpectedRent(), d.status(), d.statementId(), d.guest(),
                    b.isGuestDeleted(), d.canEdit(), b.getVersion(), AgencyRef.of(d.agency()), b.getPets(), b.getReviewState(),
                    ProposalView.of(b.getProposal(), d.canEdit()), b.getNote(), d.labels(),
                    sources == null ? null : sources.sources(), sources == null ? null : sources.locations(),
                    sources == null ? null : sources.proposalLocations());
        }
    }

    /** A single booking with its sources and locations (empty below EDITOR). */
    private BookingView view(BookingService.BookingDetails d) {
        return BookingView.of(d, service.sources(d));
    }

    /** A proposed change; guest contact data only for editors, like on the booking itself. */
    record ProposalView(BookingProposal.Type type, LocalDate arrival, LocalDate departure, Integer adults,
            Integer children, Integer pets, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal expectedRent,
            Guest guest) {

        static ProposalView of(BookingProposal p, boolean canEdit) {
            if (p == null) {
                return null;
            }
            var guest = p.guest() == null ? null : canEdit ? p.guest() : p.guest().nameOnly();
            return new ProposalView(p.type(), p.arrival(), p.departure(), p.adults(), p.children(), p.pets(),
                    p.expectedRent(), guest);
        }
    }

    record BookingPage(List<BookingView> items, int page, int size, long totalItems) {
    }

    /** {@code managingAgency}: the agency of the unit's latest owner use with one (change owner-use-request). */
    record RentalUnitView(Long id, String name, Long propertyId, String propertyName, boolean propertyMultiUnit,
            boolean archived, ShareRole myRole, AgencyRef managingAgency) {
    }

    @GetMapping("/units")
    List<RentalUnitView> units(@AuthenticationPrincipal LogisPrincipal me) {
        var units = service.units(me.userId());
        var managing = blockRequests.managingAgencies(units.stream().map(e -> e.getKey().id()).toList());
        return units.stream()
                .map(e -> new RentalUnitView(e.getKey().id(), e.getKey().name(), e.getKey().propertyId(),
                        e.getKey().propertyName(), e.getKey().propertyMultiUnit(),
                        e.getKey().archived() || e.getKey().propertyArchived(), e.getValue(),
                        AgencyRef.of(managing.get(e.getKey().id()))))
                .toList();
    }

    /** The mail asking the owner use's agency to block it (change owner-use-request). */
    @GetMapping("/bookings/{id}/block-request")
    OwnerBlockRequests.BlockRequest blockRequest(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return blockRequests.request(me.userId(), id);
    }

    /** Labels already used by owner uses of the unit, for the label picker. */
    @GetMapping("/units/{unitId}/owner-labels")
    List<String> ownerLabels(@PathVariable Long unitId, @AuthenticationPrincipal LogisPrincipal me) {
        return service.ownerLabels(me.userId(), unitId);
    }

    /** {@code sort} is {@code field,direction}, e.g. {@code arrival,desc} (default). */
    @GetMapping("/bookings")
    BookingPage list(@RequestParam(required = false) Long propertyId,
            @RequestParam(required = false) Long unitId,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean review,
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) BookingKind kind,
            @RequestParam(defaultValue = "arrival,desc") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal LogisPrincipal me) {
        var parts = sort.split(",");
        BookingService.SortKey key;
        try {
            // camelCase or snake_case: expectedRent, expected_rent
            key = BookingService.SortKey.valueOf(parts[0].trim().replaceAll("([a-z])([A-Z])", "$1_$2")
                    .toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Ungültige Sortierung.");
        }
        var ascending = parts.length > 1 && parts[1].trim().equalsIgnoreCase("asc");
        var result = service.list(me.userId(), new BookingService.Filter(propertyId, unitId, status, from, to, q, review,
                agencyId, kind),
                key, ascending, Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));
        return new BookingPage(result.items().stream().map(BookingView::of).toList(), result.page(), result.size(),
                result.totalItems());
    }

    @GetMapping("/bookings/{id}")
    BookingView get(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return view(service.get(me.userId(), id));
    }

    @GetMapping("/bookings/{id}/sources/{sourceId}")
    BookingSources.SourceText source(@PathVariable Long id, @PathVariable Long sourceId,
            @AuthenticationPrincipal LogisPrincipal me) {
        return service.sourceText(me.userId(), id, sourceId);
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    BookingView create(@RequestBody BookingRequest body, @AuthenticationPrincipal LogisPrincipal me) {
        return view(service.create(me.userId(), body.input(), body.extras()));
    }

    @PutMapping("/bookings/{id}")
    BookingView update(@PathVariable Long id, @RequestBody BookingRequest body,
            @AuthenticationPrincipal LogisPrincipal me) {
        return view(service.update(me.userId(), id, body.input(), body.version(), body.extras()));
    }

    @PostMapping("/bookings/{id}/cancel")
    BookingView cancel(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return view(service.setCancelled(me.userId(), id, true));
    }

    @PostMapping("/bookings/{id}/reinstate")
    BookingView reinstate(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return view(service.setCancelled(me.userId(), id, false));
    }

    @PostMapping("/bookings/{id}/confirm")
    BookingView confirm(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return view(service.confirm(me.userId(), id));
    }

    @PostMapping("/bookings/{id}/discard")
    ResponseEntity<Void> discard(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        service.discard(me.userId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/bookings/{id}/proposal/apply")
    BookingView applyProposal(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return view(service.applyProposal(me.userId(), id));
    }

    @PostMapping("/bookings/{id}/proposal/discard")
    BookingView discardProposal(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return view(service.discardProposal(me.userId(), id));
    }

    @DeleteMapping("/bookings/{id}/guest")
    BookingView deleteGuest(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return view(service.deleteGuest(me.userId(), id));
    }

    @DeleteMapping("/bookings/{id}")
    ResponseEntity<Void> delete(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        service.delete(me.userId(), id);
        return ResponseEntity.noContent().build();
    }
}
