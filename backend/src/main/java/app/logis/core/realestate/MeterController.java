package app.logis.core.realestate;

import app.logis.core.auth.LogisPrincipal;
import com.fasterxml.jackson.annotation.JsonFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Meters and readings (spec meters; design D2 of change meters). */
@RestController
@RequestMapping("/api")
class MeterController {

    record MeterRequest(Long unitId, Meters.Kind kind, String number, Meters.Measure measure, String note) {

        Meters.MeterInput input() {
            return new Meters.MeterInput(unitId, kind, number, measure, note);
        }
    }

    record ReadingRequest(LocalDate date, BigDecimal value) {
    }

    /** {@code consumption}: to the reading before, null for the first. */
    record ReadingView(Long id, LocalDate date, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal value,
            @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal consumption) {
    }

    /** Readings newest first. */
    record MeterView(Long id, Long unitId, Meters.Kind kind, String number, Meters.Measure measure, String note,
            boolean archived, boolean canEdit, long version, List<ReadingView> readings) {

        static MeterView of(Meters.Meter m, boolean canEdit) {
            var views = new ArrayList<ReadingView>();
            Meters.Reading before = null;
            for (var r : m.readings()) {
                views.add(new ReadingView(r.id(), r.date(), r.value(), before == null ? null : r.value().subtract(before.value())));
                before = r;
            }
            return new MeterView(m.id(), m.unitId(), m.kind(), m.number(), m.measure(), m.note(), m.archived(), canEdit,
                    m.version(), views.reversed());
        }
    }

    private final Meters meters;

    MeterController(Meters meters) {
        this.meters = meters;
    }

    @GetMapping("/properties/{propertyId}/meters")
    List<MeterView> list(@PathVariable Long propertyId, @AuthenticationPrincipal LogisPrincipal me) {
        return meters.visible(me.userId(), propertyId).stream().map(e -> MeterView.of(e.getKey(), e.getValue())).toList();
    }

    @PostMapping("/properties/{propertyId}/meters")
    @ResponseStatus(HttpStatus.CREATED)
    MeterView create(@PathVariable Long propertyId, @RequestBody MeterRequest body, @AuthenticationPrincipal LogisPrincipal me) {
        return MeterView.of(meters.create(me.userId(), propertyId, body.input()), true);
    }

    @PutMapping("/meters/{id}")
    MeterView update(@PathVariable Long id, @RequestBody MeterRequest body, @AuthenticationPrincipal LogisPrincipal me) {
        return MeterView.of(meters.update(me.userId(), id, body.input()), true);
    }

    @PostMapping("/meters/{id}/archive")
    MeterView archive(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return MeterView.of(meters.setArchived(me.userId(), id, true), true);
    }

    @PostMapping("/meters/{id}/restore")
    MeterView restore(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        return MeterView.of(meters.setArchived(me.userId(), id, false), true);
    }

    @DeleteMapping("/meters/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        meters.delete(me.userId(), id);
    }

    @PostMapping("/meters/{id}/readings")
    @ResponseStatus(HttpStatus.CREATED)
    Meters.Reading addReading(@PathVariable Long id, @RequestBody ReadingRequest body, @AuthenticationPrincipal LogisPrincipal me) {
        return meters.addReading(me.userId(), id, body.date(), body.value());
    }

    @PutMapping("/meter-readings/{id}")
    Meters.Reading updateReading(@PathVariable Long id, @RequestBody ReadingRequest body,
            @AuthenticationPrincipal LogisPrincipal me) {
        return meters.updateReading(me.userId(), id, body.date(), body.value());
    }

    @DeleteMapping("/meter-readings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteReading(@PathVariable Long id, @AuthenticationPrincipal LogisPrincipal me) {
        meters.deleteReading(me.userId(), id);
    }
}
