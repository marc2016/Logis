# Spec Delta

## ADDED Requirements

### Requirement: Own app icon
Logis SHALL have its own icon. The browser tab, the home screen of a phone and an app installed from the browser MUST show it. The sign-in page, the password link page and the sidebar MUST show the same icon next to the name „Logis“, and the collapsed sidebar MUST show the icon alone.

#### Scenario: Browser tab
- **WHEN** a user opens Logis in a browser
- **THEN** the tab shows the Logis icon

#### Scenario: Home screen
- **WHEN** a user adds Logis to the home screen of a phone
- **THEN** the home screen shows the Logis icon with the name „Logis“, without transparent or cut-off corners

#### Scenario: Interface
- **WHEN** a user opens the sign-in page and signs in
- **THEN** the sign-in page and the sidebar show the Logis icon next to „Logis“

#### Scenario: Collapsed sidebar
- **WHEN** the user collapses the sidebar
- **THEN** the sidebar shows the Logis icon without the name
