## MODIFIED Requirements

### Requirement: Recovery codes
Each recovery code SHALL be usable exactly once in the second sign-in step instead of a TOTP code. The codes MUST be stored only as hashes. A user SHALL be able to generate new codes, which invalidates all previous ones. Generating new codes MUST require the current password; with a missing or wrong password the codes MUST stay unchanged and the user SHALL see „Das aktuelle Passwort ist falsch.“

#### Scenario: Sign-in with a recovery code
- **WHEN** the user enters an unused recovery code in the second step
- **THEN** they are signed in, and this code is invalid afterwards

#### Scenario: Generate new codes
- **WHEN** the signed-in user generates new recovery codes under „Mein Konto“ and enters their current password
- **THEN** they see 10 new codes, and none of the old codes works anymore

#### Scenario: Wrong password
- **WHEN** the signed-in user generates new recovery codes with a wrong password
- **THEN** they see „Das aktuelle Passwort ist falsch.“, and the old codes still work

### Requirement: Sign-in with a passkey
If passkeys are configured, the sign-in page SHALL offer „Mit Passkey anmelden“. A passkey registered by the user, used with user verification on the device (for example Face ID, Touch ID or a PIN), SHALL sign the user in completely without password or TOTP code. If the user has to change their start password, this MUST still be asked for before access to domain endpoints. A passkey of a disabled user, an unknown passkey or a failed verification MUST NOT sign in, and the message MUST be „Anmeldung mit Passkey fehlgeschlagen“. Failed passkey sign-ins of a known user MUST count towards the lockout like failed password or code attempts, and the per-IP limit of sign-in requests MUST apply. A lockout MUST NOT stop a successful passkey sign-in, so that wrong passwords entered by others cannot keep the owner out; a successful passkey sign-in ends the lockout. A passkey MUST only work on the configured domain.

#### Scenario: Sign in with a passkey
- **WHEN** Anna chooses „Mit Passkey anmelden“ and confirms with Touch ID on her MacBook, where she has added a passkey
- **THEN** she is signed in and sees the overview, without entering password or code

#### Scenario: Cancelled on the device
- **WHEN** Anna chooses „Mit Passkey anmelden“ and cancels the prompt on her device
- **THEN** she stays on the sign-in page and can sign in with password and code

#### Scenario: Disabled user
- **WHEN** a disabled user signs in with their passkey
- **THEN** they stay signed out and see „Anmeldung mit Passkey fehlgeschlagen“

#### Scenario: Locked user
- **WHEN** Anna is locked after someone entered 5 wrong passwords for her and then uses her passkey
- **THEN** she is signed in, and the lockout ends

#### Scenario: Not configured
- **WHEN** no public address is configured
- **THEN** the sign-in page offers no passkey sign-in, and sign-in with password and code works as before

### Requirement: Own e-mail address
Under „Mein Konto“, a fully signed-in user SHALL see their e-mail address and SHALL be able to change it. The change MUST be confirmed with a 6-digit code that Logis sends to the new address together with the user's current password. The address MUST only change once the code and the correct password are entered. A code MUST be valid for 30 minutes and for 5 attempts, a wrong password MUST count as an attempt, and a new request MUST replace an earlier code.

#### Scenario: Change the address
- **WHEN** Anna enters „anna.neu@example.org“ and then the code from the mail sent to that address and her current password
- **THEN** „anna.neu@example.org“ is their address

#### Scenario: Wrong code
- **WHEN** Anna enters a wrong code
- **THEN** the address stays unchanged, and they see „Der Code ist ungültig oder abgelaufen.“

#### Scenario: Wrong password
- **WHEN** Anna enters the right code but a wrong or no password
- **THEN** the address stays unchanged, and they see „Das aktuelle Passwort ist falsch.“

#### Scenario: Too many attempts
- **WHEN** Anna has entered a wrong code 5 times
- **THEN** the code is no longer accepted, even if correct, and Anna has to request a new one

#### Scenario: Expired code
- **WHEN** Anna enters the code 31 minutes after requesting it
- **THEN** the address stays unchanged, and they see „Der Code ist ungültig oder abgelaufen.“

## ADDED Requirements

### Requirement: Rate limit for password checks of signed-in users
Requests that check the current password of a signed-in user (changing the password, confirming a new address, generating recovery codes, starting a passkey registration) MUST be limited per client IP like the sign-in steps.

#### Scenario: Guessing the password from a session
- **WHEN** a session sends more than the allowed number of such requests per minute from one IP
- **THEN** further requests are answered with HTTP 429 until the limit allows them again
