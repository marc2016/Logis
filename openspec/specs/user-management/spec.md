# user-management Specification

## Purpose

Logis is used by several people. Only an admin decides who gets access. This capability covers roles as well as creating, disabling and resetting users.

## Requirements

### Requirement: Roles
Every user MUST have exactly one of the roles `ADMIN` or `USER`. Only users with the role `ADMIN` SHALL have access to user management. Calls to user management by a `USER` MUST be answered with HTTP 403.

#### Scenario: User without admin rights
- **WHEN** a signed-in `USER` retrieves the user list via the API
- **THEN** the system responds with HTTP 403

#### Scenario: Menu entry
- **WHEN** a signed-in `USER` looks at the app shell
- **THEN** they see no entry „Benutzer“

### Requirement: No self-registration
The system MUST NOT offer a way to create an account for oneself. Users SHALL be created by an admin only.

#### Scenario: Sign-in page
- **WHEN** a visitor who is not signed in opens the sign-in page
- **THEN** there is no way to register there

### Requirement: List users
An admin SHALL see all users with username, display name, role, status (active/disabled), two-factor status (set up/pending) and time of last sign-in. Password hashes, TOTP secrets and recovery codes MUST NOT be returned.

#### Scenario: List
- **WHEN** an admin opens user management
- **THEN** they see all users with the details listed above

### Requirement: Create users
An admin SHALL be able to invite a user with username, display name, e-mail address and role. Usernames MUST be unique, regardless of case. The e-mail address MUST be given and MUST be a valid address. Inviting SHALL create the user without a usable password and send a mail to the address with a link to choose a password, valid for 7 days. An admin MUST NOT set or see a password. Inviting MUST fail with „Für Einladungen bitte zuerst den Mailserver einrichten.“ while no outgoing mail server or no public address is configured, and no user MUST be created then. The new user MUST set up two-factor authentication at first sign-in.

#### Scenario: Create
- **WHEN** an admin invites "anna" with role `USER` and the address „anna@example.org“
- **THEN** "anna" appears in the list as „Einladung offen“ with two-factor authentication pending, and „anna@example.org“ receives a mail with a link to choose a password

#### Scenario: Duplicate username
- **WHEN** an admin tries to invite a user "Anna" and "anna" already exists
- **THEN** the system rejects this with the message „Benutzername ist bereits vergeben“

#### Scenario: Missing e-mail address
- **WHEN** an admin tries to invite a user without an e-mail address
- **THEN** the system rejects this with the message „Bitte eine gültige E-Mail-Adresse angeben.“

#### Scenario: No mail server
- **WHEN** no outgoing mail server is configured and an admin invites "anna"
- **THEN** the system rejects this with „Für Einladungen bitte zuerst den Mailserver einrichten.“ and "anna" does not exist

#### Scenario: First sign-in of the new user
- **WHEN** "anna" has chosen her password through the link and signs in for the first time
- **THEN** she must set up two-factor authentication before she sees the overview

#### Scenario: Send the invitation again
- **WHEN** "anna" lost the mail and an admin chooses „Einladung erneut senden“
- **THEN** she receives a new link, and the link of the first mail no longer works

### Requirement: Edit users
An admin SHALL be able to change a user's display name and role. An admin SHALL be able to set a user's e-mail address only while the user has no address or their invitation is still open; a changed address MUST be a valid address and takes effect without confirmation. Once the user has an address and has chosen a password, only the user changes it under „Mein Konto“; an admin's attempt MUST be rejected with „Die E-Mail-Adresse ändert die Person selbst unter „Mein Konto“.“, and the edit dialog SHALL show the address read-only with this hint. Sending the unchanged address MUST be accepted.

#### Scenario: Change role
- **WHEN** an admin changes the role of "anna" to `ADMIN`
- **THEN** "anna" has access to user management on their next request

#### Scenario: Add the address of an existing user
- **WHEN** an admin enters „anna@example.org“ for "anna", who has no address yet
- **THEN** "anna" has this address, and the notice about the missing address disappears for them

#### Scenario: Address of a signed-up user
- **WHEN** an admin tries to change the address of "anna", who has an address and has chosen her password
- **THEN** the address stays unchanged, and the admin sees „Die E-Mail-Adresse ändert die Person selbst unter „Mein Konto“.“

### Requirement: Disable and re-enable users
An admin SHALL be able to disable and re-enable users. Disabling MUST end every existing session of the user immediately and MUST forget all their remembered devices. Users are not deleted, so that later domain data stays assigned to them.

#### Scenario: Disable
- **WHEN** an admin disables "anna" while they are signed in
- **THEN** their next request is answered with HTTP 401, and they can no longer sign in

#### Scenario: Disable a user with a remembered device
- **WHEN** an admin disables "anna", whose laptop is remembered, and enables them again later
- **THEN** the laptop must sign in again with password and code or a passkey

#### Scenario: Re-enable
- **WHEN** an admin enables "anna" again
- **THEN** they can sign in again with their previous credentials and their two-factor authentication

### Requirement: Reset password and two-factor authentication
An admin SHALL be able to reset a user's password: the old password MUST stop working at once, and the user SHALL receive a mail with a link to choose a new password, valid for 24 hours. Resetting the password MUST fail with „Für Einladungen bitte zuerst den Mailserver einrichten.“ while no outgoing mail server or no public address is configured, and the password MUST stay unchanged then. They SHALL also be able to reset the user's two-factor authentication; if the user has an address and outgoing mail is configured, they SHALL receive a mail „Deine Zwei-Faktor-Anmeldung in Logis wurde zurückgesetzt“. In both cases every existing session of the user MUST end, and all their remembered devices MUST be forgotten. After two-factor authentication has been reset, the user MUST set it up again at the next sign-in, their old recovery codes MUST be invalid, and all their passkeys MUST be deleted.

#### Scenario: Reset password
- **WHEN** an admin resets the password of "anna"
- **THEN** her old password no longer works, and she receives a mail with a link to choose a new one

#### Scenario: Reset two-factor authentication
- **WHEN** an admin resets the two-factor authentication of "anna" because they lost their phone
- **THEN** "anna" must set up two-factor authentication again after entering their password, and she receives a mail about the reset

#### Scenario: Reset removes passkeys
- **WHEN** an admin resets the two-factor authentication of "anna", who had a passkey on her lost phone
- **THEN** that passkey can no longer be used to sign in, and "anna" has no passkeys under „Mein Konto“

#### Scenario: Reset forgets remembered devices
- **WHEN** an admin resets the two-factor authentication of "anna", whose lost phone was remembered
- **THEN** the phone can no longer start a session without signing in

### Requirement: At least one active admin
The system MUST prevent the last active admin from being disabled or downgraded to `USER`. An admin MUST NOT be able to disable themselves.

#### Scenario: Last admin
- **WHEN** the only active admin tries to change their own role to `USER`
- **THEN** the system rejects this with the message „Es muss mindestens ein aktiver Admin bestehen bleiben“

#### Scenario: Disable oneself
- **WHEN** an admin tries to disable their own account
- **THEN** the system rejects this
