import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { createColumnHelper } from '@tanstack/react-table'
import { PlusIcon } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { DataTable } from '@/components/DataTable'
import { FormError } from '@/components/FormError'
import { PageHeader } from '@/components/PageHeader'
import { api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { formatDate } from '@/core/ledger/transactions/format'
import {
  UTILITY_STATEMENTS,
  useInvalidateUtility,
  useUtilityProperties,
  useUtilityStatements,
  utilityStatementPath,
  type UtilityStatement,
  type UtilityStatementSummary,
} from '../utility'

const column = createColumnHelper<UtilityStatementSummary>()

const columns = [
  column.accessor('propertyName', { header: 'Objekt', meta: { label: 'Objekt' } }),
  column.accessor('periodLabel', {
    header: 'Zeitraum',
    cell: (c) => `${formatDate(c.row.original.periodFrom)} – ${formatDate(c.row.original.periodTo)}`,
    meta: { label: 'Zeitraum' },
  }),
  column.accessor('state', {
    header: 'Status',
    cell: (c) =>
      c.getValue() === 'SETTLED' ? (
        <Badge variant="secondary">abgerechnet am {formatDate(c.row.original.settledOn!)}</Badge>
      ) : (
        <Badge variant="outline">Entwurf</Badge>
      ),
    meta: { label: 'Status' },
  }),
]

/** „Nebenkostenabrechnungen“ of the visible properties (spec utility-statements). */
export function NebenkostenPage() {
  const navigate = useNavigate()
  const { data = [], isLoading } = useUtilityStatements()
  const { data: properties = [] } = useUtilityProperties()
  const [starting, setStarting] = useState(false)

  return (
    <>
      <PageHeader
        title="Nebenkostenabrechnungen"
        description="Umlagefähige Kosten eines Objekts nach Schlüsseln auf die Mieter verteilen."
        actions={
          properties.length > 0 && (
            <Button onClick={() => setStarting(true)}>
              <PlusIcon />
              Abrechnung
            </Button>
          )
        }
      />
      <DataTable
        tableId="longtermrental.utility-statements"
        columns={columns}
        data={data}
        getRowId={(s) => String(s.id)}
        onRowClick={(s) => navigate(utilityStatementPath(s.id))}
        rowLabel={(s) => `Nebenkostenabrechnung ${s.propertyName} ${s.periodLabel}`}
        isLoading={isLoading}
        emptyText="Noch keine Nebenkostenabrechnungen."
      />
      {starting && (
        <StartDialog
          properties={properties}
          onClose={() => setStarting(false)}
          onStarted={(s) => navigate(utilityStatementPath(s.id))}
        />
      )}
    </>
  )
}

interface StartProps {
  properties: { id: number; name: string }[]
  onClose: () => void
  onStarted: (statement: UtilityStatement) => void
}

function StartDialog({ properties, onClose, onStarted }: StartProps) {
  const year = new Date().getFullYear() - 1
  const [propertyId, setPropertyId] = useState(properties.length === 1 ? String(properties[0].id) : '')
  const [from, setFrom] = useState(`${year}-01-01`)
  const [to, setTo] = useState(`${year}-12-31`)
  const [error, setError] = useState<string | null>(null)
  const invalidate = useInvalidateUtility()

  const start = useMutation({
    mutationFn: () =>
      api<UtilityStatement>(UTILITY_STATEMENTS, { method: 'POST', json: { propertyId: Number(propertyId), periodFrom: from, periodTo: to } }),
    onSuccess: async (statement) => {
      await invalidate()
      onStarted(statement)
    },
    onError: (err) => setError(errorMessage(err)),
  })

  function submit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    if (!propertyId) {
      setError('Bitte ein Objekt wählen.')
      return
    }
    start.mutate()
  }

  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-md">
        <form onSubmit={submit} className="space-y-4">
          <DialogHeader>
            <DialogTitle>Nebenkostenabrechnung</DialogTitle>
            <DialogDescription>Der Entwurf folgt den aktuellen Kosten und Mietverhältnissen, bis er abgerechnet wird.</DialogDescription>
          </DialogHeader>
          <div className="space-y-2">
            <Label htmlFor="us-property">Objekt</Label>
            <Select value={propertyId} onValueChange={setPropertyId}>
              <SelectTrigger id="us-property" className="w-full">
                <SelectValue placeholder="Objekt wählen" />
              </SelectTrigger>
              <SelectContent>
                {properties.map((p) => (
                  <SelectItem key={p.id} value={String(p.id)}>
                    {p.name}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="space-y-2">
              <Label htmlFor="us-from">Von</Label>
              <Input id="us-from" type="date" value={from} onChange={(e) => setFrom(e.target.value)} required />
            </div>
            <div className="space-y-2">
              <Label htmlFor="us-to">Bis</Label>
              <Input id="us-to" type="date" value={to} onChange={(e) => setTo(e.target.value)} required />
            </div>
          </div>
          <FormError message={error} />
          <DialogFooter>
            <Button type="button" variant="outline" onClick={onClose}>
              Abbrechen
            </Button>
            <Button type="submit" disabled={start.isPending}>
              Entwurf anlegen
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
