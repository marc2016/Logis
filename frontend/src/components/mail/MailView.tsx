import { useQuery } from '@tanstack/react-query'
import { DownloadIcon, ExternalLinkIcon, PaperclipIcon } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { formatSize } from '@/components/documents'

/** A stored mail as the backend parses it (change open-files). */
export interface MailViewData {
  readable: boolean
  from: string | null
  to: string[]
  cc: string[]
  date: string | null
  subject: string | null
  /** Sanitized HTML body, null for plain text mails. */
  html: string | null
  text: string | null
  /** A mail forwarded as attachment. */
  forwarded: MailViewData | null
  attachments: MailAttachmentInfo[]
}

export interface MailAttachmentInfo {
  index: number
  fileName: string
  sizeBytes: number
  contentType: string
  /** PDF or image the browser shows itself. */
  inline: boolean
}

const dateTime = new Intl.DateTimeFormat('de-DE', { dateStyle: 'medium', timeStyle: 'short' })

/**
 * Wraps the body for the frame. The frame is sandboxed without scripts and same origin; as a srcdoc document it
 * also inherits the page's CSP, which blocks remote images in production.
 */
function frameDocument(html: string) {
  return `<!doctype html><html><head><meta charset="utf-8"><style>
body{margin:0;padding:12px;font:14px/1.5 system-ui,sans-serif;color:#111;background:#fff;overflow-wrap:anywhere}
img{max-width:100%;height:auto}table{max-width:100%}
</style></head><body>${html}</body></html>`
}

function Field({ label, value }: { label: string; value: string | null | undefined }) {
  if (!value) return null
  return (
    <div className="flex gap-2">
      <dt className="w-12 shrink-0 text-muted-foreground">{label}</dt>
      <dd className="min-w-0 break-words">{value}</dd>
    </div>
  )
}

function Body({ mail, title }: { mail: MailViewData; title: string }) {
  return mail.html ? (
    <iframe
      title={title}
      sandbox="allow-popups allow-popups-to-escape-sandbox"
      referrerPolicy="no-referrer"
      srcDoc={frameDocument(mail.html)}
      className="h-[55svh] w-full rounded-md border bg-white"
    />
  ) : (
    <pre className="max-h-[55svh] overflow-auto whitespace-pre-wrap break-words rounded-md bg-muted p-3 text-sm" aria-label={title}>
      {mail.text || '(kein Text)'}
    </pre>
  )
}

function Header({ mail }: { mail: MailViewData }) {
  return (
    <dl className="space-y-0.5 text-sm">
      <Field label="Von" value={mail.from} />
      <Field label="An" value={mail.to.join(', ')} />
      <Field label="Cc" value={mail.cc.join(', ')} />
      <Field label="Datum" value={mail.date ? dateTime.format(new Date(mail.date)) : null} />
    </dl>
  )
}

interface Props {
  /** Address of the mail view JSON. */
  url: string
  /** Address prefix of the attachments; the index follows. */
  attachmentsUrl: string
  /** Address of the raw mail for downloading. */
  downloadUrl: string
  /** Shown until the mail has loaded and as title for mails without subject. */
  fallbackTitle: string
  onClose: () => void
}

/** The mail view in a dialog: header fields, the body in a sandboxed frame, attachments and download. */
export function MailViewDialog({ url, attachmentsUrl, downloadUrl, fallbackTitle, onClose }: Props) {
  const { data: mail, error } = useQuery({ queryKey: ['mail-view', url], queryFn: () => api<MailViewData>(url) })
  const title = mail?.subject || fallbackTitle

  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[95svh] overflow-y-auto sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle className="break-words">{title}</DialogTitle>
          <DialogDescription>E-Mail</DialogDescription>
        </DialogHeader>
        {!mail && !error && <p className="text-sm text-muted-foreground">Wird geladen …</p>}
        {error && <p className="text-sm text-destructive">{errorMessage(error)}</p>}
        {mail && !mail.readable && <p className="text-sm">Die E-Mail konnte nicht gelesen werden.</p>}
        {mail?.readable && (
          <div className="min-w-0 space-y-3">
            <Header mail={mail} />
            <Body mail={mail} title="Mailinhalt" />
            {mail.forwarded && (
              <section aria-label="Weitergeleitete E-Mail" className="space-y-2 border-l-2 pl-3">
                <h3 className="text-sm font-medium">Weitergeleitete E-Mail: {mail.forwarded.subject || '(ohne Betreff)'}</h3>
                <Header mail={mail.forwarded} />
                <Body mail={mail.forwarded} title="Inhalt der weitergeleiteten E-Mail" />
              </section>
            )}
            {mail.attachments.length > 0 && (
              <section aria-label="Anhänge" className="space-y-1">
                <h3 className="text-sm font-medium">Anhänge</h3>
                <ul className="divide-y rounded-md border text-sm">
                  {mail.attachments.map((a) => (
                    <li key={a.index}>
                      <a
                        href={`${attachmentsUrl}/${a.index}${a.inline ? '?inline=true' : ''}`}
                        {...(a.inline ? { target: '_blank', rel: 'noopener' } : { download: a.fileName })}
                        className="flex items-center gap-2 px-3 py-2 hover:bg-muted"
                      >
                        <PaperclipIcon className="size-4 shrink-0 text-muted-foreground" />
                        <span className="min-w-0 flex-1 truncate">{a.fileName}</span>
                        <span className="text-xs text-muted-foreground">{formatSize(a.sizeBytes)}</span>
                        {a.inline ? <ExternalLinkIcon className="size-4 shrink-0" aria-hidden /> : <DownloadIcon className="size-4 shrink-0" aria-hidden />}
                      </a>
                    </li>
                  ))}
                </ul>
              </section>
            )}
          </div>
        )}
        <Button variant="outline" asChild>
          <a href={downloadUrl} download>
            <DownloadIcon />
            Als .eml herunterladen
          </a>
        </Button>
      </DialogContent>
    </Dialog>
  )
}
