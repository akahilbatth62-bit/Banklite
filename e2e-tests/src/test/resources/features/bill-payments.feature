@bills
Feature: Paying bills
  Customers add payees such as Hydro One or Rogers and pay them now or on a future date.

  Background:
    Given I am signed in as a new customer "Zoe" with "$300.00" in chequing

  Scenario: Add a payee and pay a bill today
    When I add the payee "Hydro One" with account number "1234567890"
    And I pay "89.99" to "Hydro One" today
    Then I see the bill confirmation "Paid $89.99 to Hydro One"
    And the latest payment to "Hydro One" has status "PAID"
    And on my dashboard my "chequing" balance is "$210.01"

  Scenario: Schedule a future bill payment
    When I add the payee "Rogers" with account number "555666777"
    And I pay "45.00" to "Rogers" in 5 days
    Then the latest payment to "Rogers" has status "SCHEDULED"
    And on my dashboard my "chequing" balance is "$300.00"
