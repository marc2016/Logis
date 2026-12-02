## ADDED Requirements

### Requirement: Forgotten password
The sign-in page SHALL offer „Passwort vergessen?“, asking for username or e-mail address. The system SHALL answer every request the same way, „Falls es dieses Konto gibt, haben wir eine E-Mail mit einem Link geschickt.“, and MUST NOT reveal whether an account exists, also not by the time of the answer. An enabled account with an e-mail address and a chosen password SHALL receive a mail with a link to choose a new password, valid for 1 hour; at most 3 such mails per account and hour SHALL be sent. The old password MUST keep working until the link is used, and two-factor authentication MUST stay as it is. Such a link MUST NOT make an open invitation or an admin's reset link invalid.

#### Scenario: Request a link
- **WHEN** Anna enters „anna@example.org“ under „Passwort vergessen?“
- **THEN** she sees the answer of the requirement and receives a mail with a link valid for 1 hour

#### Scenario: Unknown account
- **WHEN** someone enters „niemand“
- **THEN** they see the same answer, and no mail is sent

#### Scenario: Old password until the link is used
- **WHEN** someone requested a link for "anna" and she signs in with her old password before using it
- **THEN** the sign-in works

#### Scenario: New password, second factor stays
- **WHEN** Anna chooses a new password through the link and signs in
- **THEN** she is asked for the code from her authenticator app

#### Scenario: Too many requests
- **WHEN** a link for "anna" is requested a fourth time within an hour
- **THEN** the answer is the same, and no fourth mail is sent

## MODIFIED Requirements

### Requirement: Choose a password through a link
A link from an invitation, a password reset or a forgotten password SHALL open the page „Passwort festlegen“ without signing in. It SHALL show the username and ask for the new password twice; the password rules SHALL apply. Saving SHALL set the password, end every session of the user and lead to the sign-in page. A link MUST work only once and only until it expires; a new invitation or admin reset MUST make the user's older links invalid, and a new forgotten-password link the user's older forgotten-password links; otherwise the page MUST show „Der Link ist abgelaufen oder wurde schon benutzt.“ Links MUST be stored only as a hash. A disabled user's link MUST NOT work.

#### Scenario: Choose the password
- **WHEN** "anna" opens the link from her invitation and saves a valid password twice
- **THEN** the sign-in page opens, and she signs in with that password

#### Scenario: Link used twice
- **WHEN** "anna" opens the same link again after choosing her password
- **THEN** the page shows „Der Link ist abgelaufen oder wurde schon benutzt.“

#### Scenario: Expired link
- **WHEN** "anna" opens her invitation link 8 days after it was sent
- **THEN** the page shows „Der Link ist abgelaufen oder wurde schon benutzt.“
