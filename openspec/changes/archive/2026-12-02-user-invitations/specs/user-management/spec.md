## MODIFIED Requirements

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

### Requirement: Reset password and two-factor authentication
An admin SHALL be able to reset a user's password: the old password MUST stop working at once, and the user SHALL receive a mail with a link to choose a new password, valid for 24 hours. Resetting the password MUST fail with „Für Einladungen bitte zuerst den Mailserver einrichten.“ while no outgoing mail server or no public address is configured, and the password MUST stay unchanged then. They SHALL also be able to reset the user's two-factor authentication. In both cases every existing session of the user MUST end, and all their remembered devices MUST be forgotten. After two-factor authentication has been reset, the user MUST set it up again at the next sign-in, their old recovery codes MUST be invalid, and all their passkeys MUST be deleted.

#### Scenario: Reset password
- **WHEN** an admin resets the password of "anna"
- **THEN** her old password no longer works, and she receives a mail with a link to choose a new one

#### Scenario: Reset two-factor authentication
- **WHEN** an admin resets the two-factor authentication of "anna" because they lost their phone
- **THEN** "anna" must set up two-factor authentication again after entering their password

#### Scenario: Reset removes passkeys
- **WHEN** an admin resets the two-factor authentication of "anna", who had a passkey on her lost phone
- **THEN** that passkey can no longer be used to sign in, and "anna" has no passkeys under „Mein Konto“

#### Scenario: Reset forgets remembered devices
- **WHEN** an admin resets the two-factor authentication of "anna", whose lost phone was remembered
- **THEN** the phone can no longer start a session without signing in
