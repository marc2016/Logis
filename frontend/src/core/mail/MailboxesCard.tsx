import { useEffect, useRef, useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { PlusIcon } from 'lucide-react'
import { toast } from 'sonner'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { ShareDialog } from '@/components/ShareDialog'
import { roleLabel } from '@/core/ledger/api'
import { api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { isRunning, mailKeys, useFetchStatus, type FetchStatus, type Mailbox, type Mailboxes } from './api'
import { FetchProgress } from './FetchProgress'
import { MailboxDialog } from './MailboxDialog'
import { OlderMails } from './OlderMails'

const dateTime = new Intl.DateTimeFormat('de-DE', { dateStyle: 'short', timeStyle: 'short' })

const SHARE_DESCRIPTION =
  'Wer Zugriff hat, sieht alle Mails dieses Postfachs samt Gastdaten und Anhängen. Bearbeiten: Mails zusätzlich verarbeiten, ignorieren, löschen und abrufen. ' +
  'Zugangsdaten sieht nur, wer das Postfach eingerichtet hat. Objekte und Buchungen werden damit nicht freigegeben.'

/** One mailbox with its state and what the user may do with it. */
function MailboxRow({ mailbox, status, onEdit, onShare }: { mailbox: Mailbox; status: FetchStatus | undefined; onEdit: () => void; onShare: () => void }) {
  const queryClient = useQueryClient()
  const [older, setOlder] = useState(false)
  const own = mailbox.role === 'OWNER'
  const base = `/api/mail/mailboxes/${mailbox.id}`
  const trigger = useMutation({
    mutationFn: ({ url, body }: { url: string; body?: unknown }) => api<FetchStatus | undefined>(url, { method: 'POST', json: body ?? {} }),
    onSuccess: (started) => {
      if (started) {
        queryClient.setQueryData<FetchStatus[]>(mailKeys.fetchStatus, (all = []) => [...all.filter((s) => s.mailboxId !== mailbox.id), started])
      } else toast.info('Der Abruf ist ausgeschaltet.')
    },
    onError: (err) => toast.error(errorMessage(err)),
  })
  const running = isRunning(status)
  const busy = trigger.isPending || running

  // When a fetch ends, show its mails and the new time of the last fetch.
  const wasRunning = useRef(running)
  useEffect(() => {
    if (wasRunning.current && !running) void queryClient.invalidateQueries({ queryKey: mailKeys.all })
    wasRunning.current = running
  }, [running, queryClient])

  return (
    <li className="space-y-3 p-4 text-sm" aria-label={`Postfach ${mailbox.name}`}>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0 flex-1 basis-52">
          <div className="flex flex-wrap items-center gap-2">
            <span className="min-w-0 font-medium break-words">{mailbox.name}</span>
            {own && mailbox.shared && <Badge variant="outline">Geteilt</Badge>}
            {!own && <Badge variant="outline">{roleLabel[mailbox.role]}</Badge>}
            {!mailbox.enabled && <Badge variant="secondary">Abruf ausgeschaltet</Badge>}
          </div>
          <p className="text-muted-foreground">
            {!own && `Von ${mailbox.ownerName} · `}Letzter Abruf: {mailbox.lastPollAt ? dateTime.format(new Date(mailbox.lastPollAt)) : 'noch keiner'}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {mailbox.role !== 'VIEWER' && (
            <>
              <Button type="button" variant="outline" size="sm" disabled={busy} onClick={() => trigger.mutate({ url: `${base}/poll` })}>
                Jetzt abrufen
              </Button>
              <Button type="button" variant="outline" size="sm" aria-expanded={older} onClick={() => setOlder(!older)}>
                Ältere Mails
              </Button>
            </>
          )}
          <Button type="button" variant="outline" size="sm" onClick={onShare}>
            Freigaben
          </Button>
          {own && (
            <Button type="button" variant="outline" size="sm" onClick={onEdit}>
              Einstellungen
            </Button>
          )}
        </div>
      </div>
      {mailbox.lastError && !status && (
        <p className="text-destructive" role="alert">
          {mailbox.lastError}
        </p>
      )}
      <FetchProgress status={status} />
      {older && <OlderMails busy={busy} onFetch={(from) => trigger.mutate({ url: `${base}/fetch-older`, body: { from } })} />}
    </li>
  )
}

/** The user's own mailboxes and those shared with them. */
export function MailboxesCard({ data }: { data: Mailboxes }) {
  const { data: statuses } = useFetchStatus()
  // The ID of the mailbox being changed, or „new“.
  const [editing, setEditing] = useState<number | 'new' | null>(null)
  const [sharing, setSharing] = useState<Mailbox | null>(null)
  const edited = data.mailboxes.find((m) => m.id === editing) ?? null

  return (
    <Card className="mb-6">
      <CardHeader>
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0 flex-1 basis-52 space-y-1.5">
            <CardTitle>Postfächer</CardTitle>
            <CardDescription>Logis liest daraus z. B. Buchungsmails deiner Vermittler. Jedes Postfach lässt sich mit anderen Benutzern teilen.</CardDescription>
          </div>
          <Button type="button" size="sm" onClick={() => setEditing('new')}>
            <PlusIcon />
            Postfach hinzufügen
          </Button>
        </div>
      </CardHeader>
      <CardContent className="space-y-4">
        {data.mailboxes.length === 0 ? (
          <p className="text-sm text-muted-foreground">Noch kein Postfach eingerichtet.</p>
        ) : (
          <ul className="divide-y rounded-lg border" aria-label="Postfächer">
            {data.mailboxes.map((m) => (
              <MailboxRow
                key={m.id}
                mailbox={m}
                status={statuses?.find((s) => s.mailboxId === m.id)}
                onEdit={() => setEditing(m.id)}
                onShare={() => setSharing(m)}
              />
            ))}
          </ul>
        )}
        <Alert>
          <AlertDescription>
            {data.aiEnabled
              ? 'KI ist aktiv: Mails, die Logis nicht selbst erkennt, werden samt Gastdaten an Anthropic (Claude) gesendet und dort ausgelesen.'
              : 'KI ist ausgeschaltet: Mails, die Logis nicht selbst erkennt, bleiben als „Nicht erkannt“ im Posteingang.'}
          </AlertDescription>
        </Alert>
      </CardContent>
      {(editing === 'new' || edited) && <MailboxDialog key={editing} mailbox={edited} onClose={() => setEditing(null)} />}
      {sharing && (
        <ShareDialog
          objectType="mailbox"
          objectId={sharing.id}
          objectName={sharing.name}
          roles={['VIEWER', 'EDITOR']}
          description={SHARE_DESCRIPTION}
          open
          onOpenChange={(open) => !open && setSharing(null)}
        />
      )}
    </Card>
  )
}
