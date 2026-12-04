package ca.banklite.e2e.steps;

import ca.banklite.e2e.pages.MoveMoneyPage;
import ca.banklite.e2e.support.ApiClient;
import ca.banklite.e2e.support.TestContext;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import static org.assertj.core.api.Assertions.assertThat;

public class MoneySteps {

    private final TestContext context;

    public MoneySteps(TestContext context) {
        this.context = context;
    }

    private MoveMoneyPage page() {
        return new MoveMoneyPage(context.driver());
    }

    @Given("another customer {string} exists")
    public void anotherCustomerExists(String firstName) {
        context.put("recipient", ApiClient.createCustomer(firstName));
    }

    @When("I transfer {string} from {string} to {string}")
    public void iTransfer(String amount, String from, String to) {
        page().open("transfer").transferBetweenOwnAccounts(from, to, amount);
    }

    @When("I send {string} to that customer with message {string}")
    public void iSendToThatCustomer(String amount, String message) {
        ApiClient.Customer recipient = context.get("recipient");
        MoveMoneyPage page = page().open("transfer");
        assertThat(page.remainingDailyLimit()).isEqualTo("$3,000.00");
        page.transferToCustomer(recipient.email(), amount, message);
    }

    @Then("I see a transfer confirmation for {string}")
    public void transferConfirmation(String amount) {
        assertThat(page().transferSuccess()).contains("Transferred " + amount);
    }

    @Then("I see the transfer error {string}")
    public void transferError(String message) {
        assertThat(page().transferError()).contains(message);
    }

    @Then("the amount field shows {string}")
    public void amountFieldShows(String message) {
        assertThat(page().amountFieldError()).isEqualTo(message);
    }

    @When("I deposit {string} into {string}")
    public void iDeposit(String amount, String account) {
        page().open("deposit").deposit(account, amount);
    }

    @When("I withdraw {string} from {string}")
    public void iWithdraw(String amount, String account) {
        page().open("withdraw").withdraw(account, amount);
    }

    @Then("I see the {string} confirmation {string}")
    public void cashConfirmation(String kind, String text) {
        assertThat(page().cashResult(kind, "success")).contains(text);
    }
}
