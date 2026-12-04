@a11y
Feature: Accessibility
  Key pages must have no serious or critical WCAG 2.1 AA violations (checked with axe-core).

  Scenario Outline: Public page "<page>" is accessible
    When I open the page "<path>"
    Then the page has no serious accessibility violations

    Examples:
      | page         | path      |
      | sign in      | /login    |
      | registration | /register |

  Scenario Outline: Customer page "<page>" is accessible
    Given I am signed in as "priya.patel@demo.banklite.ca"
    When I open the page "<path>"
    Then the page has no serious accessibility violations

    Examples:
      | page            | path                    |
      | dashboard       | /                       |
      | move money      | /move-money             |
      | deposit         | /move-money?tab=deposit |
      | pay bills       | /bills                  |

  Scenario: Account details page is accessible
    Given I am signed in as "priya.patel@demo.banklite.ca"
    And I open my "chequing" account
    Then the page has no serious accessibility violations

  Scenario: Admin console is accessible
    Given I am signed in as the administrator
    Then the page has no serious accessibility violations
