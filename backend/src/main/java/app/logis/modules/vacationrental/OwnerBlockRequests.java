package app.logis.modules.vacationrental;

import app.logis.core.modules.ConditionalOnLogisModule;
import app.logis.core.users.UserContacts;
import app.logis.core.web.ApiException;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/**
 * The managing agency („Verwalter“) of a unit and the mail asking it to block an owner use (change
 * owner-use-request, design D1-D3).
 */
@Service
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
@Transactional(readOnly = true)
class OwnerBlockRequests {

    static final String NOT_FOUND = "Eigenbelegung nicht gefunden";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    record AgencyContact(Long id, String name, String contactEmail) {
    }

    record BlockRequest(AgencyContact agency, String subject, String text) {
    }

    private final NamedParameterJdbcTemplate jdbc;
    private final BookingService bookings;
    private final AgencyRepository agencies;
    private final UnitMappingRepository mappings;
    private final UserContacts contacts;

    OwnerBlockRequests(NamedParameterJdbcTemplate jdbc, BookingService bookings, AgencyRepository agencies,
            UnitMappingRepository mappings, UserContacts contacts) {
        this.jdbc = jdbc;
        this.bookings = bookings;
        this.agencies = agencies;
        this.mappings = mappings;
        this.contacts = contacts;
    }

    /** Per unit, the agency of its most recently recorded owner use that has one, cancelled or not. */
    Map<Long, Agency> managingAgencies(Collection<Long> unitIds) {
        var result = new HashMap<Long, Agency>();
        if (unitIds.isEmpty()) {
            return result;
        }
        var agencyByUnit = new HashMap<Long, Long>();
        jdbc.query("SELECT DISTINCT ON (unit_id) unit_id, agency_id FROM vacationrental.bookings "
                        + "WHERE unit_id IN (:units) AND kind = 'OWNER' AND agency_id IS NOT NULL "
                        + "ORDER BY unit_id, created_at DESC, id DESC",
                new MapSqlParameterSource("units", unitIds),
                (RowCallbackHandler) rs -> agencyByUnit.put(rs.getLong("unit_id"), rs.getLong("agency_id")));
        var byId = new HashMap<Long, Agency>();
        agencies.findAllById(agencyByUnit.values()).forEach(a -> byId.put(a.getId(), a));
        agencyByUnit.forEach((unit, agency) -> {
            if (byId.containsKey(agency)) {
                result.put(unit, byId.get(agency));
            }
        });
        return result;
    }

    /** The mail for an owner use; HTTP 404 below EDITOR and for guest bookings. */
    BlockRequest request(Long userId, Long bookingId) {
        var details = bookings.get(userId, bookingId);
        var booking = details.booking();
        if (!details.canEdit() || !booking.isOwnerUse()) {
            throw ApiException.notFound(NOT_FOUND);
        }
        var agency = details.agency();
        var property = agency == null ? null : mappings.findByAgencyId(agency.getId()).stream()
                .filter(m -> m.getOwnerUserId().equals(userId) && m.getUnitId().equals(booking.getUnitId()))
                .map(UnitMapping::getPropertyName)
                .min(Comparator.naturalOrder())
                .orElse(null);
        if (property == null) {
            property = BookingNotifications.unitLabel(details.unit());
        }
        var arrival = booking.getArrival().format(DATE);
        var departure = booking.getDeparture().format(DATE);
        var nights = ChronoUnit.DAYS.between(booking.getArrival(), booking.getDeparture());
        var subject = "Eigentümerblockung " + property + ": " + arrival + " – " + departure;
        var text = "Guten Tag,\n\n"
                + "bitte blockieren Sie das Objekt " + property + " vom " + arrival + " bis " + departure + " ("
                + nights + (nights == 1 ? " Nacht" : " Nächte") + ") für eine Eigenbelegung.\n\n"
                + "Vielen Dank und freundliche Grüße\n"
                + contacts.ownDisplayName(userId);
        return new BlockRequest(agency == null ? null
                : new AgencyContact(agency.getId(), agency.getName(), agency.getContactEmail()), subject, text);
    }
}
