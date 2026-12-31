import { useId, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { DateField } from '@/components/DateField'
import { minusYears } from '@/components/dateInput'
import { todayIso } from '@/core/ledger/transactions/format'

const RANGES = [
  { label: '1 Jahr', years: 1 },
  { label: '2 Jahre', years: 2 },
  { label: '5 Jahre', years: 5 },
]

/** Chooses the date for a one-off fetch of older mails. */
export function OlderMails({ busy, onFetch }: { busy: boolean; onFetch: (from: string) => void }) {
  const id = useId()
  const [olderFrom, setOlderFrom] = useState('')
  const today = todayIso()
  return (
    <div className="space-y-2">
      <Label htmlFor={id}>Ältere Mails ab</Label>
      <div className="flex flex-wrap items-start gap-2">
        <ToggleGroup
          type="single"
          variant="outline"
          size="sm"
          value={RANGES.find((r) => minusYears(today, r.years) === olderFrom)?.label ?? ''}
          onValueChange={(label) => {
            const range = RANGES.find((r) => r.label === label)
            if (range) setOlderFrom(minusYears(today, range.years))
          }}
          aria-label="Zeitraum"
        >
          {RANGES.map((r) => (
            <ToggleGroupItem key={r.label} value={r.label}>
              {r.label}
            </ToggleGroupItem>
          ))}
        </ToggleGroup>
        <DateField id={id} label="Ältere Mails ab" value={olderFrom} onChange={setOlderFrom} max={today} />
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={!olderFrom || busy}
          onClick={() => onFetch(olderFrom)}
        >
          Ältere Mails abrufen
        </Button>
      </div>
      <p className="text-xs text-muted-foreground">Bereits abgerufene Mails werden übersprungen, es entstehen keine doppelten Einträge.</p>
    </div>
  )
}
