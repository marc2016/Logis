## ADDED Requirements

### Requirement: Manage owner-use labels
The page „Labels“ SHALL list, for a chosen vacation rental unit the user can see, its labels that owner uses carry, each with the number of owner uses and their nights, sorted by name. Users with at least `EDITOR` on the unit SHALL rename, merge and delete labels; viewers SHALL see the list without these actions. Renaming SHALL change the label on all its owner uses; a name that another label of the unit already has, compared without regard to case and surrounding spaces, MUST be rejected with „Dieses Label gibt es schon. Bitte zusammenführen.“. Merging SHALL move all owner uses of a label to another label of the same unit and remove the merged label; an owner use carrying both SHALL keep the target once. Deleting SHALL ask for confirmation naming the number of owner uses and SHALL remove the label from them, keeping the owner uses.

#### Scenario: Rename a label
- **WHEN** Anna renames „Familie A.“ on "Haus Waldeck", carried by 3 owner uses, to „Familie A“ and no other label has that name
- **THEN** all 3 owner uses show „Familie A“

#### Scenario: Rename onto an existing name
- **WHEN** Anna renames „familie a“ to „Familie A“ and „Familie A“ already exists on "Haus Waldeck"
- **THEN** the system rejects it with „Dieses Label gibt es schon. Bitte zusammenführen.“

#### Scenario: Merge two spellings
- **WHEN** Anna merges „familie a“ (2 owner uses) into „Familie A“ (3 owner uses, one of them also carries „familie a“)
- **THEN** „familie a“ is gone and „Familie A“ is carried by 4 owner uses

#### Scenario: Delete a label
- **WHEN** Anna deletes „Test“, carried by 1 owner use, and confirms „Test von 1 Eigenbelegung entfernen?“
- **THEN** the label is gone and the owner use still exists without it

#### Scenario: Viewer
- **WHEN** Dieter, who may only view "Haus Waldeck", opens „Labels“
- **THEN** he sees the labels with their numbers but cannot rename, merge or delete them
