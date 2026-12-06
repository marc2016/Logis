import { useEffect, useMemo, useState } from 'react'
import { useLocation, useNavigate, useSearchParams } from 'react-router'
import { CalendarPlusIcon, ChevronLeftIcon, ChevronRightIcon, PlusIcon } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { PageHeader } from '@/components/PageHeader'
import { todayIso } from '@/core/ledger/transactions/format'
import { BookingDialog } from '../BookingDialog'
import { backTo, bookingPath } from '../BookingPage.paths'
import { CalendarGrid } from '../CalendarGrid'
import { OwnerUseDialog } from '../OwnerUseDialog'
import { monthRange } from '../calendar'
import { IdSelect } from '../RentalFilters'
import { SubscriptionDialog } from '../SubscriptionDialog'
import { unitLabel, useCalendarYear, useRentalUnits } from '../api'

/** The year from the address: `year`, or the year of an old `month` link, otherwise the current year. */
function yearFrom(params: URLSearchParams, currentYear: number) {
  const raw = params.get('year') ?? params.get('month')?.slice(0, 4)
  const year = Number(raw)
  return Number.isInteger(year) && year >= 1900 && year <= 2999 ? year : currentYear
}

function nextDay(day: string) {
  const d = new Date(`${day}T00:00:00Z`)
  d.setUTCDate(d.getUTCDate() + 1)
  return d.toISOString().slice(0, 10)
}

/** Every day on which a stay that is not cancelled spends the night. */
function occupiedNights(bookings: { arrival: string; departure: string; status: string }[]) {
  const nights = new Set<string>()
  for (const b of bookings) {
    if (b.status === 'CANCELLED') continue
    for (let d = b.arrival; d < b.departure; d = nextDay(d)) nights.add(d)
  }
  return nights
}

const OVERLAP = 'Der Zeitraum überschneidet sich mit einer Buchung'

/** One unit, one row per month of a year plus its neighbouring months, paged by year. */
export function KalenderPage() {
  const [params, setParams] = useSearchParams()
  const { data: units = [], isLoading: unitsLoading } = useRentalUnits()
  const options = useMemo(
    () => [...units].sort((a, b) => Number(a.archived) - Number(b.archived) || unitLabel(a).localeCompare(unitLabel(b), 'de')),
    [units],
  )
  const unit = options.find((u) => u.id === Number(params.get('unitId'))) ?? options[0]
  const propertyId = unit?.propertyId ?? null
  const today = todayIso()
  const currentMonth = today.slice(0, 7)
  const currentYear = Number(currentMonth.slice(0, 4))
  const year = yearFrom(params, currentYear)
  const calendar = useCalendarYear(propertyId, year)
  const [recording, setRecording] = useState(false)
  const navigate = useNavigate()
  const location = useLocation()
  const [subscribing, setSubscribing] = useState(false)
  const canRecord = !!unit && !unit.archived && unit.myRole !== 'VIEWER'
  const data = calendar.data
  const bookings = useMemo(() => data?.units.find((u) => u.id === unit?.id)?.bookings ?? [], [data, unit?.id])
  const occupied = useMemo(() => occupiedNights(bookings), [bookings])
  // Picking an owner use: first tap the arrival day, then the departure day (change owner-use-request).
  const [arrival, setArrival] = useState<string | null>(null)
  const [hover, setHover] = useState<string | null>(null)
  const [pickError, setPickError] = useState<string | null>(null)
  const [picked, setPicked] = useState<{ unitId: number; arrival: string; departure: string } | null>(null)

  function cancelPick() {
    setArrival(null)
    setHover(null)
  }

  function pickDay(day: string) {
    setPickError(null)
    if (arrival === null || day <= arrival) {
      if (occupied.has(day)) return
      setArrival(day)
      setHover(null)
      return
    }
    for (let d = arrival; d < day; d = nextDay(d)) {
      if (occupied.has(d)) {
        setPickError(OVERLAP)
        cancelPick()
        return
      }
    }
    setPicked({ unitId: unit!.id, arrival, departure: day })
    cancelPick()
  }

  useEffect(() => {
    if (arrival === null) return
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && cancelPick()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [arrival])

  function update(changes: Record<string, string | number | undefined>) {
    const next = new URLSearchParams(params)
    Object.entries(changes).forEach(([k, v]) => (v === undefined ? next.delete(k) : next.set(k, String(v))))
    setParams(next, { replace: true })
  }

  /** A year in the address; the current year needs none. An old `month` parameter is dropped. */
  function showYear(next: number) {
    update({ year: next === currentYear ? undefined : next, month: undefined })
  }

  return (
    <>
      <PageHeader
        title="Kalender"
        description="Belegung der Ferienwohnungen, Monat für Monat."
        actions={
          canRecord && (
            <Button onClick={() => setRecording(true)}>
              <PlusIcon />
              Buchung
            </Button>
          )
        }
      />
      {!unitsLoading && options.length === 0 ? (
        <p className="text-muted-foreground">Es gibt noch keine Ferienwohnung. Lege unter „Immobilien“ ein Objekt mit der Nutzung Ferienvermietung an.</p>
      ) : (
        <>
          <div className="mb-4 flex flex-wrap items-end gap-3">
            <div className="w-64">
              <IdSelect
                id="cal-unit"
                label="Einheit"
                value={unit?.id}
                options={options.map((u) => ({ id: u.id, name: unitLabel(u) }))}
                onChange={(v) => update({ unitId: v })}
                allLabel="Einheit wählen"
              />
            </div>
            <div className="flex items-center gap-1" role="group" aria-label="Jahr">
              <Button variant="outline" size="icon" aria-label={`Jahr ${year - 1}`} onClick={() => showYear(year - 1)}>
                <ChevronLeftIcon />
              </Button>
              <span className="min-w-14 text-center font-medium tabular-nums" aria-live="polite">
                {year}
              </span>
              <Button variant="outline" size="icon" aria-label={`Jahr ${year + 1}`} onClick={() => showYear(year + 1)}>
                <ChevronRightIcon />
              </Button>
            </div>
            <Button variant="outline" onClick={() => showYear(currentYear)} disabled={year === currentYear}>
              Heute
            </Button>
            {unit && (
              <Button variant="outline" onClick={() => setSubscribing(true)}>
                <CalendarPlusIcon />
                Abonnieren
              </Button>
            )}
          </div>
          <p className="mb-3 flex gap-4 text-xs text-muted-foreground">
            <span className="inline-flex items-center gap-1">
              <span className="inline-block h-3 w-5 rounded border-2 border-primary" /> Geplant
            </span>
            <span className="inline-flex items-center gap-1">
              <span className="inline-block h-3 w-5 rounded bg-primary" /> Abgerechnet
            </span>
          </p>

          {canRecord && data && (
            <div className="mb-3 flex min-h-9 flex-wrap items-center gap-3 text-sm" aria-live="polite">
              {arrival ? (
                <>
                  <span className="font-medium">Abreisetag wählen</span>
                  <Button size="sm" variant="outline" onClick={cancelPick}>
                    Abbrechen
                  </Button>
                </>
              ) : pickError ? (
                <span role="alert" className="text-destructive">
                  {pickError}
                </span>
              ) : (
                <span className="text-muted-foreground">Für eine Eigenbelegung auf den Anreisetag und dann auf den Abreisetag tippen.</span>
              )}
            </div>
          )}
          {calendar.isLoading && <p className="text-muted-foreground">Wird geladen …</p>}
          {calendar.isError && <p className="text-destructive">Der Kalender konnte nicht geladen werden.</p>}
          {unit && data && (
            <CalendarGrid
              months={monthRange(data.from, data.to)}
              year={data.year}
              currentMonth={currentMonth}
              today={today}
              bookings={bookings}
              onOpen={(bookingId) => navigate(bookingPath(bookingId), { state: backTo(location) })}
              pick={canRecord ? { arrival, hover, occupied, onDay: pickDay, onHover: setHover } : undefined}
            />
          )}
        </>
      )}
      {subscribing && unit && (
        <SubscriptionDialog unitId={unit.id} unitName={unitLabel(unit)} onClose={() => setSubscribing(false)} />
      )}
      {picked && <OwnerUseDialog {...picked} onClose={() => setPicked(null)} />}
      {recording && <BookingDialog defaultUnitId={unit?.id} onClose={() => setRecording(false)} />}
    </>
  )
}
