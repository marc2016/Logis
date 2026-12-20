## MODIFIED Requirements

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
