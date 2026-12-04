@money
Feature: Moving money
  Customers deposit, withdraw and transfer simulated money. Balances must always be exact.

  Background:
    Given I am signed in as a new customer "Maya" with "$500.00" in chequing

  @smoke
  Scenario: Transfer between my own accounts
    When I transfer "125.50" from "chequing" to "savings"
    Then I see a transfer confirmation for "$125.50"
    And on my dashboard my "chequing" balance is "$374.50"
    And on my dashboard my "savings" balance is "$125.50"

  Scenario: Send money to another customer by email
    Given another customer "Theo" exists
    When I send "40.00" to that customer with message "Concert tickets"
    Then I see a transfer confirmation for "$40.00"
    And on my dashboard my "chequing" balance is "$460.00"

  Scenario: A transfer larger than my balance is blocked
    When I transfer "500.01" from "chequing" to "savings"
    Then I see the transfer error "Insufficient funds"
    And on my dashboard my "chequing" balance is "$500.00"

  Scenario Outline: Invalid amounts are rejected before anything is sent (<case>)
    When I transfer "<amount>" from "chequing" to "savings"
    Then the amount field shows "<message>"

    Examples:
      | case               | amount   | message                                          |
      | empty              |          | Enter an amount                                  |
      | negative           | -10      | Enter a positive amount with at most 2 decimals  |
      | three decimals     | 10.999   | Enter a positive amount with at most 2 decimals  |
      | zero               | 0        | Amount must be greater than zero                 |
      | over the maximum   | 10000.01 | Maximum per transaction is $10,000.00            |

  Scenario: Deposit and withdraw
    When I deposit "250.25" into "savings"
    Then I see the "deposit" confirmation "New balance $250.25"
    When I withdraw "100.00" from "chequing"
    Then I see the "withdraw" confirmation "New balance $400.00"
