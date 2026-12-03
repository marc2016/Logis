package app.logis.core.realestate;

import app.logis.core.documents.DocumentOwnerType;
import org.springframework.stereotype.Component;

/** Photos of meter readings (design D3 of change meters): read and changed like the meter. */
@Component
class ReadingDocumentOwner implements DocumentOwnerType {

    private final Meters meters;

    ReadingDocumentOwner(Meters meters) {
        this.meters = meters;
    }

    @Override
    public String type() {
        return Meters.READING_TYPE;
    }

    @Override
    public boolean canRead(Long ownerId, Long userId) {
        return meters.canReadReading(ownerId, userId);
    }

    @Override
    public boolean canWrite(Long ownerId, Long userId) {
        return meters.canWriteReading(ownerId, userId);
    }
}
