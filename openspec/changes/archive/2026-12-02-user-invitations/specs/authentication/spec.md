## ADDED Requirements

### Requirement: Choose a password through a link
A link from an invitation or a password reset SHALL open the page „Passwort festlegen“ without signing in. It SHALL show the username and ask for the new password twice; the password rules SHALL apply. Saving SHALL set the password, end every session of the user and lead to the sign-in page. A link MUST work only once and only until it expires, and only the newest link of a user MUST work; otherwise the page MUST show „Der Link ist abgelaufen oder wurde schon benutzt.“ Links MUST be stored only as a hash. A disabled user's link MUST NOT work.

#### Scenario: Choose the password
- **WHEN** "anna" opens the link from her invitation and saves a valid password twice
- **THEN** the sign-in page opens, and she signs in with that password

#### Scenario: Link used twice
- **WHEN** "anna" opens the same link again after choosing her password
- **THEN** the page shows „Der Link ist abgelaufen oder wurde schon benutzt.“

#### Scenario: Expired link
- **WHEN** "anna" opens her invitation link 8 days after it was sent
- **THEN** the page shows „Der Link ist abgelaufen oder wurde schon benutzt.“
