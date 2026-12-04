@admin
Feature: Back-office administration
  Administrators can freeze suspicious accounts; every action is audited.

  @smoke @security
  Scenario: Admin freezes and unfreezes a customer's account
    Given a new customer "Felix" exists with "$100.00" in chequing
    And I am signed in as the administrator
    When I freeze that customer's "chequing" account
    Then that customer's "chequing" account shows status "FROZEN"
    And the audit log shows an "ACCOUNT_FROZEN" entry for that customer
    When that customer tries to withdraw "10.00" from "chequing"
    Then the withdrawal is refused with "frozen"
    When I am signed in as the administrator
    And I unfreeze that customer's "chequing" account
    Then that customer's "chequing" account shows status "ACTIVE"
