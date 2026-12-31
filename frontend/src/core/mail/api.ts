import { useQuery, useQueryClient } from '@tanstack/react-query'
import type { ShareRole } from '@/core/ledger/api'
import { api } from '@/lib/api'

/** A mailbox of the user or one shared with them. */
export interface Mailbox {
  id: number
  name: string
  role: ShareRole
  /** Display name of the user who set the mailbox up. */
  ownerName: string | null
  /** Someone besides the owner sees the mailbox. */
  shared: boolean
  enabled: boolean
  lastPollAt: string | null
  lastError: string | null
  /** Only for the user who set the mailbox up. */
  settings: MailboxSettings | null
}

export interface MailboxSettings {
  host: string
  port: number
  username: string
  hasPassword: boolean
  folders: string[]
  useTls: boolean
  cutoffDate: string
  /** The owner allows admins to export pseudonymized copies of the mails. */
  adminExportAllowed: boolean
  lastExport: { at: string; mailCount: number; adminName: string } | null
}

export interface Mailboxes {
  aiEnabled: boolean
  mailboxes: Mailbox[]
}

/** A folder of the mail account; `depth` counts the listed folders above it. */
export interface MailFolder {
  name: string
  label: string
  depth: number
  selectable: boolean
}

/** Progress of the current or last fetch of the mailbox; `total` is null until the folders have been searched. */
export interface FetchStatus {
  mailboxId: number
  kind: 'POLL' | 'OLDER'
  from: string
  total: number | null
  checked: number
  created: number
  state: 'RUNNING' | 'DONE' | 'FAILED'
  error: string | null
  startedAt: string
  finishedAt: string | null
}

/** A fetched mail and what the handling part of Logis reported. */
export interface InboxItem {
  id: number
  /** Null once the mailbox was removed. */
  mailboxId: number | null
  mailboxName: string | null
  /** Whether the user may process, ignore and delete the mail. */
  canEdit: boolean
  receivedAt: string
  sender: string | null
  subject: string | null
  /** e.g. "vacationrental.booking"; null if no part of Logis took the mail. */
  handler: string | null
  kind: string | null
  source: string | null
  reference: string | null
  subjectName: string | null
  parsedBy: 'RULE' | 'AI' | null
  result: string
  resultDetail: string | null
  linkType: string | null
  linkId: number | null
  retryable: boolean
  /** The mail leaves something to do; the server decides, so the filter „Offen“ and notifications agree. */
  needsAttention: boolean
}

/** Name shown for mails whose mailbox was removed. */
export const REMOVED_MAILBOX = 'Entferntes Postfach'

/** Results the core itself reports; modules add their own labels. */
export const coreResultLabel: Record<string, string> = {
  NOT_RECOGNISED: 'Nicht erkannt',
  IGNORED: 'Ignoriert',
  FAILED: 'Fehler',
}

export const mailKeys = {
  all: ['mail'] as const,
  mailboxes: ['mail', 'mailboxes'] as const,
  inbox: ['mail', 'inbox'] as const,
  fetchStatus: ['mail', 'fetch-status'] as const,
  text: (id: number) => ['mail', 'inbox', id, 'text'] as const,
}

export function useMailboxes() {
  return useQuery({ queryKey: mailKeys.mailboxes, queryFn: () => api<Mailboxes>('/api/mail/mailboxes') })
}

/** Refreshed every few seconds while a fetch runs, so new mails appear during a long fetch. */
export function useInbox() {
  const { data: status } = useFetchStatus()
  return useQuery({
    queryKey: mailKeys.inbox,
    queryFn: () => api<InboxItem[]>('/api/mail/inbox'),
    refetchInterval: status?.some(isRunning) ? 4000 : false,
  })
}

export function isRunning(status: FetchStatus | undefined) {
  return status?.state === 'RUNNING'
}

/** The current or last fetch of each mailbox, polled closely while one runs; none for mailboxes not fetched yet. */
export function useFetchStatus() {
  return useQuery({
    queryKey: mailKeys.fetchStatus,
    queryFn: () => api<FetchStatus[]>('/api/mail/mailboxes/fetch-status'),
    // Slowly while idle, to notice the regular poll starting.
    refetchInterval: (query) => (query.state.data?.some(isRunning) ? 1500 : 15000),
  })
}

/** Mail actions can create or change records of modules (e.g. bookings): refresh everything. */
export function useInvalidateAfterMail() {
  const queryClient = useQueryClient()
  return () => queryClient.invalidateQueries()
}
