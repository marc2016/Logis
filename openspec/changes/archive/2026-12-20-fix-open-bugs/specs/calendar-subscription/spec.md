# Spec Delta

## MODIFIED Requirements

### Requirement: Feed access follows the creator
The system MUST deliver a feed only while its link exists, its creator's account is enabled and the creator still has an effective role on the unit. Otherwise the request MUST fail without revealing whether the link ever existed.

#### Scenario: Creator loses access
- **WHEN** the sharing of "Haus Waldeck" with Dieter is removed
- **THEN** Dieter's links of that unit no longer deliver a feed

#### Scenario: Creator is disabled
- **WHEN** an admin disables Anna's account
- **THEN** Anna's links no longer deliver a feed, with the same response as for a revoked link

#### Scenario: Unknown address
- **WHEN** someone fetches a feed address with a made-up secret
- **THEN** the request fails with the same response as for a revoked link
