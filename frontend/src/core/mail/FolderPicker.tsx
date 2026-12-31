import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { FormError } from '@/components/FormError'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import type { MailFolder } from './api'

interface Props {
  /** Null for a mailbox that is not saved yet. */
  mailboxId: number | null
  /** Connection data as entered in the form; the server fills in the stored password if it is empty. */
  connection: { host: string; port: number; username: string; password: string; useTls: boolean }
  chosen: string[]
  onChange: (chosen: string[]) => void
}

/** The folders Logis fetches, each with its own checkbox; „Ordner laden“ shows all folders of the account. */
export function FolderPicker({ mailboxId, connection, chosen, onChange }: Props) {
  // Folders offered so far: they stay in the list when unticked, so a click can be undone.
  const [offered, setOffered] = useState(chosen)
  const load = useMutation({
    mutationFn: () => api<MailFolder[]>(mailboxId == null ? '/api/mail/mailbox-folders' : `/api/mail/mailboxes/${mailboxId}/folders`, { method: 'POST', json: connection }),
  })
  const loaded = load.data
  const own = [...new Set([...offered, ...chosen])].filter((name) => !loaded?.some((f) => f.name === name))
  const rows = [
    ...(loaded ?? []).map((folder) => ({ ...folder, gone: false })),
    ...own.map((name) => ({ name, label: name, depth: 0, selectable: true, gone: loaded != null })),
  ]

  function toggle(name: string, on: boolean) {
    setOffered((names) => [...new Set([...names, ...chosen])])
    onChange(on ? [...chosen, name] : chosen.filter((n) => n !== name))
  }

  return (
    <div className="space-y-2" role="group" aria-labelledby="mb-folders">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span id="mb-folders" className="text-sm font-medium">
          Ordner
        </span>
        <Button type="button" variant="outline" size="sm" disabled={load.isPending} onClick={() => load.mutate()}>
          {load.isPending ? 'Ordner werden geladen …' : 'Ordner laden'}
        </Button>
      </div>
      <ul className="max-h-64 space-y-2 overflow-y-auto rounded-md border p-3 text-sm">
        {rows.map((row) => (
          <li key={row.name} style={{ paddingLeft: `${row.depth * 1.25}rem` }}>
            {row.selectable ? (
              <label className="flex items-center gap-2">
                <Checkbox
                  checked={chosen.includes(row.name)}
                  onCheckedChange={(v) => toggle(row.name, v === true)}
                  aria-label={row.name}
                />
                <span className="min-w-0 break-words">{row.label}</span>
                {row.gone && <span className="shrink-0 text-destructive">nicht mehr vorhanden</span>}
              </label>
            ) : (
              <span className="break-words text-muted-foreground">{row.label}</span>
            )}
          </li>
        ))}
      </ul>
      <p className="text-xs text-muted-foreground">
        Logis ruft nur die Ordner mit Haken ab. Unterordner brauchen einen eigenen Haken, neue Ordner werden ab dem Stichtag abgerufen.
      </p>
      <FormError message={load.error ? errorMessage(load.error) : null} />
    </div>
  )
}
