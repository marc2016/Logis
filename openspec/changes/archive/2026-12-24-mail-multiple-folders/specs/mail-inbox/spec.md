# Spec Delta

## MODIFIED Requirements

### Requirement: Configure a mailbox
A user SHALL be able to configure one IMAP mailbox with host, port, username, password, one or more folders, a cut-off date and an on/off switch. The password MUST be stored encrypted and MUST never be returned by the system. When saving without a password, the stored password MUST only be used if host, username, port and encryption are unchanged; otherwise the system MUST ask with „Bitte das Passwort angeben.“ Hosts of the Logis installation itself (`db`, `backend`, `frontend`, `backup`) and link-local addresses MUST be rejected. Saving MUST test the connection and reject unreachable or wrongly authenticated mailboxes with „Das Postfach ist nicht erreichbar oder die Anmeldung ist fehlgeschlagen“.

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

## ADDED Requirements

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
