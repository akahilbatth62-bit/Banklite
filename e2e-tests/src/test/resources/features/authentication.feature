@auth
Feature: Signing in and out
  As a BankLite customer
  I want to sign in securely
  So that only I can see and move my money

  @smoke
  Scenario: Customer signs in with valid credentials
    Given I am on the sign-in page
    When I sign in as "aisha.khan@demo.banklite.ca" with password "Demo123!"
    Then I see my accounts dashboard
    And the header shows "Aisha Khan"

  Scenario Outline: Sign-in is refused with invalid credentials
    Given I am on the sign-in page
    When I sign in as "<email>" with password "<password>"
    Then I see the sign-in error "<message>"
    And I am still on the sign-in page

    Examples:
      | email                       | password  | message                        |
      | aisha.khan@demo.banklite.ca | WrongPw1! | Invalid email or password      |
      | nobody@demo.banklite.ca     | Demo123!  | Invalid email or password      |
      | aisha.khan@demo.banklite.ca |           | Enter your email and password  |

  @security
  Scenario: Sign-in is locked after 5 wrong passwords
    Given a new customer "Lena" exists
    And I am on the sign-in page
    When I enter a wrong password 5 times for that customer
    Then I see the sign-in error "Too many failed attempts"
    When I sign in as that customer with the correct password
    Then I see the sign-in error "locked for 15 minutes"

  Scenario: Customer signs out
    Given I am signed in as a new customer "Omar"
    When I sign out
    Then I am on the sign-in page with a signed-out message
    And opening my dashboard sends me back to sign in

  @security
  Scenario: A customer cannot open the admin console
    Given I am signed in as a new customer "Ivy"
    When I navigate to "/admin"
    Then I am redirected to "/"
