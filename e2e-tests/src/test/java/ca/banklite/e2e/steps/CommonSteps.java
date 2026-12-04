package ca.banklite.e2e.steps;

import ca.banklite.e2e.config.TestConfig;
import ca.banklite.e2e.pages.AdminPage;
import ca.banklite.e2e.pages.BasePage;
import ca.banklite.e2e.pages.DashboardPage;
import ca.banklite.e2e.pages.LoginPage;
import ca.banklite.e2e.support.ApiClient;
import ca.banklite.e2e.support.TestContext;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.openqa.selenium.JavascriptExecutor;

import static org.assertj.core.api.Assertions.assertThat;

/** Steps shared by several features: signing in, test customers, navigation, balances. */
public class CommonSteps {

    private final TestContext context;

    public CommonSteps(TestContext context) {
        this.context = context;
    }

    /** Starts from a clean session (signs out whoever was signed in) and signs in through the UI. */
    void signInThroughUi(String email, String password) {
        // If someone is already signed in, /login redirects away. Load the app origin first so we
        // can clear its sessionStorage (where the JWT lives), then open the login page fresh.
        context.driver().get(TestConfig.baseUrl() + "/login");
        ((JavascriptExecutor) context.driver()).executeScript("window.sessionStorage.clear();");
        new LoginPage(context.driver()).open().signIn(email, password);
    }

    @Given("I am signed in as {string}")
    public void iAmSignedInAs(String email) {
        signInThroughUi(email, TestConfig.DEMO_PASSWORD);
        new DashboardPage(context.driver()).waitUntilLoaded();
    }

    @Given("I am signed in as the administrator")
    public void iAmSignedInAsTheAdministrator() {
        signInThroughUi(TestConfig.ADMIN_EMAIL, TestConfig.ADMIN_PASSWORD);
        new AdminPage(context.driver()).waitUntilLoaded();
    }

    @Given("a new customer {string} exists")
    public void aNewCustomerExists(String firstName) {
        context.setCustomer(ApiClient.createCustomer(firstName));
    }

    @Given("a new customer {string} exists with {string} in chequing")
    public void aNewCustomerExistsWithBalance(String firstName, String balance) {
        ApiClient.Customer c = ApiClient.createCustomer(firstName);
        ApiClient.deposit(c, c.chequingId(), BasePage.money(balance).toPlainString());
        context.setCustomer(c);
    }

    @Given("I am signed in as a new customer {string}")
    public void iAmSignedInAsANewCustomer(String firstName) {
        aNewCustomerExists(firstName);
        iAmSignedInAs(context.customer().email());
    }

    @Given("I am signed in as a new customer {string} with {string} in chequing")
    public void iAmSignedInAsANewCustomerWithBalance(String firstName, String balance) {
        aNewCustomerExistsWithBalance(firstName, balance);
        iAmSignedInAs(context.customer().email());
    }

    @When("I navigate to {string}")
    public void iNavigateTo(String path) {
        context.driver().get(TestConfig.baseUrl() + path);
    }

    @Then("I am redirected to {string}")
    public void iAmRedirectedTo(String path) {
        new DashboardPage(context.driver()).waitForPath(path);
    }

    @Then("I see my accounts dashboard")
    public void iSeeMyAccountsDashboard() {
        DashboardPage dashboard = new DashboardPage(context.driver()).waitUntilLoaded();
        assertThat(dashboard.heading()).startsWith("Welcome back");
        assertThat(dashboard.hasAccount("chequing")).isTrue();
        assertThat(dashboard.hasAccount("savings")).isTrue();
    }

    @Then("my {string} balance is {string}")
    public void myBalanceIs(String type, String expected) {
        assertThat(new DashboardPage(context.driver()).waitUntilLoaded().balance(type))
                .isEqualByComparingTo(BasePage.money(expected));
    }

    @Then("on my dashboard my {string} balance is {string}")
    public void onMyDashboardMyBalanceIs(String type, String expected) {
        assertThat(new DashboardPage(context.driver()).open().balance(type))
                .isEqualByComparingTo(BasePage.money(expected));
    }

    @Given("I open my {string} account")
    public void iOpenMyAccount(String type) {
        new DashboardPage(context.driver()).open().openAccount(type);
    }
}
