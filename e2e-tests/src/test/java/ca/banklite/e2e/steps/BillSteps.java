package ca.banklite.e2e.steps;

import ca.banklite.e2e.pages.BillsPage;
import ca.banklite.e2e.support.TestContext;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

public class BillSteps {

    private final TestContext context;

    public BillSteps(TestContext context) {
        this.context = context;
    }

    private BillsPage page() {
        return new BillsPage(context.driver());
    }

    @When("I add the payee {string} with account number {string}")
    public void addPayee(String name, String number) {
        page().open().addPayee(name, number);
    }

    @When("I pay {string} to {string} today")
    public void payToday(String amount, String payee) {
        page().payBill(payee, amount, null);
    }

    @When("I pay {string} to {string} in {int} days")
    public void payLater(String amount, String payee, int days) {
        String date = LocalDate.now(ZoneId.of("America/Toronto")).plusDays(days).toString();
        page().payBill(payee, amount, date);
        page().successMessageContaining("scheduled for " + date);
    }

    @Then("I see the bill confirmation {string}")
    public void billConfirmation(String text) {
        assertThat(page().successMessageContaining(text)).contains(text);
    }

    @Then("the latest payment to {string} has status {string}")
    public void latestStatus(String payee, String status) {
        assertThat(page().statusOfLatestPaymentTo(payee)).isEqualTo(status);
    }
}
