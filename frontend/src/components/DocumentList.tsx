import { useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { DownloadIcon, FileIcon, PaperclipIcon, Trash2Icon, XIcon } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { api } from '@/lib/api'
import {
  DOCUMENT_ACCEPT,
  DOCUMENT_RULE,
  documentKeys,
  formatSize,
  inlineUrl,
  isMail,
  isPdf,
  isPreviewable,
  MAX_BYTES,
  uploadDocument,
  type DocumentCategory,
  type DocumentInfo,
} from './documents'
import { errorMessage } from '@/lib/errors'
import { MailViewDialog } from './mail/MailView'

function tooLarge(file: File) {
  return file.size > MAX_BYTES
}

interface ExistingProps {
  ownerType: string
  ownerId: number
  canEdit: boolean
  /** Categories of the owner type; the list is grouped by them (change tenancy-unit-documents). */
  categories?: DocumentCategory[]
  /** Makes ids unique when several lists are on one page. */
  idPrefix?: string
}

/** Documents of an existing owner: thumbnails for images, download, upload right away, category, delete. */
export function DocumentList({ ownerType, ownerId, canEdit, categories, idPrefix = 'doc' }: ExistingProps) {
  const queryClient = useQueryClient()
  const key = documentKeys.list(ownerType, ownerId)
  const { data: documents = [] } = useQuery({
    queryKey: key,
    queryFn: () => api<DocumentInfo[]>(`/api/documents?ownerType=${encodeURIComponent(ownerType)}&ownerId=${ownerId}`),
  })
  const [errors, setErrors] = useState<string[]>([])
  const [category, setCategory] = useState(categories?.[categories.length - 1]?.key ?? '')
  const [viewing, setViewing] = useState<DocumentInfo | null>(null)
  const [reading, setReading] = useState<DocumentInfo | null>(null)
  const refresh = () => queryClient.invalidateQueries({ queryKey: key })

  const upload = useMutation({
    mutationFn: async (files: File[]) => {
      const failed: string[] = []
      for (const file of files) {
        if (tooLarge(file)) {
          failed.push(`${file.name}: ${DOCUMENT_RULE}`)
          continue
        }
        try {
          await uploadDocument(ownerType, ownerId, file, categories ? category : undefined)
        } catch (err) {
          failed.push(`${file.name}: ${errorMessage(err)}`)
        }
      }
      return failed
    },
    onSuccess: async (failed) => {
      setErrors(failed)
      await refresh()
    },
  })
  const remove = useMutation({
    mutationFn: (id: number) => api(`/api/documents/${id}`, { method: 'DELETE' }),
    onSuccess: refresh,
    onError: (err) => setErrors([errorMessage(err)]),
  })
  const recategorize = useMutation({
    mutationFn: ({ id, category }: { id: number; category: string }) => api(`/api/documents/${id}`, { method: 'PATCH', json: { category } }),
    onSuccess: refresh,
    onError: (err) => setErrors([errorMessage(err)]),
  })

  const row = (d: DocumentInfo) => (
    <li key={d.id} className="flex flex-wrap items-center gap-2 px-3 py-2">
      {isPreviewable(d.contentType) ? (
        <button type="button" className="shrink-0 overflow-hidden rounded border" aria-label={`${d.fileName} ansehen`} onClick={() => setViewing(d)}>
          <img src={inlineUrl(d.id)} alt="" loading="lazy" className="size-12 object-cover" />
        </button>
      ) : (
        <FileIcon className="size-4 shrink-0 text-muted-foreground" />
      )}
      {isPdf(d.contentType) ? (
        <a href={inlineUrl(d.id)} target="_blank" rel="noopener" className="min-w-0 flex-1 truncate underline-offset-4 hover:underline" aria-label={`${d.fileName} öffnen`}>
          {d.fileName}
        </a>
      ) : isMail(d.contentType) ? (
        <button type="button" className="min-w-0 flex-1 truncate text-left underline-offset-4 hover:underline" aria-label={`${d.fileName} öffnen`} onClick={() => setReading(d)}>
          {d.fileName}
        </button>
      ) : (
        <span className="min-w-0 flex-1 truncate">{d.fileName}</span>
      )}
      <span className="text-xs text-muted-foreground">{formatSize(d.sizeBytes)}</span>
      {canEdit && categories && (
        <Select value={d.category ?? ''} onValueChange={(v) => recategorize.mutate({ id: d.id, category: v })}>
          <SelectTrigger size="sm" className="w-auto" aria-label={`Kategorie von ${d.fileName}`}>
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            {categories.map((c) => (
              <SelectItem key={c.key} value={c.key}>
                {c.label}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
      )}
      <Button variant="ghost" size="icon" asChild aria-label={`${d.fileName} herunterladen`}>
        <a href={`/api/documents/${d.id}`} download={d.fileName}>
          <DownloadIcon />
        </a>
      </Button>
      {canEdit && (
        <Button type="button" variant="ghost" size="icon" aria-label={`${d.fileName} löschen`} disabled={remove.isPending} onClick={() => remove.mutate(d.id)}>
          <Trash2Icon />
        </Button>
      )}
    </li>
  )

  const groups = categories
    ? categories.map((c) => ({ ...c, items: documents.filter((d) => (d.category ?? categories[categories.length - 1].key) === c.key) })).filter((g) => g.items.length > 0)
    : [{ key: '', label: '', items: documents }]

  return (
    <div className="space-y-3">
      {documents.length === 0 && categories && <p className="text-sm text-muted-foreground">Noch keine Dokumente.</p>}
      {groups.map(
        (g) =>
          g.items.length > 0 && (
            <section key={g.key} className="space-y-1" aria-label={g.label || undefined}>
              {g.label && <h3 className="text-sm font-medium">{g.label}</h3>}
              <ul className="divide-y rounded-md border text-sm">{g.items.map(row)}</ul>
            </section>
          ),
      )}
      {canEdit && (
        <div className="flex flex-wrap items-end gap-2">
          {categories && (
            <div className="space-y-1">
              <Label htmlFor={`${idPrefix}-category`} className="text-xs text-muted-foreground">
                Kategorie für neue Dokumente
              </Label>
              <Select value={category} onValueChange={setCategory}>
                <SelectTrigger id={`${idPrefix}-category`} size="sm" className="w-48">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {categories.map((c) => (
                    <SelectItem key={c.key} value={c.key}>
                      {c.label}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          )}
          <div className="space-y-1">
            <FilePicker disabled={upload.isPending} onPick={(files) => upload.mutate(files)} />
          </div>
        </div>
      )}
      <FileErrors errors={errors} />
      {reading && (
        <MailViewDialog
          url={`/api/documents/${reading.id}/mail`}
          attachmentsUrl={`/api/documents/${reading.id}/mail/attachments`}
          downloadUrl={`/api/documents/${reading.id}`}
          fallbackTitle={reading.fileName}
          onClose={() => setReading(null)}
        />
      )}
      {viewing && (
        <Dialog open onOpenChange={(o) => !o && setViewing(null)}>
          <DialogContent className="sm:max-w-3xl">
            <DialogHeader>
              <DialogTitle className="break-all">{viewing.fileName}</DialogTitle>
              <DialogDescription>{formatSize(viewing.sizeBytes)}</DialogDescription>
            </DialogHeader>
            <img src={inlineUrl(viewing.id)} alt={viewing.fileName} className="max-h-[70svh] w-full rounded object-contain" />
            <Button variant="outline" asChild>
              <a href={`/api/documents/${viewing.id}`} download={viewing.fileName}>
                <DownloadIcon />
                Herunterladen
              </a>
            </Button>
          </DialogContent>
        </Dialog>
      )}
    </div>
  )
}

interface PendingProps {
  files: File[]
  onChange: (files: File[]) => void
}

/** Files chosen for an owner that does not exist yet; uploaded after saving. */
export function PendingDocuments({ files, onChange }: PendingProps) {
  const invalid = files.filter(tooLarge)
  return (
    <div className="space-y-2">
      {files.length > 0 && (
        <ul className="divide-y rounded-md border text-sm">
          {files.map((f, i) => (
            <li key={`${f.name}-${i}`} className="flex items-center gap-2 px-3 py-2">
              <FileIcon className="size-4 shrink-0 text-muted-foreground" />
              <span className="min-w-0 flex-1 truncate">{f.name}</span>
              <span className="text-xs text-muted-foreground">{formatSize(f.size)}</span>
              <Button type="button" variant="ghost" size="icon" aria-label={`${f.name} entfernen`} onClick={() => onChange(files.filter((_, j) => j !== i))}>
                <XIcon />
              </Button>
            </li>
          ))}
        </ul>
      )}
      <FilePicker onPick={(picked) => onChange([...files, ...picked])} />
      <FileErrors errors={invalid.map((f) => `${f.name}: ${DOCUMENT_RULE}`)} />
    </div>
  )
}

function FilePicker({ onPick, disabled }: { onPick: (files: File[]) => void; disabled?: boolean }) {
  const input = useRef<HTMLInputElement>(null)
  return (
    <>
      <input
        ref={input}
        type="file"
        multiple
        accept={DOCUMENT_ACCEPT}
        className="hidden"
        aria-label="Dokument auswählen"
        onChange={(e) => {
          const files = Array.from(e.target.files ?? [])
          e.target.value = ''
          if (files.length) onPick(files)
        }}
      />
      <Button type="button" variant="outline" size="sm" disabled={disabled} onClick={() => input.current?.click()}>
        <PaperclipIcon />
        Dokument hinzufügen
      </Button>
      <p className="text-xs text-muted-foreground">{DOCUMENT_RULE}.</p>
    </>
  )
}

function FileErrors({ errors }: { errors: string[] }) {
  if (errors.length === 0) return null
  return (
    <ul className="text-sm text-destructive" role="alert">
      {errors.map((e) => (
        <li key={e}>{e}</li>
      ))}
    </ul>
  )
}
