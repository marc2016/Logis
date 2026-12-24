import { useLocation, useNavigate } from 'react-router'
import { Badge } from '@/components/ui/badge'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { Money } from '@/components/Money'
import { PageHeader } from '@/components/PageHeader'
import { formatDate } from '@/core/ledger/transactions/format'
import { backTo } from '../BookingPage.paths'
import { unitLabel } from '../api'
import { invoicePath, invoiceStateLabel, invoiceStateVariant, useInvoices } from '../invoices'

/** Invoices of service providers read from mails, to review and confirm (spec service-invoices). */
export function RechnungenPage() {
  const { data: invoices = [], isLoading } = useInvoices()
  const navigate = useNavigate()
  const location = useLocation()

  return (
    <>
      <PageHeader title="Rechnungen" description="Rechnungen von Dienstleistern aus dem Posteingang, zum Prüfen und als Kosten der Einheit." />
      {isLoading ? null : invoices.length === 0 ? (
        <p className="text-sm text-muted-foreground">Noch keine Rechnungen. Sie kommen mit den Mails der Dienstleister.</p>
      ) : (
        <Table aria-label="Rechnungen">
          <TableHeader>
            <TableRow>
              <TableHead>Dienstleister</TableHead>
              <TableHead>Datum</TableHead>
              <TableHead className="hidden sm:table-cell">Einheit</TableHead>
              <TableHead>Status</TableHead>
              <TableHead className="text-right">Betrag</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {invoices.map((invoice) => (
              <TableRow key={invoice.id} className="cursor-pointer" onClick={() => navigate(invoicePath(invoice.id), { state: backTo(location) })}>
                <TableCell>
                  <a
                    href={invoicePath(invoice.id)}
                    className="font-medium hover:underline"
                    onClick={(e) => {
                      e.preventDefault()
                    }}
                  >
                    {invoice.provider} · Nr. {invoice.number}
                  </a>
                </TableCell>
                <TableCell>{formatDate(invoice.date)}</TableCell>
                <TableCell className="hidden sm:table-cell">{invoice.unit ? unitLabel(invoice.unit) : 'Einheit wählen'}</TableCell>
                <TableCell>
                  <div className="flex flex-wrap gap-1">
                    <Badge variant={invoiceStateVariant[invoice.state]}>{invoiceStateLabel[invoice.state]}</Badge>
                    {invoice.sumDiffers && <Badge variant="destructive">Summe weicht ab</Badge>}
                  </div>
                </TableCell>
                <TableCell className="text-right">
                  <Money amount={invoice.gross} colored={false} />
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
    </>
  )
}
