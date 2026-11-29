## ADDED Requirements

### Requirement: Utility statement in the rent account
A settled utility statement SHALL add its result to the rent account of each tenancy, dated on the day it was settled: an additional payment as an amount due, a credit as an amount paid. It SHALL be allocated like rent and count in the arrears. Cancelling the statement SHALL remove these entries.

#### Scenario: Additional payment due
- **WHEN** the statement for 2027 is settled on 15 March 2028 with an additional payment of 150,00 for Erika Musterfrau
- **THEN** her rent account shows „Nebenkosten 2027“ with 150,00 due in March 2028

#### Scenario: Credit set off against rent
- **WHEN** the result is a credit of 100,00 and March 2028 is open with 800,00
- **THEN** March 2028 is open with 700,00
