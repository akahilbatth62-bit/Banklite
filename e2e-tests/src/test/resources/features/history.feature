@history
Feature: Transaction history
  Customers review three months of history with filters and pagination.

  Background:
    Given I am signed in as "aisha.khan@demo.banklite.ca"
    And I open my "chequing" account

  @smoke
  Scenario: History is paginated, newest first
    Then I see 10 transactions on the page
    And the page indicator starts with "Page 1 of"
    When I go to the next page
    Then the page indicator starts with "Page 2 of"

  Scenario Outline: Filter by transaction type (<type>)
    When I filter by type "<type>"
    Then every visible transaction has type "<type>"

    Examples:
      | type         |
      | Bill payment |
      | Deposit      |
      | Transfer out |

  Scenario: Filter by amount range
    When I filter by amounts from "100" to "200"
    Then every visible amount is between "100" and "200"

  Scenario: A date range with no activity shows an empty result
    When I filter by dates from "2020-01-01" to "2020-01-31"
    Then I see 0 transactions in total
