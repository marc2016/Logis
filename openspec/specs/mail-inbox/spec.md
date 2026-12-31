# mail-inbox Specification

## Purpose

The mail inbox fetches mails from a user's IMAP mailbox and hands them to the parts of Logis that understand them, such as vacation rental for booking mails. It stores each mail once, shows what happened to it, and lets the user act on it.

## Requirements

### Requirement: Configure a mailbox
A user SHALL be able to configure IMAP mailboxes, each with a name, host, port, username, password, one or more folders, a cut-off date and an on/off switch. The password MUST be stored encrypted and MUST never be returned by the system. When saving without a password, the stored password MUST only be used if host, username, port and encryption are unchanged; otherwise the system MUST ask with „Bitte das Passwort angeben.“ Hosts of the Logis installation itself (`db`, `backend`, `frontend`, `backup`) and link-local addresses MUST be rejected. Saving MUST test the connection and reject unreachable or wrongly authenticated mailboxes with „Das Postfach ist nicht erreichbar oder die Anmeldung ist fehlgeschlagen“.

#### Scenario: Set up the mailbox
- **WHEN** Anna enters the IMAP data, ticks the folder "Buchungen" and enters the cut-off date 2026-11-01
- **THEN** the settings are saved, and the password field shows only that a password is set

#### Scenario: Wrong password
- **WHEN** Anna saves the mailbox with a wrong password
- **THEN** the system rejects this with the message „Das Postfach ist nicht erreichbar oder die Anmeldung ist fehlgeschlagen“

#### Scenario: Encryption switched off
- **WHEN** Anna switches off encryption without entering the password again
- **THEN** the system rejects this with „Bitte das Passwort angeben.“, and the stored password is not sent anywhere

#### Scenario: Internal host
- **WHEN** Anna enters `db` as the IMAP host
- **THEN** the system rejects this with „Das Postfach ist nicht erreichbar oder die Anmeldung ist fehlgeschlagen“ without connecting

### Requirement: Poll from the cut-off date
For an enabled mailbox, the system SHALL fetch new mails from all chosen folders regularly, at least every 10 minutes, without user action. It MUST only consider mails received on or after the cut-off date, MUST process each mail once (by its Message-ID), and MUST NOT change, move or delete mails in the mailbox. The user SHALL be able to fetch older mails of the chosen folders from a chosen date once. Only one fetch SHALL run per mailbox at a time: a manual fetch started while another fetch of the same mailbox runs MUST be rejected with „Es läuft bereits ein Abruf.“, and the regular poll MUST skip a mailbox that is being fetched. Fetched mails SHALL be processed one by one while the fetch runs, so they appear in the inbox before the fetch ends.

#### Scenario: Old mails are left out
- **WHEN** a chosen folder contains a cancellation from 2024 and the cut-off date is 2026-11-01
- **THEN** the cancellation is not fetched

#### Scenario: Fetch older mails
- **WHEN** Anna fetches older mails from 2025-01-01
- **THEN** the mails from 2025 on are processed once, and later polls do not process them again

#### Scenario: Fetch the same period twice
- **WHEN** Anna fetches older mails from 2025-01-01 and later again from 2024-01-01
- **THEN** the second fetch only adds mails from 2024, and no mail appears twice in the inbox

#### Scenario: Second fetch while one runs
- **WHEN** a fetch of older mails is running and Anna chooses „Jetzt abrufen“
- **THEN** the system rejects this with „Es läuft bereits ein Abruf.“ and the running fetch continues

### Requirement: Mail handlers
Parts of Logis SHALL be able to register as handlers for fetched mails. Each mail MUST be offered to the handlers in a fixed order until one takes it. A mail no handler takes MUST be listed as „nicht erkannt“ and MAY be processed again later. Handlers of a disabled module MUST NOT be asked, and fetching MUST continue while a module is disabled.

#### Scenario: Module disabled
- **WHEN** vacation rental is disabled and a booking confirmation arrives
- **THEN** the mail is fetched and listed as „nicht erkannt“, and after enabling the module and retrying it creates the booking

### Requirement: Inbox
A user SHALL see the mails of all their own mailboxes and of the mailboxes shared with them in one list, with mailbox, date, sender, subject, and what the handling part reported (kind, result, linked record). On phones the list MAY leave the mailbox out; the filter and the opened mail still name it. They SHALL be able to open the mail text and, in their own mailboxes and those shared with „Bearbeiten“, retry processing, ignore a mail and delete it; handling parts MAY offer further actions, such as assigning a unit. Deleting MUST remove the stored content including guest data and MUST keep the mail from being fetched again; it applies to everyone the mailbox is shared with, and the confirmation MUST say so. Users without a share on a mailbox MUST NOT see its mails. The only exception is the pseudonymized export by an admin, which needs the owner's consent (see `mail-export`).

#### Scenario: Retry after assigning a unit
- **WHEN** Anna assigns a unit to a mail „Einheit zuordnen“
- **THEN** the mail is processed again and shows „Buchung angelegt“

#### Scenario: Delete a mail
- **WHEN** Anna deletes a mail in the inbox
- **THEN** it disappears from the list together with its content, and the next poll does not fetch it again

#### Scenario: Another user's inbox
- **WHEN** an admin without Anna's consent looks for Anna's mails
- **THEN** they find neither the inbox nor an export of it

### Requirement: Open the linked record
If a handling part reports a linked record for a mail, the inbox SHALL offer to open that record directly on its own page.

#### Scenario: Open the created booking
- **WHEN** Anna opens a mail „Buchung angelegt“ in the inbox and chooses „Zur Buchung“
- **THEN** the page of the created booking opens

### Requirement: Bulk actions in the inbox
The inbox SHALL offer, for selected mails, „Erneut verarbeiten“, „Ignorieren“ and „Löschen“. A handling part MAY add bulk actions. The booking part SHALL add „Einheit zuordnen“ for mails waiting for a unit, which assigns the chosen unit to each mail's agency and property name and processes the waiting mails again. Mails a bulk action does not apply to MUST fail with a message instead of being changed.

#### Scenario: Assign a unit to several mails
- **WHEN** Anna selects three mails of Fewo & Meer for „Haus Waldeck - Talstadt“ that wait for a unit and assigns „Haus Waldeck“
- **THEN** all three are processed again and show „Buchung angelegt“ or „angehängt“

#### Scenario: Delete old mails
- **WHEN** Anna selects 20 ignored mails and confirms „Löschen“
- **THEN** they disappear with their content and are not fetched again

### Requirement: Choose the date for older mails
For every mailbox the user may fetch, the inbox page SHALL offer the quick ranges „1 Jahr“, „2 Jahre“ and „5 Jahre“, counted back from today, and a date field for any other start date. The date field SHALL accept a typed date in the form `TT.MM.JJJJ` and SHALL offer a calendar in which month and year can be chosen directly. „Ältere Mails abrufen“ MUST be enabled as soon as a valid date is chosen. A date that is incomplete or invalid MUST show „Bitte ein gültiges Datum eingeben.“, and a date in the future MUST show „Das Datum darf nicht in der Zukunft liegen.“. The page MUST state that already fetched mails are skipped.

#### Scenario: Jump back several years
- **WHEN** Anna chooses „5 Jahre“ on 2026-11-18
- **THEN** the start date 18.11.2021 is set and „Ältere Mails abrufen“ is enabled

#### Scenario: Type a date
- **WHEN** Anna types 01.03.2023 into the date field
- **THEN** „Ältere Mails abrufen“ is enabled and fetches mails from 2023-03-01

#### Scenario: Incomplete date
- **WHEN** Anna types 01.03.20 and leaves the field
- **THEN** the field shows „Bitte ein gültiges Datum eingeben.“ and the button stays disabled

#### Scenario: Pick a year in the calendar
- **WHEN** Anna opens the calendar and selects the year 2022 and the month January
- **THEN** the calendar shows January 2022 without paging through the months in between

### Requirement: Fetch progress
While a fetch of a mailbox runs, whether started by „Jetzt abrufen“, by „Ältere Mails abrufen“ or by the regular poll, the inbox page SHALL show at that mailbox, to everyone who can see it, that it runs, from which date it fetches, how many of the found mails have been checked and how many of them were new, and a progress bar. The fetch buttons of that mailbox MUST be disabled while it runs. When the fetch ends, the page SHALL show at that mailbox its result („Abruf abgeschlossen: 12 neue Mails“ or the error) and the inbox SHALL show the new mails without a manual reload.

#### Scenario: Progress of a long fetch
- **WHEN** Anna fetches older mails from 2023-01-01 and the folder holds 400 mails since then
- **THEN** the mailbox shows the progress, for example „Mails ab 01.01.2023: 120 von 400 geprüft, 35 neu“, and the buttons are disabled

#### Scenario: Fetch ends
- **WHEN** the fetch has checked all 400 mails and 90 of them were new
- **THEN** the mailbox shows „Abruf abgeschlossen: 90 neue Mails“ and the inbox lists them

#### Scenario: Fetch fails
- **WHEN** the mailbox becomes unreachable during a fetch
- **THEN** the mailbox shows the error, the mails processed so far stay in the inbox, and the buttons are enabled again

### Requirement: Sort and filter the inbox
The inbox SHALL be sortable by each of its columns (Postfach, Eingang, Absender, Betreff, Art, Ergebnis) in both directions, newest mails first by default. It SHALL offer filters for the mailbox, the result, the kind, the sender, the received period (from, to) and a text search in the subject, which combine with each other. A quick filter „Offen“ SHALL show only mails that need attention (such as „Nicht erkannt“, „Fehler“ or mails waiting for a unit). The active filters and sorting SHALL be kept in the page address, so they survive a reload, and SHALL be clearable at once. Bulk actions MUST apply only to selected mails that are visible.

#### Scenario: Show open mails
- **WHEN** Anna chooses the quick filter „Offen“
- **THEN** only mails that need attention are listed, and handled or ignored mails are hidden

#### Scenario: Combine filters
- **WHEN** Anna filters by the sender „Fewo & Meer“ and the period 01.01.2025 to 31.12.2025
- **THEN** only mails of that sender received in 2025 are listed

#### Scenario: Sort by subject
- **WHEN** Anna clicks the column header „Betreff“
- **THEN** the mails are sorted by subject in ascending order, and a second click sorts them in descending order

#### Scenario: Filters survive a reload
- **WHEN** Anna has chosen „Offen“, sorted by „Absender“ and reloads the page
- **THEN** the same filter and sorting are active

#### Scenario: Filter by mailbox
- **WHEN** Anna filters by the mailbox „Rechnungen“
- **THEN** only mails of that mailbox are listed

### Requirement: Notify about a failing fetch
When the regular poll of a mailbox fails after the previous poll succeeded, the system SHALL raise the notification „Postfach-Abruf fehlgeschlagen“ for the user who set up the mailbox, naming the mailbox, as an event type of the group „Posteingang“, with a link to the inbox. Further failed polls MUST NOT raise it again until a poll succeeded. Fetches the user starts MUST NOT raise it. The notification MUST NOT contain the mailbox password or the server's error text.

#### Scenario: Server becomes unreachable
- **WHEN** the IMAP server of Anna's mailbox stops answering and Anna switched on Pushover for „Postfach-Abruf fehlgeschlagen“
- **THEN** Anna gets one notification after the first failed poll and none after the following failed polls

#### Scenario: Fails again later
- **WHEN** the poll succeeds again and fails once more the next day
- **THEN** Anna gets a second notification

#### Scenario: Manual fetch
- **WHEN** Anna chooses „Jetzt abrufen“ and the fetch fails
- **THEN** the page shows the error and no notification is sent

### Requirement: Notify about mails that need attention
When a regular poll stores mails that need attention (the mails the quick filter „Offen“ shows), the system SHALL raise one notification „E-Mails brauchen Aufmerksamkeit“ per poll of a mailbox for the user who set it up and all users with „Bearbeiten“ on it, naming the mailbox and their number, with a link to the inbox filtered by „Offen“. Older mails the user fetches, mails processed again, mails received more than two days before and mails Logis sent itself MUST NOT count. The short text MUST NOT contain senders or subjects.

#### Scenario: Unassigned unit
- **WHEN** a poll stores a confirmation whose unit is not assigned and Anna switched on Pushover for „E-Mails brauchen Aufmerksamkeit“
- **THEN** Anna gets „1 E-Mail braucht Aufmerksamkeit“ with a link to the inbox

#### Scenario: Several mails in one poll
- **WHEN** one poll stores three mails that are „Nicht erkannt“
- **THEN** Anna gets one notification naming three mails

#### Scenario: Handled mails
- **WHEN** a poll stores only mails that created bookings
- **THEN** this notification is not sent

#### Scenario: Subjects only by mail
- **WHEN** Anna switched on both channels and a poll stores two mails that are „Nicht erkannt“
- **THEN** the mail lists sender and subject of both, and the Pushover notification only their number

#### Scenario: Own notification mails
- **WHEN** Anna's mailbox is the one her notifications are sent to, and a poll stores a notification mail from Logis
- **THEN** that mail raises no notification

#### Scenario: Shared mailbox
- **WHEN** „Vermittler“ is shared with Bert as „Bearbeiten“ and with Carla as „Lesen“, all switched the notification on, and a poll stores a mail that is „Nicht erkannt“
- **THEN** Anna and Bert are notified, and Carla is not

### Requirement: Open the original mail
Besides the mail text, a user SHALL be able to open a mail they can see in their inbox with „Original öffnen“ in the mail view (see `file-viewing`), with its formatted body and its attachments, and to download it as `.eml`. Asking for the original of a deleted mail or of a mail in a mailbox not shared with them MUST answer „Mail nicht gefunden“.

#### Scenario: Look at the original
- **WHEN** Anna taps „Original öffnen“ on a mail in her inbox
- **THEN** the mail view shows the mail with its attachments

#### Scenario: Deleted mail
- **WHEN** Anna opens the address of the original of a mail she deleted
- **THEN** the system answers „Mail nicht gefunden“

#### Scenario: Another user's mail
- **WHEN** Bert opens the address of the original of one of Anna's mails
- **THEN** the system answers „Mail nicht gefunden“

### Requirement: Choose folders from the server's list
The mailbox settings SHALL load the folders of the IMAP account with „Ordner laden“ and show them as a tree with a checkbox each. The entered connection data SHALL be used, under the same password and host rules as saving. Folders that cannot hold mails MUST be shown without a checkbox. Ticking a folder MUST NOT include its subfolders. Chosen folders SHALL be shown before the list is loaded, and a new mailbox SHALL start with the inbox chosen.

#### Scenario: Tick several folders
- **WHEN** Anna chooses „Ordner laden“, ticks "INBOX" and the subfolder "Buchungen/Holidu" and saves
- **THEN** both folders are saved and shown as chosen when she opens the settings again

#### Scenario: Subfolders are chosen on their own
- **WHEN** Anna ticks "Buchungen" but not its subfolder "Buchungen/Holidu"
- **THEN** mails in "Buchungen/Holidu" are not fetched

#### Scenario: No folder chosen
- **WHEN** Anna unticks every folder and saves
- **THEN** the system rejects this with „Bitte mindestens einen Ordner auswählen.“

#### Scenario: Folder cannot be opened
- **WHEN** Anna saves with a newly ticked folder that no longer exists on the server
- **THEN** the system rejects this with „Der Ordner „Buchungen“ kann nicht geöffnet werden.“

#### Scenario: List cannot be loaded
- **WHEN** Anna chooses „Ordner laden“ with a wrong password
- **THEN** the settings show „Das Postfach ist nicht erreichbar oder die Anmeldung ist fehlgeschlagen“ and keep the chosen folders

#### Scenario: Changed server without password
- **WHEN** Anna changes the host and chooses „Ordner laden“ without entering the password again
- **THEN** the system rejects this with „Bitte das Passwort angeben.“, and the stored password is not sent anywhere

#### Scenario: Chosen folder is gone
- **WHEN** a chosen folder no longer exists on the server and Anna loads the list
- **THEN** the folder is still listed as chosen, marked „nicht mehr vorhanden“, and can be unticked

### Requirement: Fetch newly chosen folders from the cut-off date
The first fetch of a newly chosen folder SHALL consider its mails from the cut-off date on, even if other folders of the mailbox were fetched before. Folders chosen before SHALL continue from their last successful fetch. An existing mailbox MUST keep its folder and continue without fetching mails again.

#### Scenario: Add a folder later
- **WHEN** the mailbox has been fetched for weeks and Anna additionally ticks "Rechnungen", which holds mails received since the cut-off date
- **THEN** the next poll fetches these mails

#### Scenario: Existing mailbox after the update
- **WHEN** Anna's mailbox was set up with the folder "Buchungen" before this change
- **THEN** "Buchungen" is chosen after the update, and polling continues as before

#### Scenario: Same mail in two folders
- **WHEN** the same mail lies in two chosen folders
- **THEN** it appears once in the inbox

### Requirement: A failing folder does not stop the others
If a chosen folder cannot be opened or read, the system SHALL still fetch the other chosen folders and SHALL report the fetch as failed, naming the folder. The failed folder MUST be fetched from its last successful fetch once it works again.

#### Scenario: Renamed folder
- **WHEN** "Buchungen" was renamed on the server and "INBOX" is chosen as well
- **THEN** new mails from "INBOX" are fetched, and the settings show an error naming "Buchungen"

### Requirement: Several mailboxes
A user SHALL be able to set up several mailboxes, each with its own settings and a name of its own that is shown wherever Logis names the mailbox. Each mailbox MUST be fetched on its own: an error in one MUST NOT stop the others. A mail that arrives in several mailboxes of the same user MUST be stored and processed once. An existing mailbox MUST keep its settings, mails and fetch times when this is introduced, and SHALL be named after its user name on the mail server.

#### Scenario: Second mailbox
- **WHEN** Anna has the mailbox „Vermittler“ and sets up another one named „Rechnungen“
- **THEN** both are fetched, and the inbox shows the mails of both

#### Scenario: One mailbox fails
- **WHEN** the server of „Vermittler“ is unreachable
- **THEN** „Rechnungen“ is still fetched, and only „Vermittler“ shows an error

#### Scenario: Same mail in both mailboxes
- **WHEN** an agency sends the same confirmation to both addresses
- **THEN** it appears once in the inbox and creates one booking

#### Scenario: Existing mailbox after the update
- **WHEN** Anna set up a mailbox before this change
- **THEN** its mails are still in the inbox and polling continues without fetching mails again

### Requirement: Remove a mailbox
The user who set up a mailbox SHALL be able to remove it after confirming. Its shares MUST end, and its mails MUST stay in that user's inbox under „Entferntes Postfach“ until they delete them.

#### Scenario: Remove a shared mailbox
- **WHEN** Anna removes „Rechnungen“, which is shared with Bert
- **THEN** it is no longer fetched, Bert no longer sees its mails, and Anna still does

### Requirement: Share a mailbox
The user who set up a mailbox SHALL be able to share it with other users under the rules of `object-sharing`, with the roles „Lesen“ and „Bearbeiten“ only. „Lesen“ SHALL allow seeing its mails with text, original and attachments. „Bearbeiten“ SHALL additionally allow processing mails again, ignoring and deleting them, the actions of handling parts, and starting a fetch. Settings, folders, consent to the admin export, removal and shares MUST stay with the user who set it up; other users MUST NOT see the connection data. Mails MUST be processed with the rights of the user who set up the mailbox. A share on a mailbox MUST NOT grant rights on any other object, and a link to a record MUST only be offered to users who can open it. The share dialog MUST state that shared users see all mails of the mailbox including guest data.

#### Scenario: Share for reading
- **WHEN** Anna shares „Vermittler“ with Bert as „Lesen“
- **THEN** Bert sees its mails in their inbox and can open the originals, but has no buttons to change anything, and a request to delete a mail is answered with HTTP 403

#### Scenario: Share for editing
- **WHEN** Anna shares „Vermittler“ with Bert as „Bearbeiten“ and Bert ignores a mail
- **THEN** the mail shows „Ignoriert“ for Anna as well

#### Scenario: Settings stay private
- **WHEN** Bert, with „Bearbeiten“, requests the settings of „Vermittler“
- **THEN** they get its name and the state of the last fetch, but neither server nor user name, and changing the settings is answered with HTTP 403

#### Scenario: Only one mailbox is shared
- **WHEN** Anna has a second mailbox „Privat“ that is not shared
- **THEN** Bert sees none of its mails, and requests for them are answered with „Mail nicht gefunden“

#### Scenario: No full access for others
- **WHEN** Anna tries to share a mailbox with the role „Vollzugriff“
- **THEN** the system rejects this with „Für Postfächer gibt es nur die Rollen Lesen und Bearbeiten“

#### Scenario: Booking without rights on the unit
- **WHEN** a mail in „Vermittler“ created a booking on a unit that is not shared with Bert
- **THEN** Bert sees „Buchung angelegt“ without „Zur Buchung“, and the booking stays invisible to them

#### Scenario: Revoke
- **WHEN** Anna revokes Bert's share
- **THEN** the mailbox and its mails are gone from Bert's inbox on their next request
