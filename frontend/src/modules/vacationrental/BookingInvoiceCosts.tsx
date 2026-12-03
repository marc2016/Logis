import { Link } from 'react-router'
import { Money } from '@/components/Money'
import { formatDate } from '@/core/ledger/transactions/format'
import { bookingPath } from './BookingPage.paths'
import { invoicePath, useBookingInvoiceCosts } from './invoices'

/** Costs of service invoices for this booking, e.g. the cleaning (spec service-invoices, „Confirm an invoice“). */
export function BookingInvoiceCosts({ bookingId }: { bookingId: number }) {
  const { data } = useBookingInvoiceCosts(bookingId)
  if (!data || data.items.length === 0) return null
  return (
    <section className="max-w-2xl space-y-2" aria-labelledby="booking-costs">
      <h2 id="booking-costs" className="text-lg font-semibold">
        Kosten
      </h2>
      <ul className="space-y-1 text-sm">
        {data.items.map((item, i) => (
          <li key={i} className="flex justify-between gap-4">
            <Link to={invoicePath(item.invoiceId)} state={{ back: bookingPath(bookingId) }} className="hover:underline">
              {item.provider} · Rechnung {item.invoiceNumber} vom {formatDate(item.invoiceDate)}
            </Link>
            <Money amount={item.amount} colored={false} />
          </li>
        ))}
      </ul>
      <p className="flex justify-between gap-4 border-t pt-1 text-sm font-medium">
        <span>Summe</span>
        <Money amount={data.total} colored={false} />
      </p>
    </section>
  )
}
