import { useState, type FormEvent } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { ConfirmButton } from '@/components/ConfirmButton'
import { DateField } from '@/components/DateField'
import { FormError } from '@/components/FormError'
import { todayIso } from '@/core/ledger/transactions/format'
import { api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { mailKeys, type Mailbox } from './api'
import { FolderPicker } from './FolderPicker'

const dateTime = new Intl.DateTimeFormat('de-DE', { dateStyle: 'short', timeStyle: 'short' })

/** Sets up a mailbox or changes one the user set up; the password is never shown, only replaced. */
export function MailboxDialog({ mailbox, onClose }: { mailbox: Mailbox | null; onClose: () => void }) {
  const queryClient = useQueryClient()
  const settings = mailbox?.settings
  const [name, setName] = useState(mailbox?.name ?? '')
  const [host, setHost] = useState(settings?.host ?? '')
  const [port, setPort] = useState(String(settings?.port ?? 993))
  const [username, setUsername] = useState(settings?.username ?? '')
  const [password, setPassword] = useState('')
  const [folders, setFolders] = useState(settings?.folders ?? ['INBOX'])
  const [useTls, setUseTls] = useState(settings?.useTls ?? true)
  const [cutoffDate, setCutoffDate] = useState(settings?.cutoffDate ?? todayIso())
  const [enabled, setEnabled] = useState(mailbox?.enabled ?? true)
  const [error, setError] = useState<string | null>(null)
  const refresh = () => queryClient.invalidateQueries({ queryKey: mailKeys.all })
  const url = mailbox ? `/api/mail/mailboxes/${mailbox.id}` : '/api/mail/mailboxes'

  const save = useMutation({
    mutationFn: () =>
      api<Mailbox>(url, {
        method: mailbox ? 'PUT' : 'POST',
        json: { name, host, port: Number(port), username, password, folders, useTls, cutoffDate, enabled },
      }),
    onSuccess: async () => {
      await refresh()
      toast.success('Postfach gespeichert und erreichbar.')
      onClose()
    },
    onError: (err) => setError(errorMessage(err)),
  })
  const consent = useMutation({
    mutationFn: (allowed: boolean) => api<Mailbox>(`${url}/export-consent`, { method: 'PUT', json: { allowed } }),
    onSuccess: async (saved) => {
      await refresh()
      toast.success(saved.settings?.adminExportAllowed ? 'Export durch Admins erlaubt.' : 'Export durch Admins nicht mehr erlaubt.')
    },
    onError: (err) => toast.error(errorMessage(err)),
  })
  const remove = useMutation({
    mutationFn: () => api(url, { method: 'DELETE' }),
    onSuccess: async () => {
      await refresh()
      toast.success('Postfach entfernt.')
      onClose()
    },
    onError: (err) => toast.error(errorMessage(err)),
  })

  function submit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    save.mutate()
  }

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="max-h-[90vh] grid-cols-[minmax(0,1fr)] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>{mailbox ? `Einstellungen: ${mailbox.name}` : 'Postfach hinzufügen'}</DialogTitle>
          <DialogDescription>
            Logis liest Mails aus den gewählten Ordnern dieses IMAP-Postfachs, alle paar Minuten und ab dem Stichtag. Mails werden dort nicht verändert.
          </DialogDescription>
        </DialogHeader>
        <form onSubmit={submit} className="space-y-4">
          <div className="grid gap-4 sm:grid-cols-3">
            <div className="space-y-2 sm:col-span-3">
              <Label htmlFor="mb-name">Name</Label>
              <Input id="mb-name" value={name} onChange={(e) => setName(e.target.value)} placeholder="z. B. Vermittler" maxLength={100} required />
            </div>
            <div className="space-y-2 sm:col-span-2">
              <Label htmlFor="mb-host">IMAP-Server</Label>
              <Input id="mb-host" value={host} onChange={(e) => setHost(e.target.value)} placeholder="imap.example.org" required />
            </div>
            <div className="space-y-2">
              <Label htmlFor="mb-port">Port</Label>
              <Input id="mb-port" type="number" value={port} onChange={(e) => setPort(e.target.value)} required />
            </div>
            <div className="space-y-2">
              <Label htmlFor="mb-user">Benutzername</Label>
              <Input id="mb-user" value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="off" required />
            </div>
            <div className="space-y-2">
              <Label htmlFor="mb-password">Passwort</Label>
              <Input
                id="mb-password"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder={settings ? 'gespeichert – leer lassen zum Behalten' : ''}
                autoComplete="new-password"
                required={!settings}
              />
            </div>
            <div className="space-y-2">
              <Label htmlFor="mb-cutoff">Stichtag</Label>
              <DateField id="mb-cutoff" label="Stichtag" value={cutoffDate} onChange={setCutoffDate} required />
            </div>
          </div>
          <FolderPicker mailboxId={mailbox?.id ?? null} connection={{ host, port: Number(port), username, password, useTls }} chosen={folders} onChange={setFolders} />
          <div className="flex flex-wrap gap-6 text-sm">
            <label className="inline-flex items-center gap-2">
              <Checkbox checked={useTls} onCheckedChange={(v) => setUseTls(v === true)} aria-label="Verschlüsselt (TLS)" />
              Verschlüsselt (TLS)
            </label>
            <label className="inline-flex items-center gap-2">
              <Checkbox checked={enabled} onCheckedChange={(v) => setEnabled(v === true)} aria-label="Abruf aktiv" />
              Abruf aktiv
            </label>
          </div>
          <FormError message={error} />
          <Button type="submit" disabled={save.isPending}>
            Speichern
          </Button>
        </form>

        {mailbox && settings && (
          <div className="space-y-2 border-t pt-4 text-sm">
            <label className="inline-flex items-center gap-2">
              <Checkbox
                checked={settings.adminExportAllowed}
                disabled={consent.isPending}
                onCheckedChange={(v) => consent.mutate(v === true)}
                aria-label="Admins dürfen meine Mails pseudonymisiert exportieren"
              />
              Admins dürfen meine Mails pseudonymisiert exportieren
            </label>
            <p className="text-xs text-muted-foreground">
              Zum Beispiel, um die Erkennung neuer Mail-Formate zu verbessern. Namen, Adressen, Telefonnummern, E-Mail-Adressen und
              Buchungsnummern werden nach bestem Bemühen ersetzt, Anhänge entfernt. Jeder Export wird protokolliert.
            </p>
            {settings.lastExport && (
              <p className="text-muted-foreground">
                Zuletzt exportiert am {dateTime.format(new Date(settings.lastExport.at))} · {settings.lastExport.mailCount}{' '}
                {settings.lastExport.mailCount === 1 ? 'Mail' : 'Mails'} · von {settings.lastExport.adminName}
              </p>
            )}
          </div>
        )}

        {mailbox && (
          <div className="space-y-2 border-t pt-4 text-sm">
            <ConfirmButton
              question="Postfach entfernen? Es wird nicht mehr abgerufen, Freigaben enden. Seine Mails bleiben in deinem Posteingang."
              disabled={remove.isPending}
              onConfirm={() => remove.mutate()}
            >
              Postfach entfernen
            </ConfirmButton>
          </div>
        )}
      </DialogContent>
    </Dialog>
  )
}
