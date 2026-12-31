import net from 'node:net'
import type { APIRequestContext } from '@playwright/test'
import { call } from './api'

/** SMTP of the test mail server: in CI published by compose.e2e.yml, locally a GreenMail on the same ports. */
const SMTP_HOST = process.env.LOGIS_E2E_SMTP_HOST ?? '127.0.0.1'
const SMTP_PORT = Number(process.env.LOGIS_E2E_SMTP_PORT ?? 3025)
/** How the backend reaches the IMAP side of the same server. */
export const IMAP_HOST = process.env.LOGIS_E2E_IMAP_HOST ?? 'greenmail'
export const IMAP_PORT = Number(process.env.LOGIS_E2E_IMAP_PORT ?? 3143)

/** Delivers a raw message (CRLF lines) to `to` with a minimal SMTP dialogue. */
export async function deliver(to: string, message: string) {
  const socket = net.createConnection({ host: SMTP_HOST, port: SMTP_PORT })
  socket.setEncoding('utf8')
  let buffer = ''
  const waitFor = (code: string) =>
    new Promise<void>((resolve, reject) => {
      const check = () => {
        const lines = buffer.split('\r\n').filter(Boolean)
        const last = lines.at(-1)
        if (last && /^\d{3} /.test(last)) {
          buffer = ''
          socket.off('data', onData)
          if (last.startsWith(code)) resolve()
          else reject(new Error(`SMTP: expected ${code}, got ${last}`))
        }
      }
      const onData = (chunk: string) => {
        buffer += chunk
        check()
      }
      socket.on('data', onData)
      check()
    })
  const send = (line: string) => socket.write(line + '\r\n')
  await waitFor('220')
  send('HELO e2e')
  await waitFor('250')
  send('MAIL FROM:<buchung@fewoundmeer.de>')
  await waitFor('250')
  send(`RCPT TO:<${to}>`)
  await waitFor('250')
  send('DATA')
  await waitFor('354')
  send(message.replace(/\r?\n/g, '\r\n').replace(/^\./gm, '..') + '\r\n.')
  await waitFor('250')
  send('QUIT')
  socket.end()
}

function germanDate(iso: string) {
  const [y, m, d] = iso.split('-')
  return `${d}.${m}.${y}`
}

/** A booking confirmation in the format of the agency „Fewo & Meer“, with an invented guest. */
/** `messageId` lets a later mail for the same booking (e.g. with another departure) count as a new mail. */
export function fewoConfirmation(opts: { to: string; object: string; ref: string; arrival: string; departure: string; guest: string; messageId?: string }) {
  const from = germanDate(opts.arrival)
  const until = germanDate(opts.departure)
  return `From: "Fewo & Meer" <buchung@fewoundmeer.de>
To: ${opts.to}
Subject: Neue Buchung für ${opts.object} - Talstadt
Date: ${new Date().toUTCString().replace('GMT', '+0000')}
Message-ID: <${opts.messageId ?? `fewo-${opts.ref}`}@fewoundmeer.de>
MIME-Version: 1.0
Content-Type: text/html; charset=UTF-8
Content-Transfer-Encoding: 8bit

<html><body>
<p>Sehr geehrte(r) Test GbR,</p>
<p>wir informieren Sie hiermit über den Eingang einer Buchung für Ihr Objekt ${opts.object} - Talstadt vom ${from} bis ${until}.</p>
<table>
<tr><td><b>Buchungsnummer</b></td><td>${opts.ref}</td></tr>
<tr><td><b>Anzahl Gäste</b></td><td>2 Erwachsene</td></tr>
<tr><td><b>Anreise</b></td><td>${from}</td></tr>
<tr><td><b>Abreise</b></td><td>${until}</td></tr>
<tr><td><b>Mietpreis</b></td><td>312,00 EUR</td></tr>
</table>
<p><b>Informationen zum Gast:</b></p>
<table>
<tr><td><b>Name</b></td><td>${opts.guest}</td></tr>
<tr><td><b>Email</b></td><td>gast@example.org</td></tr>
</table>
<p>Mit freundlichen Grüßen<br>Fewo &amp; Meer</p>
</body></html>
`
}

/** A cancellation („Stornierung“) of „Fewo & Meer“ for a booking it reported before. */
export function fewoCancellation(opts: { to: string; object: string; ref: string; arrival: string; departure: string }) {
  const from = germanDate(opts.arrival)
  const until = germanDate(opts.departure)
  return `From: "Fewo & Meer" <buchung@fewoundmeer.de>
To: ${opts.to}
Subject: Stornierung ${opts.ref}, ${opts.object} - Talstadt, vom ${from} bis zum ${until}
Date: ${new Date().toUTCString().replace('GMT', '+0000')}
Message-ID: <fewo-storno-${opts.ref}@fewoundmeer.de>
MIME-Version: 1.0
Content-Type: text/plain; charset=UTF-8
Content-Transfer-Encoding: 8bit

Sehr geehrter Gast,

hiermit teilen wir Ihnen mit, dass wir Ihre Buchung Nr. ${opts.ref}, ${opts.object} - Talstadt, vom ${from} bis ${until} storniert haben.

Mit freundlichen Grüßen

Fewo & Meer e.K.
`
}

/** An owner block notice („Eigentümerblockung“) of „Fewo & Meer“: the owner blocked the period for their own use. */
export function fewoOwnerBlock(opts: { to: string; object: string; ref: string; arrival: string; departure: string }) {
  const from = germanDate(opts.arrival)
  const until = germanDate(opts.departure)
  return `From: "Fewo & Meer" <buchung@fewoundmeer.de>
To: ${opts.to}
Subject: Eigentümerblockung ${opts.ref}, ${opts.object} - Talstadt, vom ${from} bis ${until}
Date: ${new Date().toUTCString().replace('GMT', '+0000')}
Message-ID: <fewo-owner-${opts.ref}@fewoundmeer.de>
MIME-Version: 1.0
Content-Type: text/plain; charset=UTF-8
Content-Transfer-Encoding: 8bit

Sehr geehrter Eigentümer,

wir haben Ihr Objekt ${opts.object} - Talstadt wunschgemäß vom ${from} bis ${until} für Sie geblockt.

Viele Grüße

Fewo & Meer e.K.
`
}

/**
 * A statement mail of „Fewo & Meer“ with a PDF attached; the PDF is a file in `e2e/fixtures`, built from invented
 * rows by the backend's test helper `StatementPdfs`.
 */
export function fewoStatement(opts: { to: string; month: string; object: string; pdf: Buffer; fileName: string }) {
  const boundary = `statement-${Date.now()}`
  const base64 = opts.pdf.toString('base64').replace(/.{76}/g, '$&\n')
  return `From: "FEWO & MEER e.K." <info@fewoscout.com>
To: ${opts.to}
Subject: =?UTF-8?B?${Buffer.from(`Ihre Abrechnung für ${opts.month} - ${opts.object}`).toString('base64')}?=
Date: ${new Date().toUTCString().replace('GMT', '+0000')}
Message-ID: <${boundary}@fewoscout.com>
MIME-Version: 1.0
Content-Type: multipart/mixed; boundary="${boundary}"

--${boundary}
Content-Type: text/html; charset=UTF-8
Content-Transfer-Encoding: 8bit

<html><body><p>Sehr geehrte(r) Test GbR,</p><p>anbei erhalten Sie die Abrechnung ${opts.month} für Ihr Objekt.</p></body></html>
--${boundary}
Content-Type: application/pdf
Content-Disposition: attachment; filename*=UTF-8''${encodeURIComponent(opts.fileName)}
Content-Transfer-Encoding: base64

${base64}
--${boundary}--
`
}

/** An invoice mail of an invented service provider with the invoice as PDF (change service-invoices). */
export function serviceInvoice(opts: { to: string; subject: string; pdf: Buffer; fileName: string }) {
  const boundary = `invoice-${Date.now()}`
  const base64 = opts.pdf.toString('base64').replace(/.{76}/g, '$&\n')
  return `From: "Hausservice Beispiel" <rechnung@hausservice.example>
To: ${opts.to}
Subject: ${opts.subject}
Date: ${new Date().toUTCString().replace('GMT', '+0000')}
Message-ID: <${boundary}@hausservice.example>
MIME-Version: 1.0
Content-Type: multipart/mixed; boundary="${boundary}"

--${boundary}
Content-Type: text/plain; charset=UTF-8
Content-Transfer-Encoding: 8bit

Guten Tag, anbei unsere Rechnung.
--${boundary}
Content-Type: application/pdf
Content-Disposition: attachment; filename="${opts.fileName}"
Content-Transfer-Encoding: base64

${base64}
--${boundary}--
`
}

/** Sets up the user's mailbox on the test mail server; `address` is the mailbox user, the cut-off date defaults to today. */
export async function connectMailbox(api: APIRequestContext, address: string, cutoffDate?: string, name = 'Vermittler') {
  const today = cutoffDate ?? new Date().toISOString().slice(0, 10)
  return call<{ id: number }>(api, 'POST', '/api/mail/mailboxes', {
    name,
    host: IMAP_HOST,
    port: IMAP_PORT,
    username: address,
    password: 'beliebig',
    folders: ['INBOX'],
    useTls: false,
    cutoffDate: today,
    enabled: true,
  })
}

export interface InboxMail {
  id: number
  subject: string | null
  result: string
  linkId: number | null
}

/** Fetches all mailboxes the user may fetch and waits until `count` mails matching `subject` are processed. */
export async function fetchMails(api: APIRequestContext, subject: RegExp, count: number) {
  const { mailboxes } = await call<{ mailboxes: { id: number; role: string }[] }>(api, 'GET', '/api/mail/mailboxes')
  for (const { id } of mailboxes.filter((m) => m.role !== 'VIEWER')) {
    // Only one fetch runs per mailbox: wait if the regular poll is running.
    for (let i = 0; ; i++) {
      try {
        await call(api, 'POST', `/api/mail/mailboxes/${id}/poll`)
        break
      } catch (e) {
        if (i >= 20 || !String(e).includes(': 409 ')) throw e
        await new Promise((r) => setTimeout(r, 500))
      }
    }
  }
  for (let i = 0; i < 60; i++) {
    const inbox = await call<InboxMail[]>(api, 'GET', '/api/mail/inbox')
    const found = inbox.filter((m) => subject.test(m.subject ?? ''))
    if (found.length >= count) return found
    await new Promise((r) => setTimeout(r, 500))
  }
  throw new Error(`Mails ${subject} not fetched`)
}

/** IMAP of the test mail server as published for the tests (not as the backend sees it). */
const READ_HOST = process.env.LOGIS_E2E_IMAP_READ_HOST ?? SMTP_HOST
const READ_PORT = Number(process.env.LOGIS_E2E_IMAP_READ_PORT ?? 3143)

/**
 * Runs `use` signed in to the mailbox of `address` on the test mail server. A minimal IMAP dialogue: GreenMail accepts
 * any login (authentication disabled) and creates the mailbox on first delivery.
 */
async function withImap<T>(address: string, use: (command: (line: string) => Promise<string>) => Promise<T>): Promise<T> {
  const socket = net.createConnection({ host: READ_HOST, port: READ_PORT })
  socket.setEncoding('binary')
  let buffer = ''
  socket.on('data', (chunk: string) => {
    buffer += chunk
  })
  let tag = 0
  const until = (done: () => boolean) =>
    new Promise<void>((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error(`IMAP timeout: ${buffer.slice(-200)}`)), 10_000)
      const check = () => {
        if (done()) {
          clearTimeout(timer)
          socket.off('data', check)
          resolve()
        }
      }
      socket.on('data', check)
      check()
    })
  const command = async (line: string) => {
    const t = `a${++tag}`
    buffer = ''
    socket.write(`${t} ${line}\r\n`)
    await until(() => new RegExp(`(^|\r\n)${t} (OK|NO|BAD)`).test(buffer))
    if (!new RegExp(`(^|\r\n)${t} OK`).test(buffer)) throw new Error(`IMAP ${line.split(' ')[0]}: ${buffer.slice(-200)}`)
    return buffer
  }
  try {
    await until(() => buffer.includes('* OK'))
    await command(`LOGIN "${address}" "beliebig"`)
    const result = await use(command)
    await command('LOGOUT').catch(() => undefined)
    return result
  } finally {
    socket.end()
  }
}

/** The raw messages in the INBOX of `address` on the test mail server, oldest first. */
export async function readMails(address: string): Promise<string[]> {
  return withImap(address, async (command) => {
    const select = await command('SELECT INBOX')
    const count = Number(/\* (\d+) EXISTS/.exec(select)?.[1] ?? 0)
    const mails: string[] = []
    for (let i = 1; i <= count; i++) {
      const fetched = await command(`FETCH ${i} BODY.PEEK[]`)
      const literal = /\{(\d+)\}\r\n/.exec(fetched)
      if (!literal) continue
      const start = literal.index + literal[0].length
      mails.push(Buffer.from(fetched.slice(start, start + Number(literal[1])), 'binary').toString('utf8'))
    }
    return mails
  })
}

/** Creates `folder` (levels separated by dots) in the mailbox of `address` and moves all mails of the INBOX there. */
export async function moveMailsTo(address: string, folder: string) {
  await withImap(address, async (command) => {
    await command(`CREATE "${folder}"`)
    await command('SELECT INBOX')
    await command(`COPY 1:* "${folder}"`)
    await command('STORE 1:* +FLAGS (\\Deleted)')
    await command('EXPUNGE')
  })
}

/** Mail bodies and subjects as the tests need them: quoted-printable and encoded words decoded. */
export function decodeMail(raw: string) {
  const bytes = (s: string) =>
    Buffer.from(s.replace(/=\r?\n/g, '').replace(/=([0-9A-F]{2})/g, (_, h) => String.fromCharCode(parseInt(h, 16))), 'binary').toString('utf8')
  return bytes(raw).replace(/=\?UTF-8\?Q\?([^?]*)\?=/gi, (_, q: string) => bytes(q.replace(/_/g, ' ')))
}

/** Waits until `address` has at least `count` mails; returns them decoded, oldest first. */
export async function waitForMails(address: string, count: number, timeout = 20_000) {
  const until = Date.now() + timeout
  for (;;) {
    const mails = (await readMails(address)).map(decodeMail)
    if (mails.length >= count) return mails
    if (Date.now() > until) throw new Error(`Expected ${count} mails for ${address}, got ${mails.length}`)
    await new Promise((r) => setTimeout(r, 300))
  }
}

/** The token of the password link in the newest of at least `count` mails to `address` (change user-invitations). */
export async function passwordToken(address: string, count = 1) {
  const mails = await waitForMails(address, count)
  const match = /\/passwort\/([A-Za-z0-9_-]+)/.exec(mails[mails.length - 1])
  if (!match) throw new Error(`No password link in the mail to ${address}`)
  return match[1]
}
