package app.logis.modules.vacationrental;

import app.logis.core.documents.DocumentOwnerType;
import app.logis.core.modules.ConditionalOnLogisModule;
import org.springframework.stereotype.Component;

/** The PDF of a service invoice: like the invoice itself, EDITOR on its unit or, without unit, its owner. */
@Component
@ConditionalOnLogisModule(VacationRentalConfiguration.MODULE_ID)
class ServiceInvoiceDocumentOwner implements DocumentOwnerType {

    private final ServiceInvoiceService invoices;

    ServiceInvoiceDocumentOwner(ServiceInvoiceService invoices) {
        this.invoices = invoices;
    }

    @Override
    public String type() {
        return ServiceInvoiceService.DOCUMENT_TYPE;
    }

    @Override
    public boolean canRead(Long ownerId, Long userId) {
        return invoices.canAccess(ownerId, userId);
    }

    @Override
    public boolean canWrite(Long ownerId, Long userId) {
        return invoices.canAccess(ownerId, userId);
    }
}
