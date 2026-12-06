# Spec Delta

## ADDED Requirements

### Requirement: Contact address
An agency SHALL have an optional contact address for mails from owners, edited by every signed-in user on the page „Vermittler“ and shown in its list. The address MUST be a valid mail address of at most 254 characters; otherwise saving MUST be refused with „Bitte eine gültige E-Mail-Adresse angeben.“. Clearing the field SHALL remove the address. Existing agencies SHALL have no contact address.

#### Scenario: Add the address
- **WHEN** Anna enters `eigentuemer@fewo.example.org` as the contact address of „Fewo & Meer“
- **THEN** the list shows it, and owner-use mails to „Fewo & Meer“ go to this address

#### Scenario: Invalid address
- **WHEN** Anna enters „fewo at example“
- **THEN** saving is refused with „Bitte eine gültige E-Mail-Adresse angeben.“
