import { api } from '@/lib/api'

export interface DocumentInfo {
  id: number
  fileName: string
  contentType: string
  sizeBytes: number
  createdAt: string
  /** Category key for owner types with categories, else null. */
  category: string | null
}

/** A category of an owner type: stable key and German label, in display order; the last one is the default. */
export interface DocumentCategory {
  key: string
  label: string
}

/** Images the browser can show as a preview (no HEIC). */
export function isPreviewable(contentType: string) {
  return contentType === 'image/jpeg' || contentType === 'image/png' || contentType === 'image/webp'
}

export const isPdf = (contentType: string) => contentType === 'application/pdf'

/** Stored mails (.eml): uploaded ones and those the booking import keeps. */
export const isMail = (contentType: string) => contentType === 'message/rfc822'

/** Inline address: PDFs open in the browser, images show as preview. */
export const inlineUrl = (id: number) => `/api/documents/${id}?inline=true`

export const DOCUMENT_ACCEPT = 'application/pdf,image/jpeg,image/png,image/webp,image/heic,message/rfc822,.heic,.pdf,.eml'
export const MAX_BYTES = 10 * 1024 * 1024
export const DOCUMENT_RULE = 'Nur PDF-, Bild- oder E-Mail-Dateien bis 10 MB'

export const documentKeys = {
  list: (ownerType: string, ownerId: number) => ['documents', ownerType, ownerId] as const,
}

export function formatSize(bytes: number) {
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`
  return `${(bytes / 1024 / 1024).toFixed(1).replace('.', ',')} MB`
}

/** Uploads one file to an owner; used directly and after creating a new owner. */
export function uploadDocument(ownerType: string, ownerId: number, file: File, category?: string) {
  const body = new FormData()
  body.set('ownerType', ownerType)
  body.set('ownerId', String(ownerId))
  body.set('file', file)
  if (category) body.set('category', category)
  return api<DocumentInfo>('/api/documents', { method: 'POST', body })
}
