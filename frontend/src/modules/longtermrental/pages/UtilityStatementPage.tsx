import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { ArrowLeftIcon, FileTextIcon, SendIcon, Trash2Icon } from 'lucide-react'
import { toast } from 'sonner'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { ConfirmButton } from '@/components/ConfirmButton'
import { Money } from '@/components/Money'
import { ApiError, api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { formatDate } from '@/core/ledger/transactions/format'
import { allocationLabel } from '@/core/realestate/api'
import { meterKindLabel } from '@/core/realestate/meters'
import { tenancyPath } from '../paths'
import {
  UTILITY_LIST,
  UTILITY_STATEMENTS,
  abs,
  resultLabel,
  useInvalidateUtility,
  useUtilityStatement,
  type UtilityCost,
  type UtilityStatement,
} from '../utility'

function keyLabel(cost: UtilityCost) {
  if (cost.allocation === 'CONSUMPTION' && cost.meterKind) {
    const base = cost.baseShare ? ` (${cost.baseShare} % nach Wohnfläche)` : ''
    return `nach Verbrauch ${meterKindLabel[cost.meterKind]}${base}`
  }
  return cost.allocation === 'DIRECT' ? `${allocationLabel.DIRECT} · ${cost.unitName ?? ''}` : allocationLabel[cost.allocation]
}

/** A utility statement: costs, results per tenancy, missing data, „Abrechnen“ and „Stornieren“ (design D6). */
export function UtilityStatementPage() {
  const { statementId } = useParams()
  const id = Number(statementId)
  const navigate = useNavigate()
  const { data: statement, error, isLoading } = useUtilityStatement(Number.isFinite(id) ? id : null)
  const invalidate = useInvalidateUtility()

  const action = useMutation({
    mutationFn: ({ path, method }: { path: string; method: 'POST' | 'DELETE'; done: string }) =>
      api<UtilityStatement | undefined>(`${UTILITY_STATEMENTS}/${id}${path}`, { method }),
    onSuccess: async (_, { method, done }) => {
      if (method === 'DELETE') navigate(UTILITY_LIST)
      await invalidate()
      toast.success(done)
    },
    onError: (err) => toast.error(errorMessage(err)),
  })

  const [problems, setProblems] = useState<string[]>([])
  const send = useMutation({
    mutationFn: (tenancyIds: number[]) =>
      api<{ statement: UtilityStatement; problems: string[] }>(`${UTILITY_STATEMENTS}/${id}/send`, { json: { tenancyIds } }),
    onSuccess: async (result) => {
      setProblems(result.problems)
      await invalidate()
      const sent = result.statement.results.filter((r) => r.sentAt).length
      toast.success(result.problems.length ? 'Versand abgeschlossen, mit Hinweisen.' : `Abrechnung gesendet (${sent}).`)
    },
    onError: (err) => toast.error(errorMessage(err)),
  })

  const backLink = (
    <Link to={UTILITY_LIST} className="inline-flex items-center gap-1 text-sm text-muted-foreground hover:text-foreground">
      <ArrowLeftIcon className="size-4" /> Zurück zu Nebenkostenabrechnungen
    </Link>
  )

  if (isLoading) {
    return <Skeleton className="h-8 w-64" />
  }
  if (!statement) {
    const notFound = !Number.isFinite(id) || (error instanceof ApiError && error.status === 404)
    return (
      <div className="space-y-4">
        {backLink}
        <p role="alert">{notFound ? 'Nebenkostenabrechnung nicht gefunden' : errorMessage(error)}</p>
      </div>
    )
  }

  const settled = statement.state === 'SETTLED'
  const tenantLabel = (tenants: string[]) => (tenants.length ? tenants.join(', ') : 'Mieterdaten gelöscht')

  return (
    <div className="space-y-8">
      {backLink}
      <header className="flex flex-wrap items-start justify-between gap-4">
        <div className="min-w-0 space-y-2">
          <h1 className="text-2xl font-semibold tracking-tight break-words">Nebenkostenabrechnung {statement.periodLabel}</h1>
          <dl className="flex flex-wrap items-center gap-x-6 gap-y-1 text-sm" aria-label="Wichtige Angaben">
            <div>
              <dt className="sr-only">Objekt</dt>
              <dd>
                <Link to={`/immobilien/${statement.propertyId}`} className="underline-offset-4 hover:underline">
                  {statement.propertyName}
                </Link>
              </dd>
            </div>
            <div>
              <dt className="sr-only">Zeitraum</dt>
              <dd className="font-medium">
                {formatDate(statement.periodFrom)} – {formatDate(statement.periodTo)}
              </dd>
            </div>
            <div>
              <dt className="sr-only">Status</dt>
              <dd>
                {settled ? <Badge variant="secondary">abgerechnet am {formatDate(statement.settledOn!)}</Badge> : <Badge variant="outline">Entwurf</Badge>}
              </dd>
            </div>
          </dl>
        </div>
        {statement.canEdit && (
          <div className="flex flex-wrap gap-2">
            {settled ? (
              <>
              <ConfirmButton
                variant="default"
                question={`Abrechnung an die Mieter senden? ${statement.results.filter((r) => r.emails.length > 0).length} Mails mit PDF gehen raus, mit Kopie an dich.`}
                disabled={send.isPending}
                onConfirm={() => send.mutate([])}
              >
                <SendIcon />
                Alle senden
              </ConfirmButton>
              <ConfirmButton
                question="Abrechnung stornieren? Die Einträge im Mietkonto und die PDFs werden entfernt."
                disabled={action.isPending}
                onConfirm={() => action.mutate({ path: '/cancel', method: 'POST', done: 'Abrechnung storniert.' })}
              >
                Stornieren
              </ConfirmButton>
              </>
            ) : (
              <>
                <ConfirmButton
                  question="Abrechnen? Kosten und Ergebnisse werden eingefroren, jeder Mieter bekommt ein PDF und das Ergebnis erscheint im Mietkonto."
                  variant="default"
                  disabled={action.isPending || statement.missing.length > 0}
                  onConfirm={() => action.mutate({ path: '/settle', method: 'POST', done: 'Abrechnung erstellt.' })}
                >
                  Abrechnen
                </ConfirmButton>
                <ConfirmButton
                  question="Entwurf löschen?"
                  disabled={action.isPending}
                  onConfirm={() => action.mutate({ path: '', method: 'DELETE', done: 'Entwurf gelöscht.' })}
                >
                  <Trash2Icon />
                  Löschen
                </ConfirmButton>
              </>
            )}
          </div>
        )}
      </header>

      {statement.missing.length > 0 && (
        <div role="status" aria-label="Fehlende Angaben" className="space-y-1 rounded-lg border border-amber-300 bg-amber-50 p-4 text-sm dark:border-amber-800 dark:bg-amber-950">
          <p className="font-medium">Vor dem Abrechnen fehlen noch Angaben:</p>
          <ul className="list-disc pl-5">
            {statement.missing.map((m) => (
              <li key={m}>{m}</li>
            ))}
          </ul>
          <p className="text-muted-foreground">
            Wohnflächen am{' '}
            <Link to={`/immobilien/${statement.propertyId}`} className="underline underline-offset-4">
              Objekt
            </Link>{' '}
            ergänzen, Personen im jeweiligen Mietverhältnis.
          </p>
        </div>
      )}

      {statement.hints.length > 0 && (
        <div role="note" aria-label="Hinweise" className="space-y-1 rounded-lg border p-4 text-sm">
          <p className="font-medium">Hinweise</p>
          <ul className="list-disc pl-5 text-muted-foreground">
            {statement.hints.map((h) => (
              <li key={h}>{h}</li>
            ))}
          </ul>
        </div>
      )}

      {problems.length > 0 && (
        <div role="status" aria-label="Hinweise zum Versand" className="space-y-1 rounded-lg border border-amber-300 bg-amber-50 p-4 text-sm dark:border-amber-800 dark:bg-amber-950">
          <p className="font-medium">Nicht gesendet:</p>
          <ul className="list-disc pl-5">
            {problems.map((p) => (
              <li key={p}>{p}</li>
            ))}
          </ul>
        </div>
      )}

      <section className="space-y-3" aria-labelledby="us-results">
        <h2 id="us-results" className="text-lg font-semibold">
          Ergebnis je Mietverhältnis
        </h2>
        {statement.results.length === 0 ? (
          <p className="text-sm text-muted-foreground">Kein Mietverhältnis im Zeitraum.</p>
        ) : (
          <div className="rounded-lg border">
            <Table aria-label="Ergebnisse">
              <TableHeader>
                <TableRow>
                  <TableHead>Mieter</TableHead>
                  <TableHead className="text-right">Tage</TableHead>
                  <TableHead className="text-right">Anteil</TableHead>
                  <TableHead className="text-right">Vorauszahlungen</TableHead>
                  <TableHead className="text-right">Ergebnis</TableHead>
                  {settled && <TableHead className="w-24" />}
                </TableRow>
              </TableHeader>
              <TableBody>
                {statement.results.map((r) => (
                  <TableRow key={r.tenancyId}>
                    <TableCell>
                      <Link to={tenancyPath(r.tenancyId)} className="font-medium underline-offset-4 hover:underline">
                        {tenantLabel(r.tenants)}
                      </Link>
                      <span className="block text-xs text-muted-foreground">
                        {statement.multiUnit ? `${r.unitName} · ` : ''}
                        {r.occupants !== null ? `${r.occupants} ${r.occupants === 1 ? 'Person' : 'Personen'}` : 'Personen fehlen'}
                      </span>
                      {settled && statement.canEdit && (
                        <span className="block text-xs text-muted-foreground">
                          {r.sentAt
                            ? `gesendet am ${formatDate(r.sentAt.slice(0, 10))} an ${r.sentTo}`
                            : r.emails.length
                              ? `noch nicht gesendet · an ${r.emails.join(', ')}`
                              : 'keine E-Mail-Adresse'}
                          {r.withoutEmail.length > 0 && r.emails.length > 0 && ` · ohne Adresse: ${r.withoutEmail.join(', ')}`}
                        </span>
                      )}
                    </TableCell>
                    <TableCell className="text-right">{r.days}</TableCell>
                    <TableCell className="text-right">
                      <Money amount={r.share} colored={false} />
                    </TableCell>
                    <TableCell className="text-right">
                      <Money amount={r.advances} colored={false} />
                    </TableCell>
                    <TableCell className="text-right font-medium whitespace-nowrap">
                      {resultLabel(r.result)} <Money amount={abs(r.result)} colored={false} />
                    </TableCell>
                    {settled && (
                      <TableCell className="text-right">
                        {statement.canEdit && r.emails.length > 0 && (
                          <Button
                            variant="ghost"
                            size="icon"
                            aria-label={`${r.sentAt ? 'Erneut senden' : 'An Mieter senden'}: ${tenantLabel(r.tenants)}`}
                            title={r.sentAt ? 'Erneut senden' : 'An Mieter senden'}
                            disabled={send.isPending}
                            onClick={() => send.mutate([r.tenancyId])}
                          >
                            <SendIcon />
                          </Button>
                        )}
                        {r.documentId !== null && (
                          <Button variant="ghost" size="icon" asChild>
                            <a href={`/api/documents/${r.documentId}?inline=true`} target="_blank" rel="noopener" aria-label={`PDF für ${tenantLabel(r.tenants)}`}>
                              <FileTextIcon />
                            </a>
                          </Button>
                        )}
                      </TableCell>
                    )}
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        )}
      </section>

      <section className="space-y-3" aria-labelledby="us-costs">
        <h2 id="us-costs" className="text-lg font-semibold">
          Umlagefähige Kosten
        </h2>
        {statement.costs.length === 0 ? (
          <p className="text-sm text-muted-foreground">Keine umlagefähigen Kosten im Zeitraum. Kosten mit Verteilerschlüssel am Objekt erfassen.</p>
        ) : (
          <div className="rounded-lg border">
            <Table aria-label="Kosten">
              <TableHeader>
                <TableRow>
                  <TableHead>Datum</TableHead>
                  <TableHead>Kosten</TableHead>
                  <TableHead>Schlüssel</TableHead>
                  <TableHead className="text-right">Betrag</TableHead>
                  {statement.results.map((r) => (
                    <TableHead key={r.tenancyId} className="text-right">
                      {statement.multiUnit ? r.unitName : tenantLabel(r.tenants)}
                    </TableHead>
                  ))}
                  <TableHead className="text-right">Eigentümer</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {statement.costs.map((c) => (
                  <TableRow key={c.costId}>
                    <TableCell className="whitespace-nowrap">{formatDate(c.date)}</TableCell>
                    <TableCell>{c.label}</TableCell>
                    <TableCell>{keyLabel(c)}</TableCell>
                    <TableCell className="text-right">
                      <Money amount={c.amount} colored={false} />
                    </TableCell>
                    {statement.results.map((r) => (
                      <TableCell key={r.tenancyId} className="text-right">
                        <Money amount={r.shares[String(c.costId)] ?? '0.00'} colored={false} />
                      </TableCell>
                    ))}
                    <TableCell className="text-right text-muted-foreground">
                      <Money amount={c.ownerShare} colored={false} />
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        )}
      </section>
    </div>
  )
}
