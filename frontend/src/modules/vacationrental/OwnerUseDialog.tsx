import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { CopyIcon, MailIcon } from 'lucide-react'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { formatDate } from '@/core/ledger/transactions/format'
import { BookingForm } from './BookingForm'

/** The mail asking the managing agency to block an owner use, as the server builds it (change owner-use-request). */
export interface BlockRequest {
  agency: { id: number; name: string; contactEmail: string | null } | null
  subject: string
  text: string
}

async function copy(value: string, done: string) {
  try {
    await navigator.clipboard.writeText(value)
    toast.success(done)
  } catch {
    toast.error('Kopieren nicht möglich.')
  }
}

/** Recipient, editable subject and text of the mail, to copy or to open in the mail program; edits are not stored. */
export function BlockRequestMail({ bookingId }: { bookingId: number }) {
  const { data, error, isLoading } = useQuery({
    queryKey: ['vacationrental', 'block-request', bookingId] as const,
    queryFn: () => api<BlockRequest>(`/api/vacationrental/bookings/${bookingId}/block-request`),
  })
  if (isLoading) return <p className="text-sm text-muted-foreground">Wird geladen …</p>
  if (error || !data) return <p className="text-sm text-destructive">{errorMessage(error)}</p>
  return <MailFields request={data} />
}

function MailFields({ request }: { request: BlockRequest }) {
  const [subject, setSubject] = useState(request.subject)
  const [text, setText] = useState(request.text)
  const to = request.agency?.contactEmail ?? ''
  const mailto = `mailto:${encodeURIComponent(to).replace(/%40/g, '@')}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(text)}`

  return (
    <section className="space-y-4" aria-label="Mail an Verwalter">
      <div className="space-y-1">
        <Label>An</Label>
        {request.agency === null ? (
          <p className="text-sm text-muted-foreground">Kein Verwalter hinterlegt</p>
        ) : to ? (
          <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
            <span className="min-w-0 flex-1 text-sm break-all">
              {request.agency.name} &lt;{to}&gt;
            </span>
            <Button type="button" size="sm" variant="outline" onClick={() => copy(to, 'Adresse kopiert.')}>
              <CopyIcon />
              Adresse kopieren
            </Button>
          </div>
        ) : (
          <p className="text-sm text-muted-foreground">Keine Kontaktadresse für {request.agency.name}</p>
        )}
      </div>
      <div className="space-y-1">
        <Label htmlFor="br-subject">Betreff</Label>
        <div className="flex flex-col gap-2 sm:flex-row">
          <Textarea id="br-subject" value={subject} onChange={(e) => setSubject(e.target.value.replace(/\n/g, ' '))} rows={2} className="min-h-0 resize-none" />
          <Button type="button" variant="outline" onClick={() => copy(subject, 'Betreff kopiert.')}>
            Betreff kopieren
          </Button>
        </div>
      </div>
      <div className="space-y-1">
        <Label htmlFor="br-text">Text</Label>
        <Textarea id="br-text" value={text} onChange={(e) => setText(e.target.value)} rows={9} />
      </div>
      <div className="flex flex-wrap gap-2">
        <Button type="button" onClick={() => copy(text, 'Text kopiert.')}>
          <CopyIcon />
          Text kopieren
        </Button>
        <Button asChild variant="outline">
          <a href={mailto}>
            <MailIcon />
            Im Mailprogramm öffnen
          </a>
        </Button>
      </div>
    </section>
  )
}

interface DialogProps {
  unitId: number
  arrival: string
  departure: string
  onClose: () => void
}

/** Records an owner use for a period picked in the calendar, then shows the mail to the managing agency. */
export function OwnerUseDialog({ unitId, arrival, departure, onClose }: DialogProps) {
  const [saved, setSaved] = useState<number | null>(null)
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>{saved === null ? 'Eigenbelegung eintragen' : 'Mail an Verwalter'}</DialogTitle>
          <DialogDescription>
            {formatDate(arrival)} – {formatDate(departure)}
          </DialogDescription>
        </DialogHeader>
        {saved === null ? (
          <BookingForm
            booking={null}
            defaultUnitId={unitId}
            defaults={{ kind: 'OWNER', arrival, departure }}
            lockKind
            onCancel={onClose}
            onSaved={({ saved: booking, failed }) => {
              if (failed.length) toast.error(`Die Eigenbelegung wurde gespeichert, aber nicht alle Dokumente: ${failed.join('; ')}`)
              else toast.success('Eigenbelegung eingetragen.')
              setSaved(booking.id)
            }}
          />
        ) : (
          <>
            <BlockRequestMail bookingId={saved} />
            <div className="flex justify-end">
              <Button variant="outline" onClick={onClose}>
                Schließen
              </Button>
            </div>
          </>
        )}
      </DialogContent>
    </Dialog>
  )
}

/** „Mail an Verwalter“ for an existing owner use, e.g. from its page. */
export function BlockRequestDialog({ bookingId, onClose }: { bookingId: number; onClose: () => void }) {
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>Mail an Verwalter</DialogTitle>
          <DialogDescription>Text kopieren oder im Mailprogramm öffnen. Änderungen werden nicht gespeichert.</DialogDescription>
        </DialogHeader>
        <BlockRequestMail bookingId={bookingId} />
      </DialogContent>
    </Dialog>
  )
}
