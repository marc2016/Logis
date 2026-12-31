<p align="center">
  <img src="website/assets/logo.svg" width="96" height="96" alt="Logis logo">
</p>

<h1 align="center">Logis</h1>

<p align="center">
  Self-hosted platform for finances, real estate, vacation rental and long-term rental.<br>
  <a href="https://marc2016.github.io/Logis/">Product website (German)</a> · <a href="#setup">Setup</a> · <a href="#development">Development</a>
</p>

![Occupancy calendar of a holiday home, with invented data](website/assets/kalender.webp)

Logis brings bookings, statements, rents, costs and accounts together and shows what each property earns and costs. It is meant for overview and taxes and does not replace double-entry bookkeeping. The interface is German.

- **Vacation rental:** bookings read from the mails of the agencies, occupancy calendar, owner use, statements, service invoices, evaluation, calendar subscriptions
- **Long-term rental:** tenancies, rent payments and arrears, utility statements with a PDF per tenant
- **Real estate and finances:** properties and units, costs with receipts, meters, accounts and transactions, several owners
- **Sharing:** every account, property and unit is visible only to the people it is shared with
- **Sign-in:** mandatory two-factor authentication, passkeys, warnings about new sign-ins

## Contents

- [Architecture](#architecture)
- [Prerequisites](#prerequisites), [Setup](#setup), [Connecting the reverse proxy](#connecting-the-reverse-proxy)
- Using Logis: [Users](#users), [Notifications](#notifications), [Start page](#start-page), [Finances and sharing](#finances-and-sharing), [Real estate](#real-estate), [Vacation rental](#vacation-rental), [Long-term rental](#long-term-rental)
- Operations: [Backup and restore](#backup-and-restore), [Emergency: admin locked out](#emergency-admin-locked-out), [Security at a glance](#security-at-a-glance)
- [Development](#development), [Product website](#product-website)

## Architecture

Logis is a **modular monolith**. A core with sign-in, users and a module registry hosts domain modules that can be switched on and off via configuration. Planning lives under [`openspec/`](openspec/).

```
Internet --TLS--> Reverse proxy (existing)
                       |
          LOGIS_BIND:LOGIS_PORT
                       |
              frontend (nginx)      React app, security headers, rate limit
                       | /api/
              backend (Spring Boot) internal only
                       |
              db (Postgres 17)      internal only  <--  backup (daily pg_dump -> ./backups)
```

| Area | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.2, Spring Modulith, Spring Security, JPA, Flyway |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS 4, shadcn/ui, TanStack Query, React Router |
| Database | PostgreSQL 17, one schema per module (`core`, `vacationrental`, `longtermrental`, …) |
| Operations | Docker Compose: `frontend`, `backend`, `db`, `backup` |

## Prerequisites

- Docker with Docker Compose v2. The images exist for **amd64** (mini PC) and **arm64** (Mac).
- An existing reverse proxy with TLS, if Logis should be reachable from the internet.
- For development: JDK 21 or newer and Node.js 22 or newer.

## Setup

```sh
git clone https://github.com/marc2016/Logis.git logis && cd logis
cp .env.example .env
openssl rand -base64 32          # put the result into .env as LOGIS_ENCRYPTION_KEY
$EDITOR .env                     # LOGIS_VERSION=edge, passwords, admin, port, trusted proxies
./start.sh prod                  # checks .env, pulls the images and starts the stack
docker compose ps                # all services "healthy"
```

There is no version tag yet, so `LOGIS_VERSION` must be `edge` until the first release (see Images and versions).

Then set up an HTTPS route to `LOGIS_BIND:LOGIS_PORT` in the reverse proxy (see below). Open the domain and sign in with `LOGIS_ADMIN_USERNAME` and `LOGIS_ADMIN_PASSWORD`. At the first sign-in you set up two-factor authentication, e.g. with Aegis, 2FAS or Google Authenticator, and store the 10 recovery codes safely. The initial admin is only created as long as no user exists.

**Update:** `docker compose pull && docker compose up -d` (or `./start.sh prod`). The data stays in the volume `pgdata`. Make a backup before (see Backup and restore): an update can change the database, and an older version then no longer starts on it.

### Images and versions

GitHub Actions runs all tests on every push and publishes the images `ghcr.io/marc2016/logis-backend` and `ghcr.io/marc2016/logis-frontend` for amd64 and arm64 only if they pass:

| Trigger | Tags |
|---|---|
| Push to `main` | `edge`, `sha-<commit>` |
| Tag `v1.2.0` | `1.2.0`, `1.2`, `latest` |

`LOGIS_VERSION` in `.env` chooses the tag: `latest` (default, newest version), a fixed version such as `1.2.0` (also to roll back), or `edge`. Releasing a version: `git tag v1.2.0 && git push origin v1.2.0`.

`latest` only exists after the first version tag; until then set `LOGIS_VERSION=edge`. Both packages are public, so pulling needs no sign-in. Building on the server instead of pulling: `docker compose up -d --build`.

### Important settings (`.env`)

| Variable | Meaning |
|---|---|
| `LOGIS_BIND`, `LOGIS_PORT` | Address and port of the only published port. Default `127.0.0.1:8080`, i.e. reachable only for a proxy on the same host. |
| `LOGIS_TRUSTED_PROXIES` | Addresses or networks whose `X-Forwarded-For` counts as the real client IP, comma-separated |
| `LOGIS_PUBLIC_URL` | Address users open Logis under, e.g. `https://logis.example.org`. Enables passkeys, which are bound to this domain (see Users), and is used for links in mails and notifications. Empty: no passkeys, no links in notifications, and no invitations or password links by mail. |
| `LOGIS_ENCRYPTION_KEY` | Key for the stored secrets (TOTP, passwords of mailboxes and the mail server), 32 bytes in Base64. **Back it up separately from the backups!** |
| `LOGIS_ADMIN_USERNAME`, `LOGIS_ADMIN_PASSWORD` | Initial admin, used only at the very first start. At least 12 characters. |
| `LOGIS_MODULES_<MODULE>_ENABLED` | Switch a module on or off: `LOGIS_MODULES_VACATIONRENTAL_ENABLED` (vacation rental) and `LOGIS_MODULES_LONGTERMRENTAL_ENABLED` (long-term rental), both on by default. A module that is off keeps its data. |
| `LOGIS_AI_ENABLED`, `LOGIS_ANTHROPIC_API_KEY`, `LOGIS_AI_MODEL` | Optional AI fallback of the mail import (see Vacation rental > Mail import). Off by default; model default `claude-opus-5-5`. |
| `LOGIS_GEOIP_ENABLED` | Locations of sign-ins from a local database (see Security at a glance). On by default. |
| `LOGIS_SESSION_COOKIE_SECURE` | On by default: the session cookie is only sent over HTTPS. Set it to `false` only for a test stack opened over plain http. |
| `BACKUP_TIME`, `BACKUP_RETENTION_DAYS` | Time of the daily backup and retention in days |

> **Key lost?** Without `LOGIS_ENCRYPTION_KEY` the stored TOTP secrets can no longer be decrypted. All users then have to set up 2FA again (see Emergency), and the passwords of mailboxes and the mail server have to be entered again.

## Connecting the reverse proxy

The proxy terminates TLS and forwards **everything** under the domain to Logis. It must set `X-Forwarded-For` and `X-Forwarded-Proto`. Only then does the session cookie get the `Secure` attribute, and only then do the rate limit and the log see the real client IP. Common proxies do this by default.

`LOGIS_TRUSTED_PROXIES` must contain the address with which the proxy arrives at the container:

- **Proxy directly on the host** (Caddy or nginx as a service) with `LOGIS_BIND=127.0.0.1`: Docker forwards the connection through the bridge gateway. The default `172.16.0.0/12,127.0.0.1` covers this.
- **Proxy on another machine:** set `LOGIS_BIND` to the mini PC's LAN address and `LOGIS_TRUSTED_PROXIES` to the proxy's IP.

Examples:

```caddyfile
# Caddy (on the mini PC)
logis.example.com {
    reverse_proxy 127.0.0.1:8080
}
```

```yaml
# Traefik (file provider, Traefik runs on the host or in the host network)
http:
  routers:
    logis:
      rule: Host(`logis.example.com`)
      entryPoints: [websecure]
      tls: { certResolver: letsencrypt }
      service: logis
  services:
    logis:
      loadBalancer:
        servers:
          - url: http://127.0.0.1:8080
```

**Nginx Proxy Manager:** Create a proxy host for the domain, target `http`, `<IP of the mini PC>`, port `LOGIS_PORT`. Force SSL via Let's Encrypt. Set `LOGIS_BIND` and `LOGIS_TRUSTED_PROXIES` accordingly.

**Uploads:** Documents and receipts may be up to 10 MB, so the proxy must accept request bodies of at least 11 MB. Caddy and Traefik have no limit by default. nginx and Nginx Proxy Manager allow only 1 MB by default: add `client_max_body_size 11m;` (in Nginx Proxy Manager under *Advanced > Custom Nginx Configuration*).

**Check:** After signing in through the domain, the cookie `LOGIS_SESSION` must carry the attributes `Secure; HttpOnly; SameSite=Lax` in the browser DevTools. After a deliberately wrong password, `docker compose logs backend | grep auth.failed` must show your real IP and not the proxy's.

## Users

- Only admins invite users, under *Einstellungen > Benutzer*. There is no self-registration. Logis mails the new user a link, valid for 7 days, to choose their password; they set up 2FA at their first sign-in. Admins never set or see a password. Inviting needs an outgoing mail server and `LOGIS_PUBLIC_URL`.
- **Forgotten password:** „Passwort vergessen?“ on the sign-in page mails a link to choose a new one, valid for 1 hour. 2FA stays as it is.
- Admins can disable users and reset their password (by a mailed link, valid for 24 hours) or 2FA. The affected person's sessions and remembered devices end immediately.
- Under *Mein Konto* everyone changes their password and generates new recovery codes.
- **Passkeys** (when `LOGIS_PUBLIC_URL` is set): under *Mein Konto* everyone can add passkeys after confirming their password. „Mit Passkey anmelden“ then signs in with Face ID, Touch ID or the device PIN, without password or code. 2FA stays mandatory as the way back. Resetting a user's 2FA also deletes their passkeys.
  - Passkeys are bound to the domain in `LOGIS_PUBLIC_URL`. **Changing the domain later makes all existing passkeys unusable**; users then sign in with password and code and add new ones.
- **E-mail addresses:** every new user needs an e-mail address, entered by the admin. Users without one, such as the initial admin, see a notice until they have one. Under *Mein Konto* users change their address themselves: Logis sends a 6-digit code to the new address (valid 30 minutes, 5 attempts), and the old address is told about the change. This needs an outgoing mail server.
- **Warnings about new sign-ins:** after a complete sign-in from a new device (a browser that never signed in to this account) or from a country the user has not signed in from in the last 180 days, Logis sends „Neue Anmeldung bei Logis“ to the user's address, naming time, browser and system, and location. The very first sign-in sends nothing. The mail cannot be switched off; the warning can additionally go through Pushover (see Notifications). A remembered device („Angemeldet bleiben“) that shows up in another country is signed out. Logis keeps a history of sign-ins for 180 days, without IP addresses. This needs an outgoing mail server and the user's e-mail address.
- **Outgoing mail server:** under *Einstellungen > E-Mail-Versand* an admin enters SMTP server, port, encryption (none, STARTTLS, SSL/TLS), username, password and sender. Saving tests the connection; „Testmail senden“ checks delivery. The password is stored encrypted and never shown. Without this configuration Logis sends no mail.
- **Mail-Export for admins:** under *Einstellungen > Mail-Export* an admin downloads a ZIP of stored mails (one `.eml` per mail plus `index.csv`), filtered by mailbox, period, result and agency, for example to improve the recognition of new agency formats. Only mailboxes whose owners switched on „Admins dürfen meine Mails pseudonymisiert exportieren“ in the settings of that mailbox are offered.
  - The mails are pseudonymized **on a best-effort basis**: guest names, addresses, phone numbers, e-mail addresses and booking numbers that Logis knows or recognises are replaced, as are addresses, phone numbers and IBANs found by pattern. Names and addresses Logis does not know can remain. Dates and amounts stay. Attachments are removed. Deleted mails are never exported.
  - Every export is logged per mailbox; the owner sees the last export in the settings of the mailbox. This is the only way an admin gets content from other users' mailboxes.
- **Angemeldet bleiben:** with this box checked at sign-in, the device stays signed in without password or code: for 30 days after its last use and for 90 days after the sign-in at most. It also survives backend restarts. *Mein Konto > Angemeldete Geräte* lists these devices and signs them out, one at a time or all others at once. On such a device, the admin area asks for a fresh sign-in.

## Notifications

Logis can tell users about events without them opening the app: a booking or a change from a mail that waits for review, arrivals and departures of the next day (one digest daily at 18:00), a mailbox that stopped fetching, mails that need attention, and sign-ins from a new device or country.

Every user chooses under **Mein Konto → Benachrichtigungen** what they are told through which channel. Everything is off until switched on; only the sign-in warning by e-mail is always sent. Notifications about bookings go to users with a role on the unit, never to an admin without one.

| Channel | Set-up | What is sent |
|---|---|---|
| E-Mail | Admin: **Einstellungen → E-Mail-Versand**. User: an e-mail address under *Mein Konto*. | The long form with details such as guest, number of guests and expected rent, to the user's own address. |
| Pushover | Admin: **Einstellungen → Pushover**. User: their own key under *Mein Konto*. | The short form only: title, a short text (property, period, agency; browser and place of a sign-in) and a link. No guest names, contact data, amounts or booking numbers. |

To set up Pushover:

1. Create an application on [pushover.net](https://pushover.net/apps/build) and copy its API token. Upload [`icon-pushover-72.png`](frontend/public/icon-pushover-72.png) as its icon, so that notifications carry the Logis icon.
2. As admin, open **Einstellungen → Pushover**, enter the token and save. Logis checks it with Pushover and stores it encrypted.
3. Every user enters their Pushover user key under **Mein Konto → Pushover**, sends themselves „Testnachricht senden“ and switches on the notifications they want.

Pushover is a service outside Logis. The backend connects to `api.pushover.net` on port 443; allow this if outbound traffic is restricted. Links in notifications use `LOGIS_PUBLIC_URL`; without it notifications carry no link. A notification that cannot be delivered is logged and not sent again.

## Start page

*Übersicht* shows tiles each user arranges for themselves: „Anpassen“ adds, moves, configures and removes tiles, and „Standard wiederherstellen“ goes back to the default. The arrangement is stored per user and is the same on every device.

- **Zu erledigen:** inbox mails waiting for a unit, with a proposed change or not recognised, and bookings awaiting review; each count links to its list.
- **Nächste An- und Abreisen** (7, 14 or 30 days), **Belegung** (current year, optionally with the previous year) and **Einnahmen** (settled net up to today against the previous year), each for one unit or all; only while *Ferienvermietung* is active.
- **Mietrückstände:** tenancies with an overdue month, largest arrears first; only while *Dauervermietung* is active.
- **Kontostände** (all or selected accounts) and **Letzte Transaktionen** (5 or 10, one account or all).

Tiles show only what the user may see. A tile set to a unit or account the user no longer sees says „Nicht mehr verfügbar“.

## Finances and sharing

- **Owners (legal entities)** separate accounts for tax purposes, e.g. „Anna privat“ and „GbR Ostsee“. Every user automatically has their private owner. Further ones are created under *Finanzen > Eigentümer*. Only whoever created an owner manages it and creates accounts in it.
- **Accounts** belong to exactly one owner. Whoever creates an account is its **owner** in terms of sharing.
- **Shares** apply per account. The owner invites existing users via *Freigeben*:

  | Role | May |
  |---|---|
  | Lesen (`VIEWER`) | view the account and its transactions |
  | Bearbeiten (`EDITOR`) | additionally enter, change and delete transactions and transfers |
  | Owner (`OWNER`) | additionally edit and archive the account and manage shares |

  Without a share an account is invisible, even to admins. There is always at least one owner.
- **Categories** are one shared tree for all users and are maintained by admins under *Einstellungen > Kategorien*. Categories in use can only be archived.
- **Transfers** between own accounts change the balances but do not count as income or expense.

## Real estate

- **Properties** (*Immobilien > Objekte*) belong to exactly one owner (legal entity), like accounts. Whoever creates a property is its **owner**.
- **Units:** Every property has at least one unit. A holiday home is created as a property with one unit; Logis creates that unit automatically and does not show a separate unit level. A house with several apartments gets one unit per apartment.
- **Shares** work on two levels:

  | Shared | Roles | Who manages it |
  |---|---|---|
  | Property | Lesen, Bearbeiten, Owner | owners of the property |
  | Single unit (only for properties with several units) | Lesen, Bearbeiten | owners of the property |

  The effective role on a unit is the higher of the property role and the unit role. Whoever only has a share on a unit sees the property's name and address and that unit, but no other units and nothing attributed to the property as a whole.
- **Attributed transactions:** A transaction can be attributed to a property or a unit (field *Objekt* in the transaction dialog). This needs *Bearbeiten* on the account and on the property or unit. People who see the property or unit but not the account can read these transactions without account name, balance or note; changing them still requires rights on the account. Transfers cannot be attributed.
- **Finances on the property:** The property page shows *Finanzen*: income, expenses and result per month and year, and every item of the year. *+ Kosten* records a cost (e.g. a repair) directly on the property or one of its units, with category, recipient, note and receipts (PDF or image, at most 10 MB each). No account is needed. Settled vacation rental statements appear automatically: the gross amount as income, commission and cleaning as expenses, all on the statement date. Rent payments of the long-term rental appear as income on the payment date. Transactions attributed to the property are listed separately and do not count in the result; *Als Kosten übernehmen* turns an expense among them into a cost. Recording costs needs *Bearbeiten* on the property or unit. Costs on the property as a whole are visible only to people with a role on the property.
- **Allocation of costs** (*Umlage*): each cost says whether and how it is passed on to the tenants: by living area, by persons, equally per unit or by consumption. A cost on a single unit is passed on in full or not at all. This is the basis of the utility statements.
- **Meters** (*Zähler*) for heating, hot water, cold water and electricity belong to a unit or the whole property and take dated readings, optionally with a photo.
- **Documents** of a unit, such as condition photos, readings or floor plans, are kept on the property page (PDF or image, at most 10 MB each).
- **Deleting** a property is only possible while no transactions, costs, bookings or tenancies refer to it; otherwise archive it.

## Vacation rental

The module *Ferienvermietung* records stays in units with the usage *Ferienvermietung*. Rights come from the unit: *Lesen* on the property or unit shows bookings and statements, *Bearbeiten* records and changes them.

- **Bookings** (*Buchungen*, *Kalender*): arrival, departure, booking number, agency, guests, pets, expected rent, the guest and a note. *+ Buchung* at the top right opens the same dialog in the grid and the calendar. Stays of a unit must not overlap; arrival on another stay's departure day is fine. A cancelled booking keeps its data and frees the calendar.
- **Owner use** (*Eigenbelegung*): tap the first and the last day in the calendar. Labels name who stayed and are managed under *Labels*. Logis prepares the mail that asks the managing agency to block the period, to copy or to open in the mail program.
- **Calendar subscription** (*Abonnieren* in the calendar): a secret, revocable link for Google, Apple or Outlook calendar, e.g. for the cleaning service. Guest names are only included if chosen.
- **Agencies** (*Vermittler*): one list shared by all users, with contact address and the names used in mails. An agency that others use too can only be changed or merged by an admin.
- **Documents** such as the provider's booking confirmation can be attached to a booking (PDF or image, at most 10 MB each).
- **Statements** (*Abrechnungen*): one per unit and statement of the service provider. Assign the bookings with gross, commission and cleaning; net and payout are computed. A booking on a statement counts as settled; a cancelled booking can carry a cancellation payout. A statement is *zu prüfen* while it has rows without a booking or its payout differs from the one the agency states.
- **Service invoices** (*Rechnungen*): invoices of caretakers and cleaning services arrive as PDF by mail. Logis matches their stays with the bookings and suggests categories for the other positions, from earlier invoices of the provider or from keywords; *Bestätigen* turns the invoice into costs of the unit.
- **Auswertung:** booked nights and occupancy per month (stays across a month boundary are split by night), settled net income on the statement date and planned rent in the month of arrival. Charts above the table show occupancy (with owner use) and income per month; „Vorjahr einblenden“ adds the previous year as a dashed line and as table columns. „Alle Einheiten“ compares every unit you can see across properties, with a total row.
- **Guest data:** Name, address, phone and email are stored. Only people with *Bearbeiten* see the contact data and the documents; *Lesen* shows the guest name only. Guest data is never deleted automatically: *Gastdaten löschen* in the booking removes name and contact data for good and keeps the booking and its amounts. Documents stay and have to be deleted one by one, because they usually contain guest data too.

### Mail import

Logis can read the booking mails of the rental agencies (confirmations, short-notice notices, changes, cancellations, statements) from IMAP mailboxes and prepare bookings and statements for you to check.

- **Set up** under *Posteingang* (group *Allgemein*); the inbox is part of the core, vacation rental handles the booking mails in it. *Postfach hinzufügen* asks for a name, IMAP server, port, user, password and a cut-off date; every user can add several mailboxes. *Ordner laden* shows the folders of the account; tick those Logis reads. Subfolders are ticked on their own, and a newly ticked folder is read from the cut-off date on. Best use separate folders or an address that only receive the agency mails (a filter rule or forwarding in your mail account). Mails you forward yourself work too, inline ("WG:", "Fwd:") or as an attachment. The password is stored encrypted with `LOGIS_ENCRYPTION_KEY`. Logis polls every 5 minutes, only mails from the cut-off date on, and never changes or deletes anything in the mailbox. Older mails can be fetched once from a chosen date.
- **Recognised by rules:** Fewo & Meer (confirmation, Last-Minute, extension, cancellation, owner block, statement with PDF), Holidu/DS Destination Solutions (confirmation, statement notice) and service invoices with a PDF. Statements and service invoices are never sent to the AI. For the first mail of a property, assign its unit once; Logis remembers it per agency.
- **Result:** A new booking number becomes a booking marked *zu prüfen* (it already blocks the calendar); a change or cancellation is proposed on the existing booking. Confirm, apply or discard it on the booking page, which shows the mail next to the data and marks where each value was found; *Prüfen* in the list goes through all of them in turn. The original mail is attached to the booking as `.eml`.
- **AI fallback (optional):** With `LOGIS_AI_ENABLED=true` and `LOGIS_ANTHROPIC_API_KEY`, mails no rule recognises are read by Claude (`LOGIS_AI_MODEL`). **The mail text, including guest data, is then sent to Anthropic.** Without AI, such mails stay in the inbox as *Nicht erkannt*.
- **Sharing:** under *Freigaben* whoever set up a mailbox shares it with other users. *Lesen* shows all its mails, **including guest data and attachments**; *Bearbeiten* also allows processing, ignoring, deleting and fetching. Settings and password stay with the person who set it up. A shared mailbox gives no access to units or bookings: assigning a mail to a unit needs *Bearbeiten* on that unit for both. *Postfach entfernen* ends the shares and keeps the mails in the inbox of the person who set it up.
- **Privacy:** Mails are visible only to the person who set up the mailbox and those it is shared with. Deleting a mail removes its content and guest data for all of them; the copy attached to a booking stays until you delete that document.
- **Network:** The backend reaches the IMAP server (and the Claude API) through the compose network `egress`, which only allows outbound connections; database and backup have no access to the outside.

## Long-term rental

The module *Dauervermietung* records tenancies of units with the usage *Dauermiete*. Rights come from the unit: *Lesen* on the property or unit shows the tenancies, *Bearbeiten* records and changes them. Switch the module off with `LOGIS_MODULES_LONGTERMRENTAL_ENABLED=false`; its data stays.

- **Tenancies** (*Mietverhältnisse*): unit, start, an optional end (the last day), one or more tenants, the number of occupants and the rent. A unit has one tenancy at a time; the next one can start the day after the previous one ended. The list shows running and future tenancies and can be filtered by property, unit and state (*laufend*, *künftig*, *beendet*). *Beenden* enters the end date.
- **Rent history** (*Mietverlauf*): the rent consists of cold rent, the advance payment for utilities and further items such as a parking space. *Miete ändern* adds a rent valid from a later date and keeps the earlier ones; the tenancy shows the rent valid today. Rent adjustments are entered by hand.
- **Rent payments** (*Mietkonto*): a payment creates a transaction in the chosen account and settles the oldest open month first. The rent account shows what is due, paid and open per month; a month is overdue after its third working day.
- **Utility statements** (*Nebenkostenabrechnungen*): a statement shares the allocable costs of a property in a period among its tenancies, by default for the previous year, and sets them against the advance payments. *Abrechnen* freezes it, creates a PDF per tenancy and books the result in the rent account; *An Mieter senden* mails the PDF. *Stornieren* makes it a draft again. Vacancy is the owner's share.
- **Deposit** (*Kaution*): the agreed amount and the day it was received; without that day it shows as *offen*.
- **Documents** such as the rental contract can be attached to a tenancy (PDF or image, at most 10 MB each).
- **Units** (*Einheiten*): every unit in long-term rental with its tenant and rent, or *Leerstand* with the day since when it has been vacant.
- **Tenant data:** Name, address, phone and email are stored. Only people with *Bearbeiten* see the contact data and the documents; *Lesen* shows the tenant names, the rent and the deposit. Tenant data is never deleted automatically: after a tenancy has ended, *Mieterdaten löschen* removes names and contact data for good and keeps the period and the rent. Documents stay and have to be deleted one by one.

## Backup and restore

The `backup` service writes a backup to `./backups/logis_<YYYYMMDD_HHMMSS>.dump` every day at `BACKUP_TIME` and deletes backups older than `BACKUP_RETENTION_DAYS`.

```sh
docker compose exec backup backup.sh --now      # back up now
ls -l backups/
```

> The backups live on the same machine as the database. Also copy `./backups` regularly to another machine, a NAS or cloud storage, and back up `.env` with the key separately from that.

**Restore** into an empty database:

```sh
docker compose down -v                           # CAUTION: deletes the current database
docker compose up -d --wait db
docker compose exec -T db sh -c 'pg_restore --clean --if-exists --no-owner -U "$POSTGRES_USER" -d "$POSTGRES_DB"' \
  < backups/logis_YYYYMMDD_HHMMSS.dump
docker compose up -d
```

The `.env` must contain the same `LOGIS_ENCRYPTION_KEY` as when the backup was created.

## Emergency: admin locked out

Run the following commands on the server in the Logis directory. Afterwards every session of the user ends.

**2FA lost** (phone gone and no recovery codes left): 2FA is reset and set up again at the next sign-in.

```sh
docker compose exec db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "
  DELETE FROM core.recovery_codes WHERE user_id = (SELECT id FROM core.users WHERE username = '"'"'admin'"'"');
  UPDATE core.users SET totp_secret_enc = NULL, totp_last_step = NULL, failed_attempts = 0,
         locked_until = NULL, session_version = session_version + 1 WHERE username = '"'"'admin'"'"';"'
```

**Password forgotten:** Generate a bcrypt hash, set it as the initial password and thereby force a password change at the next sign-in.

```sh
HASH=$(docker run --rm httpd:2.4-alpine htpasswd -nbBC 10 "" 'new-initial-password' | cut -d: -f2)
docker compose exec db psql -U logis -d logis -c \
  "UPDATE core.users SET password_hash = '{bcrypt}$HASH', password_change_required = true,
          failed_attempts = 0, locked_until = NULL, session_version = session_version + 1
   WHERE username = 'admin';"
```

Replace `admin` with the username. If `POSTGRES_USER` or `POSTGRES_DB` differ in `.env`, also replace `logis` in the second command.

**Only owner disabled:** If the only owner of accounts has been disabled, nobody can manage those accounts anymore. The simplest fix is to re-enable the user. If another user should take over instead, the following command gives them the owner role wherever the old user was owner. Replace `old` and `new` with the usernames.

```sh
docker compose exec -T db psql -U logis -d logis -v old=carla -v new=admin <<'SQL'
INSERT INTO core.object_shares (object_type, object_id, user_id, role)
SELECT s.object_type, s.object_id, (SELECT id FROM core.users WHERE username = :'new'), 'OWNER'
FROM core.object_shares s
WHERE s.user_id = (SELECT id FROM core.users WHERE username = :'old') AND s.role = 'OWNER'
ON CONFLICT (object_type, object_id, user_id) DO UPDATE SET role = 'OWNER';
SQL
```

The old user's owners (legal entities) stay with them. The accounts in them can be managed through the new owner role afterwards, though.

## Development

Quickest with the start script:

```sh
./start.sh          # Postgres + backend (dev profile) + frontend; Ctrl+C stops backend and frontend
./start.sh stop     # stop the development database
./start.sh reset    # delete the development database and start with fresh test data
./start.sh prod     # production stack (checks .env for placeholders, pulls the images, docker compose up -d)
```

An empty development database is filled with test accounts and data on the first start. The accounts, the shared password and the TOTP secret are listed in [dev/README.md](dev/README.md).

Or individually:

```sh
docker compose -f compose.dev.yml up -d                                # Postgres only, on localhost:5432
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev    # http://localhost:8080
cd frontend && npm install && npm run dev                              # http://localhost:5173
```

The `dev` profile has the admin `admin` with the password `admin-dev-password` and a fixed development key. Vite forwards `/api` to the backend.

**Tests:**

```sh
cd backend && ./mvnw verify        # unit, integration (Testcontainers) and module boundary tests
cd frontend && npm test            # Vitest + Testing Library
cd frontend && npm run build       # type check + production build
```

Testcontainers needs a reachable Docker daemon. With **Colima** two variables are required:

```sh
export DOCKER_HOST=unix://$HOME/.colima/default/docker.sock
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

### App icon

`frontend/public/favicon.svg` is the only source of the icon; the sign-in page and the sidebar show that file too. The first `<rect>` must be the tile with a hex color, and the motif must stay within the middle 80 % because Android crops the icon. After changing it, run `cd frontend && npm run icons` and commit the generated files.

### End-to-end tests

Playwright tests in `e2e/` check the main flows (sign-in with two-factor setup, booking to calendar and statement, mail import, calendar subscription) in a real browser, each on a desktop and a phone screen. They run in the GitHub workflow against the images of the commit; images are only published when they pass.

Locally against the production stack with a test mail server and a stand-in for the Pushover API (test settings from `e2e/e2e.env`):

```sh
docker compose --env-file e2e/e2e.env -f compose.yml -f e2e/compose.e2e.yml up -d --build --wait
cd e2e && npm ci && npx playwright install chromium
npx playwright test                 # npx playwright test --project=phone for one screen
```

`LOGIS_E2E_URL` points to another stack (default `http://localhost:8080`); `LOGIS_E2E_ADMIN_PASSWORD`, `LOGIS_E2E_IMAP_HOST` and `LOGIS_E2E_SMTP_HOST` match its admin and mail server, `LOGIS_E2E_PUSHOVER_URL` the stand-in for Pushover (`e2e/support/pushover-stub.mjs`, default `http://127.0.0.1:3080`). The suite keeps the admin's TOTP secret in `e2e/.auth/`; delete that folder together with the database.

### Creating a new module

1. Backend: Create the package `app.logis.modules.<id>` with a `package-info.java` (`@ApplicationModule(id = "<id>")`). Every component gets `@ConditionalOnLogisModule("<id>")`. The module provides a `ModuleDescriptor` bean, its migrations live under `db/migration/<id>`, and the schema and the migration location are added to `spring.flyway` in `application.yml` (the location also in `application-test.yml`). To make the on/off setting reach the container, pass `LOGIS_MODULES_<ID>_ENABLED` through in `compose.yml`.
2. Frontend: `src/modules/<id>/index.ts` exports a `LogisModule` and is registered in `src/app/registry.ts`.
3. `ModularityTest` ensures that the module only uses the public API of the core.

## Security at a glance

- Sign-in with password and mandatory TOTP, plus 10 single-use recovery codes. The TOTP secrets are encrypted with AES-256-GCM.
- After 5 failed attempts the user is locked; the lockout grows up to 15 minutes. In addition, a per-IP rate limit applies to the sign-in steps.
- Sessions end after 30 minutes of inactivity and after 12 hours at the latest. The cookie is `HttpOnly`, `SameSite=Lax` and `Secure` behind HTTPS. There is CSRF protection.
- The role `ADMIN` gives no access to domain data, with one exception: the pseudonymized mail export from mailboxes whose owners consented, which is logged.
- Locations of sign-ins come from a local copy of the free **DB-IP Lite** database (city level), which the backend downloads from `download.db-ip.com` at the first start and then monthly into the volume `geoip` (about 130 MB). Addresses are never sent to a third party. A failed download only means locations are „unbekannt“. `LOGIS_GEOIP_ENABLED=false` switches download and lookups off. IP Geolocation by DB-IP (https://db-ip.com), licensed under CC BY 4.0.
- „Angemeldet bleiben“ sets a second cookie `LOGIS_REMEMBER` (same attributes, path `/api`). The database stores only a hash of it. Its token changes on every new session; a replayed old token or a different browser or operating system ends the device. The durations are set by `logis.auth.remember-me.sliding` (default `30d`) and `logis.auth.remember-me.absolute` (default `90d`). Password changes, admin resets and disabling a user end all remembered devices.
- Responses carry the headers HSTS, CSP, `X-Frame-Options`, `nosniff` and `Referrer-Policy`. Error responses contain no internal details.
- Backend and database are reachable only in the internal Docker network. `/actuator` is not reachable from outside.

## Product website

`website/` holds the German product website, plain HTML and CSS without a build step. The workflow `pages.yml` publishes it to <https://marc2016.github.io/Logis/> on every push to `main` that changes it. This needs *Settings > Pages > Source: GitHub Actions* in the repository.

Preview it with `python3 -m http.server -d website 8000`. Screenshots come from the development stack with its invented data (user `anna`); never use screenshots of a real installation. `website/assets/logo.svg` is a copy of `frontend/public/favicon.svg`.
