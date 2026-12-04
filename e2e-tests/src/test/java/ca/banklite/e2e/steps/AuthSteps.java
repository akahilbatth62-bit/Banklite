package ca.banklite.e2e.steps;

import ca.banklite.e2e.pages.DashboardPage;
import ca.banklite.e2e.pages.LoginPage;
import ca.banklite.e2e.pages.RegisterPage;
import ca.banklite.e2e.support.TestContext;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

public class AuthSteps {

    private final TestContext context;
    private final CommonSteps common;

    public AuthSteps(TestContext context, CommonSteps common) {
        this.context = context;
        this.common = common;
    }

    private LoginPage login() {
        return new LoginPage(context.driver());
    }

    @Given("I am on the sign-in page")
    public void iAmOnTheSignInPage() {
        login().open();
    }

    @When("I sign in as {string} with password {string}")
    public void iSignInAs(String email, String password) {
        login().signIn(email, password);
    }

    @When("I enter a wrong password {int} times for that customer")
    public void wrongPasswordTimes(int times) {
        for (int i = 1; i <= times; i++) {
            login().signIn(context.customer().email(), "WrongPassword1!");
            // wait for each response before retrying, otherwise we'd race the previous request
            String expected = i < times ? "Invalid email or password" : "Too many failed attempts";
            String message = login().errorMessage();
            assertThat(message).as("attempt %d", i).contains(expected);
        }
    }

    @When("I sign in as that customer with the correct password")
    public void signInWithCorrectPassword() {
        login().open().signIn(context.customer().email(), context.customer().password());
    }

    @Then("I see the sign-in error {string}")
    public void iSeeTheSignInError(String message) {
        assertThat(login().errorMessage()).contains(message);
    }

    @Then("I am still on the sign-in page")
    public void iAmStillOnTheSignInPage() {
        assertThat(login().currentPath()).isEqualTo("/login");
    }

    @Then("the header shows {string}")
    public void theHeaderShows(String name) {
        assertThat(new DashboardPage(context.driver()).signedInUser()).isEqualTo(name);
    }

    @When("I sign out")
    public void iSignOut() {
        new DashboardPage(context.driver()).signOut();
    }

    @Then("I am on the sign-in page with a signed-out message")
    public void signedOutMessage() {
        assertThat(login().showsSignedOutMessage()).isTrue();
    }

    @Then("opening my dashboard sends me back to sign in")
    public void dashboardRedirectsToLogin() {
        common.iNavigateTo("/");
        login().waitForPath("/login");
    }

    // ----- registration -----

    @Given("I am on the registration page")
    public void iAmOnTheRegistrationPage() {
        new RegisterPage(context.driver()).open();
    }

    @When("I register as {string} {string} with a unique email and password {string}")
    public void iRegister(String first, String last, String password) {
        String email = "ui-" + UUID.randomUUID().toString().substring(0, 8) + "@test.banklite.ca";
        context.put("email", email);
        context.put("password", password);
        new RegisterPage(context.driver()).register(first, last, email, password, password);
    }

    @Then("I am asked to sign in with a success message")
    public void askedToSignIn() {
        login().waitForPath("/login");
    }

    @When("I sign in with my new credentials")
    public void signInWithNewCredentials() {
        // the email is pre-filled after registration; type it anyway like a real user would
        login().signIn(context.get("email"), context.get("password"));
    }

    @Then("the password field shows {string}")
    public void passwordFieldShows(String message) {
        RegisterPage page = new RegisterPage(context.driver());
        assertThat(page.fieldError("password")).containsIgnoringCase(message);
        assertThat(page.isFieldMarkedInvalid("password")).isTrue();
    }
}
