import { useState } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ArrowLeftIcon, FileTextIcon, TriangleAlertIcon } from 'lucide-react'
import { toast } from 'sonner'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { CategorySelect } from '@/components/CategorySelect'
import { ConfirmButton } from '@/components/ConfirmButton'
import { Money } from '@/components/Money'
import { useCategories } from '@/core/ledger/api'
import { formatDate } from '@/core/ledger/transactions/format'
import { ApiError, api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { formatEUR } from '@/lib/money'
import { bookingPath, type BackState } from '../BookingPage.paths'
import { rentalKeys, unitLabel, useRentalUnits } from '../api'
import { INVOICES, invoicePath, invoiceStateLabel, invoiceStateVariant, useInvoice, type Invoice } from '../invoices'

const LIST = '/ferienvermietung/rechnungen'

/** One invoice: unit, stays matched with bookings, categories for the other positions, confirm into costs. */
export function InvoicePage() {
  const { invoiceId } = useParams()
  const id = Number(invoiceId)
  const location = useLocation()
  const back = (location.state as BackState | null)?.back ?? LIST
  const { data: invoice, error, isLoading } = useInvoice(Number.isFinite(id) ? id : null)

  const backLink = (
    <Link to={back} className="inline-flex items-center gap-1 text-sm text-muted-foreground hover:text-foreground">
      <ArrowLeftIcon className="size-4" /> {back.startsWith('/posteingang') ? 'Zurück zum Posteingang' : 'Zurück zu Rechnungen'}
    </Link>
  )

  if (isLoading) {
    return <Skeleton className="h-8 w-64" />
  }
  if (!invoice) {
    const notFound = !Number.isFinite(id) || (error instanceof ApiError && error.status === 404)
    return (
      <div className="space-y-4">
        {backLink}
        <p role="alert">{notFound ? 'Rechnung nicht gefunden' : errorMessage(error)}</p>
      </div>
    )
  }
  return (
    <div className="space-y-6">
      {backLink}
      <InvoiceDetails key={`${invoice.id}:${invoice.version}`} invoice={invoice} />
    </div>
  )
}

function InvoiceDetails({ invoice }: { invoice: Invoice }) {
  const queryClient = useQueryClient()
  const { data: units = [] } = useRentalUnits()
  const { data: tree = [] } = useCategories()
  const categoryNames = new Map<number, string>()
  tree.forEach((c) => {
    categoryNames.set(c.id, c.name)
    c.children.forEach((child) => categoryNames.set(child.id, `${c.name} › ${child.name}`))
  })
  const editable = units.filter((u) => !u.archived && u.myRole !== 'VIEWER')
  const open = invoice.state === 'OPEN'
  const others = invoice.positions.filter((p) => p.stayFrom === null)
  // Starts from the stored categories, else the suggestions; the key of this component carries the invoice's version.
  const [categories, setCategories] = useState<Record<number, number | null>>(() => Object.fromEntries(others.map((p) => [p.line, p.categoryId ?? p.suggestedCategoryId])))
  const missing = others.filter((p) => categories[p.line] == null).length

  const action = useMutation({
    mutationFn: ({ path, body }: { path: string; body: object; done: string }) =>
      api<Invoice>(`${INVOICES}/${invoice.id}/${path}`, { method: path === 'unit' ? 'PUT' : 'POST', json: { version: invoice.version, ...body } }),
    onSuccess: async (updated, { done }) => {
      queryClient.setQueryData(['vacationrental', 'invoice', invoice.id], updated)
      await queryClient.invalidateQueries({ queryKey: rentalKeys.all })
      toast.success(done)
    },
    onError: (err) => toast.error(errorMessage(err)),
  })

  const positionsOf = (lines: number[]) => invoice.positions.filter((p) => lines.includes(p.line))

  return (
    <>
      <header className="flex flex-wrap items-start justify-between gap-4">
        <div className="space-y-2">
          <h1 className="text-2xl font-semibold tracking-tight">
            {invoice.provider} · Rechnung {invoice.number}
          </h1>
          <dl className="flex flex-wrap gap-x-6 gap-y-1 text-sm" aria-label="Wichtige Angaben">
            <div>
              <dt className="sr-only">Datum</dt>
              <dd>vom {formatDate(invoice.date)}</dd>
            </div>
            {invoice.unit && (
              <div>
                <dt className="sr-only">Einheit</dt>
                <dd>{unitLabel(invoice.unit)}</dd>
              </div>
            )}
            <div>
              <dt className="sr-only">Beträge</dt>
              <dd className="text-muted-foreground">
                netto {formatEUR(invoice.net)} · {Number(invoice.vatRate).toLocaleString('de-DE')} % MwSt.
              </dd>
            </div>
            <div>
              <dt className="sr-only">Gesamtbetrag</dt>
              <dd className="font-medium">
                Gesamt <Money amount={invoice.gross} colored={false} />
              </dd>
            </div>
            <div>
              <dt className="sr-only">Status</dt>
              <dd>
                <Badge variant={invoiceStateVariant[invoice.state]}>{invoiceStateLabel[invoice.state]}</Badge>
              </dd>
            </div>
          </dl>
        </div>
        <div className="flex flex-wrap gap-2">
          {invoice.documentId && (
            <Button asChild size="sm" variant="outline">
              <a href={`/api/documents/${invoice.documentId}?inline=true`} target="_blank" rel="noopener">
                <FileTextIcon />
                PDF
              </a>
            </Button>
          )}
          {open && (
            <>
              <Button
                size="sm"
                aria-describedby={missing > 0 ? 'invoice-missing' : undefined}
                disabled={!invoice.unit || missing > 0 || action.isPending}
                onClick={() => action.mutate({ path: 'confirm', body: { categories }, done: 'Rechnung bestätigt, Kosten angelegt.' })}
              >
                Bestätigen
              </Button>
              <ConfirmButton
                question="Rechnung verwerfen? Es werden keine Kosten angelegt."
                disabled={action.isPending}
                onConfirm={() => action.mutate({ path: 'discard', body: {}, done: 'Rechnung verworfen.' })}
              >
                Verwerfen
              </ConfirmButton>
            </>
          )}
          {invoice.state === 'CONFIRMED' && (
            <ConfirmButton
              question="Wieder öffnen? Die Kosten dieser Rechnung werden gelöscht."
              disabled={action.isPending}
              onConfirm={() => action.mutate({ path: 'reopen', body: {}, done: 'Rechnung wieder geöffnet.' })}
            >
              Wieder öffnen
            </ConfirmButton>
          )}
          {invoice.state === 'DISCARDED' && (
            <Button size="sm" variant="outline" disabled={action.isPending} onClick={() => action.mutate({ path: 'reopen', body: {}, done: 'Rechnung wieder geöffnet.' })}>
              Wieder öffnen
            </Button>
          )}
        </div>
      </header>

      {open && missing > 0 && (
        <p id="invoice-missing" className="text-sm text-muted-foreground">
          Noch {missing} {missing === 1 ? 'Position' : 'Positionen'} ohne Kategorie
        </p>
      )}

      {invoice.sumDiffers && (
        <p role="alert" className="flex items-center gap-2 text-sm text-red-700">
          <TriangleAlertIcon className="size-4" /> Summe weicht ab: Die Positionen ergeben nicht die Summe der Rechnung.
        </p>
      )}

      {open && (
        <div className="max-w-md space-y-2">
          <Label htmlFor="invoice-unit">Einheit</Label>
          <Select
            value={invoice.unit ? String(invoice.unit.id) : ''}
            onValueChange={(v) => action.mutate({ path: 'unit', body: { unitId: Number(v) }, done: 'Einheit gespeichert.' })}
          >
            <SelectTrigger id="invoice-unit" className="w-full">
              <SelectValue placeholder="Einheit wählen" />
            </SelectTrigger>
            <SelectContent>
              {editable.map((u) => (
                <SelectItem key={u.id} value={String(u.id)}>
                  {unitLabel(u)}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
          {!invoice.unit && <p className="text-xs text-muted-foreground">Logis merkt sich die Einheit für weitere Rechnungen dieses Dienstleisters.</p>}
        </div>
      )}

      {invoice.notes.length > 0 && (
        <ul role="status" aria-label="Abgleich mit Buchungen" className="space-y-1 rounded-md border border-amber-300 bg-amber-50 p-3 text-sm text-amber-900 dark:bg-amber-950 dark:text-amber-100">
          {invoice.notes.map((note) => (
            <li key={note}>{note}</li>
          ))}
        </ul>
      )}

      {invoice.stays.length > 0 && (
        <section className="space-y-2" aria-labelledby="invoice-stays">
          <h2 id="invoice-stays" className="text-lg font-semibold">
            Aufenthalte
          </h2>
          <Table aria-label="Aufenthalte">
            <TableHeader>
              <TableRow>
                <TableHead>Zeitraum</TableHead>
                <TableHead>Buchung</TableHead>
                <TableHead className="hidden sm:table-cell">Positionen</TableHead>
                <TableHead className="text-right">Netto</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {invoice.stays.map((stay) => (
                <TableRow key={`${stay.from}:${stay.to}`}>
                  <TableCell>
                    {formatDate(stay.from)} – {formatDate(stay.to)}
                  </TableCell>
                  <TableCell>
                    {stay.bookingId ? (
                      <Link to={bookingPath(stay.bookingId)} state={{ back: invoicePath(invoice.id) }} className="hover:underline">
                        {stay.guest ?? 'Buchung'}
                      </Link>
                    ) : (
                      <span className="text-muted-foreground">kein Aufenthalt in Logis</span>
                    )}
                  </TableCell>
                  <TableCell className="hidden text-muted-foreground sm:table-cell">
                    {positionsOf(stay.lines)
                      .map((p) => p.description.split(',')[0])
                      .join(', ')}
                  </TableCell>
                  <TableCell className="text-right">
                    <Money amount={stay.net} colored={false} />
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </section>
      )}

      {others.length > 0 && (
        <section className="space-y-2" aria-labelledby="invoice-others">
          <h2 id="invoice-others" className="text-lg font-semibold">
            Weitere Positionen
          </h2>
          <Table aria-label="Weitere Positionen">
            <TableHeader>
              <TableRow>
                <TableHead>Bezeichnung</TableHead>
                <TableHead className="w-64">Kategorie</TableHead>
                <TableHead className="text-right">Netto</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {others.map((p) => (
                <TableRow key={p.line}>
                  <TableCell className="whitespace-normal">
                    {p.position}. {p.description}
                    {Number(p.quantity) !== 1 && <span className="text-muted-foreground"> ({Number(p.quantity).toLocaleString('de-DE')})</span>}
                  </TableCell>
                  <TableCell>
                    {open ? (
                      <div className="flex flex-col items-start gap-1">
                        <CategorySelect
                          id={`category-${p.line}`}
                          value={categories[p.line] ?? null}
                          onChange={(value) => setCategories((c) => ({ ...c, [p.line]: value }))}
                          kinds={['EXPENSE']}
                          noneLabel="Kategorie wählen"
                        />
                        {p.suggestedCategoryId !== null && categories[p.line] === p.suggestedCategoryId && <Badge variant="outline">Vorschlag</Badge>}
                      </div>
                    ) : (
                      (p.categoryId && categoryNames.get(p.categoryId)) || '–'
                    )}
                  </TableCell>
                  <TableCell className="text-right">
                    <Money amount={p.net} colored={false} />
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </section>
      )}

      {invoice.costs.length > 0 && (
        <p className="text-sm text-muted-foreground">
          {invoice.costs.length} Kosten der Einheit angelegt, zusammen {formatEUR(invoice.costs.reduce((sum, c) => sum + Number(c.amount), 0).toFixed(2))}.
        </p>
      )}
    </>
  )
}
