import { useState, type FormEvent } from 'react'
import { useMutation } from '@tanstack/react-query'
import { ArchiveIcon, ChevronDownIcon, ChevronRightIcon, GaugeIcon, PlusIcon, Trash2Icon } from 'lucide-react'
import { toast } from 'sonner'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { DateField } from '@/components/DateField'
import { DocumentList } from '@/components/DocumentList'
import { uploadDocument } from '@/components/documents'
import { FormError } from '@/components/FormError'
import { api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { formatDate, todayIso } from '@/core/ledger/transactions/format'
import { atLeast, type Property } from './api'
import {
  formatReading,
  measureLabel,
  meterKindLabel,
  parseReading,
  READING_DOCUMENT_TYPE,
  useInvalidateMeters,
  useMeters,
  type Meter,
  type MeterKind,
  type MeterMeasure,
} from './meters'

const WHOLE = 'whole'

/** „Zähler“ of a property and its units with readings (spec meters). */
export function MetersSection({ property }: { property: Property }) {
  const { data: meters = [] } = useMeters(property.id)
  const [adding, setAdding] = useState(false)
  const [reading, setReading] = useState<Meter | null>(null)
  const [open, setOpen] = useState<number | null>(null)
  const invalidate = useInvalidateMeters(property.id)
  const editableTargets = [
    ...(atLeast(property.myRole, 'EDITOR') ? [{ id: WHOLE, name: 'Ganzes Objekt' }] : []),
    ...property.units.filter((u) => atLeast(u.myRole, 'EDITOR') && !u.archived).map((u) => ({ id: String(u.id), name: u.name })),
  ]
  const groups = [
    { id: null as number | null, name: 'Ganzes Objekt' },
    ...property.units.map((u) => ({ id: u.id as number | null, name: property.multiUnit ? u.name : 'Wohnung' })),
  ]
    .map((g) => ({ ...g, meters: meters.filter((m) => m.unitId === g.id) }))
    .filter((g) => g.meters.length > 0)

  const action = useMutation({
    mutationFn: ({ url, method }: { url: string; method: 'POST' | 'DELETE'; done: string }) => api(url, { method }),
    onSuccess: async (_, { done }) => {
      await invalidate()
      toast.success(done)
    },
    onError: (err) => toast.error(errorMessage(err)),
  })

  return (
    <section className="mb-8 space-y-3" aria-labelledby="meters">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id="meters" className="text-lg font-semibold">
          Zähler
        </h2>
        {editableTargets.length > 0 && (
          <Button size="sm" variant="outline" onClick={() => setAdding(true)}>
            <PlusIcon />
            Zähler
          </Button>
        )}
      </div>
      {groups.length === 0 && <p className="text-sm text-muted-foreground">Noch keine Zähler erfasst.</p>}
      {groups.map((g) => (
        <div key={g.id ?? WHOLE} className="space-y-1">
          {(property.multiUnit || g.id === null) && <h3 className="text-sm font-medium">{g.name}</h3>}
          <ul className="divide-y rounded-md border text-sm" aria-label={`Zähler ${g.name}`}>
            {g.meters.map((m) => {
              const last = m.readings[0]
              const expanded = open === m.id
              return (
                <li key={m.id} className="px-3 py-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <Button
                      variant="ghost"
                      size="icon"
                      aria-label={`${expanded ? 'Verlauf schließen' : 'Verlauf zeigen'}: ${m.number}`}
                      aria-expanded={expanded}
                      onClick={() => setOpen(expanded ? null : m.id)}
                    >
                      {expanded ? <ChevronDownIcon /> : <ChevronRightIcon />}
                    </Button>
                    <div className="min-w-0 flex-1">
                      <div className="font-medium">
                        {meterKindLabel[m.kind]} · {m.number}
                        {m.archived && (
                          <Badge variant="secondary" className="ml-2">
                            archiviert
                          </Badge>
                        )}
                      </div>
                      <div className="text-xs text-muted-foreground">
                        {last
                          ? `${formatReading(last.value, m.measure)} am ${formatDate(last.date)}${last.consumption !== null ? ` · Verbrauch ${formatReading(last.consumption, m.measure)}` : ''}`
                          : 'noch keine Ablesung'}
                      </div>
                    </div>
                    {m.canEdit && !m.archived && (
                      <Button size="sm" variant="outline" onClick={() => setReading(m)}>
                        <GaugeIcon />
                        Ablesung erfassen
                      </Button>
                    )}
                    {m.canEdit && !m.archived && m.readings.length > 0 && (
                      <Button
                        variant="ghost"
                        size="icon"
                        aria-label={`${m.number} archivieren`}
                        disabled={action.isPending}
                        onClick={() => action.mutate({ url: `/api/meters/${m.id}/archive`, method: 'POST', done: 'Zähler archiviert.' })}
                      >
                        <ArchiveIcon />
                      </Button>
                    )}
                    {m.canEdit && m.readings.length === 0 && (
                      <Button
                        variant="ghost"
                        size="icon"
                        aria-label={`${m.number} löschen`}
                        disabled={action.isPending}
                        onClick={() => action.mutate({ url: `/api/meters/${m.id}`, method: 'DELETE', done: 'Zähler gelöscht.' })}
                      >
                        <Trash2Icon />
                      </Button>
                    )}
                  </div>
                  {m.note && <p className="ml-11 text-xs text-muted-foreground">{m.note}</p>}
                  {expanded && (
                    <ul className="mt-2 ml-11 space-y-2" aria-label={`Ablesungen ${m.number}`}>
                      {m.readings.length === 0 && <li className="text-muted-foreground">Keine Ablesungen.</li>}
                      {m.readings.map((r) => (
                        <li key={r.id} className="space-y-1 rounded-md border p-2">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="font-medium">{formatDate(r.date)}</span>
                            <span>{formatReading(r.value, m.measure)}</span>
                            {r.consumption !== null && (
                              <span className="text-muted-foreground">Verbrauch {formatReading(r.consumption, m.measure)}</span>
                            )}
                            {m.canEdit && (
                              <Button
                                variant="ghost"
                                size="icon"
                                className="ml-auto"
                                aria-label={`Ablesung vom ${formatDate(r.date)} löschen`}
                                disabled={action.isPending}
                                onClick={() => action.mutate({ url: `/api/meter-readings/${r.id}`, method: 'DELETE', done: 'Ablesung gelöscht.' })}
                              >
                                <Trash2Icon />
                              </Button>
                            )}
                          </div>
                          <DocumentList ownerType={READING_DOCUMENT_TYPE} ownerId={r.id} canEdit={m.canEdit} idPrefix={`reading-${r.id}`} />
                        </li>
                      ))}
                    </ul>
                  )}
                </li>
              )
            })}
          </ul>
        </div>
      ))}
      {adding && <MeterDialog propertyId={property.id} targets={editableTargets} onClose={() => setAdding(false)} />}
      {reading && <ReadingDialog meter={reading} propertyId={property.id} onClose={() => setReading(null)} />}
    </section>
  )
}

function MeterDialog({ propertyId, targets, onClose }: { propertyId: number; targets: { id: string; name: string }[]; onClose: () => void }) {
  const [target, setTarget] = useState(targets[targets.length > 1 && targets[0].id === WHOLE ? 1 : 0]?.id ?? WHOLE)
  const [kind, setKind] = useState<MeterKind>('HOT_WATER')
  const [measure, setMeasure] = useState<MeterMeasure>('CUBIC_METRES')
  const [number, setNumber] = useState('')
  const [note, setNote] = useState('')
  const [error, setError] = useState<string | null>(null)
  const invalidate = useInvalidateMeters(propertyId)

  const save = useMutation({
    mutationFn: () =>
      api(`/api/properties/${propertyId}/meters`, {
        json: { unitId: target === WHOLE ? null : Number(target), kind, measure, number, note },
      }),
    onSuccess: async () => {
      await invalidate()
      toast.success('Zähler angelegt.')
      onClose()
    },
    onError: (err) => setError(errorMessage(err)),
  })

  function chooseKind(k: MeterKind) {
    setKind(k)
    // The usual unit of measure for the kind.
    setMeasure(k === 'HEAT' ? 'UNITS' : k === 'ELECTRICITY' ? 'KWH' : 'CUBIC_METRES')
  }

  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-md">
        <form
          className="space-y-4"
          onSubmit={(e: FormEvent) => {
            e.preventDefault()
            setError(null)
            save.mutate()
          }}
        >
          <DialogHeader>
            <DialogTitle>Zähler anlegen</DialogTitle>
          </DialogHeader>
          {targets.length > 1 && (
            <div className="space-y-2">
              <Label htmlFor="mt-target">Wo</Label>
              <Select value={target} onValueChange={setTarget}>
                <SelectTrigger id="mt-target" className="w-full">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {targets.map((t) => (
                    <SelectItem key={t.id} value={t.id}>
                      {t.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          )}
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="space-y-2">
              <Label htmlFor="mt-kind">Art</Label>
              <Select value={kind} onValueChange={(v) => chooseKind(v as MeterKind)}>
                <SelectTrigger id="mt-kind" className="w-full">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {(Object.keys(meterKindLabel) as MeterKind[]).map((k) => (
                    <SelectItem key={k} value={k}>
                      {meterKindLabel[k]}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-2">
              <Label htmlFor="mt-measure">Einheit</Label>
              <Select value={measure} onValueChange={(v) => setMeasure(v as MeterMeasure)}>
                <SelectTrigger id="mt-measure" className="w-full">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {(Object.keys(measureLabel) as MeterMeasure[]).map((k) => (
                    <SelectItem key={k} value={k}>
                      {measureLabel[k]}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          </div>
          <div className="space-y-2">
            <Label htmlFor="mt-number">Zählernummer</Label>
            <Input id="mt-number" value={number} onChange={(e) => setNumber(e.target.value)} maxLength={64} required />
          </div>
          <div className="space-y-2">
            <Label htmlFor="mt-note">Notiz</Label>
            <Input id="mt-note" value={note} onChange={(e) => setNote(e.target.value)} maxLength={500} placeholder="z. B. im Keller links" />
          </div>
          <FormError message={error} />
          <DialogFooter>
            <Button type="button" variant="outline" onClick={onClose}>
              Abbrechen
            </Button>
            <Button type="submit" disabled={save.isPending}>
              Speichern
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}

function ReadingDialog({ meter, propertyId, onClose }: { meter: Meter; propertyId: number; onClose: () => void }) {
  const [date, setDate] = useState(todayIso())
  const [value, setValue] = useState('')
  const [photo, setPhoto] = useState<File | null>(null)
  const [error, setError] = useState<string | null>(null)
  const invalidate = useInvalidateMeters(propertyId)

  const save = useMutation({
    mutationFn: async (parsed: string) => {
      const saved = await api<{ id: number }>(`/api/meters/${meter.id}/readings`, { json: { date, value: parsed } })
      if (photo) await uploadDocument(READING_DOCUMENT_TYPE, saved.id, photo)
    },
    onSuccess: async () => {
      await invalidate()
      toast.success('Ablesung gespeichert.')
      onClose()
    },
    onError: (err) => setError(errorMessage(err)),
  })

  function submit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    const parsed = parseReading(value)
    if (parsed === null) {
      setError('Bitte einen gültigen Zählerstand angeben, z. B. 12.345,678.')
      return
    }
    save.mutate(parsed)
  }

  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-md">
        <form className="space-y-4" onSubmit={submit}>
          <DialogHeader>
            <DialogTitle>Ablesung erfassen</DialogTitle>
          </DialogHeader>
          <p className="text-sm text-muted-foreground">
            {meterKindLabel[meter.kind]} · {meter.number}
            {meter.readings[0] && ` · zuletzt ${formatReading(meter.readings[0].value, meter.measure)} am ${formatDate(meter.readings[0].date)}`}
          </p>
          <div className="space-y-2">
            <Label htmlFor="rd-date">Datum</Label>
            <DateField id="rd-date" label="Datum" value={date} onChange={setDate} required />
          </div>
          <div className="space-y-2">
            <Label htmlFor="rd-value">Zählerstand ({measureLabel[meter.measure]})</Label>
            <Input id="rd-value" inputMode="decimal" value={value} onChange={(e) => setValue(e.target.value)} required />
          </div>
          <div className="space-y-2">
            <Label htmlFor="rd-photo">Foto (optional)</Label>
            <Input id="rd-photo" type="file" accept="image/jpeg,image/png,image/webp,image/heic,.heic,application/pdf" onChange={(e) => setPhoto(e.target.files?.[0] ?? null)} />
          </div>
          <FormError message={error} />
          <DialogFooter>
            <Button type="button" variant="outline" onClick={onClose}>
              Abbrechen
            </Button>
            <Button type="submit" disabled={save.isPending}>
              Speichern
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
