@registration
Feature: Opening an account
  New customers register online and immediately get a chequing and a savings account.

  @smoke
  Scenario: Register, sign in and see two empty accounts
    Given I am on the registration page
    When I register as "Nora" "Singh" with a unique email and password "Str0ng!Pass"
    Then I am asked to sign in with a success message
    When I sign in with my new credentials
    Then I see my accounts dashboard
    And my "chequing" balance is "$0.00"
    And my "savings" balance is "$0.00"

  Scenario Outline: Password rules are enforced (<rule>)
    Given I am on the registration page
    When I register as "Test" "User" with a unique email and password "<password>"
    Then the password field shows "<message>"

    Examples:
      | rule              | password    | message             |
      | too short         | Ab1!        | at least 8          |
      | no uppercase      | lowercase1! | an uppercase letter |
      | no lowercase      | UPPERCASE1! | a lowercase letter  |
      | no digit          | NoDigits!!  | a digit             |
      | no special char   | NoSpecial12 | a special character |
