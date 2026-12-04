package ca.banklite.e2e.steps;

import ca.banklite.e2e.pages.AdminPage;
import ca.banklite.e2e.pages.DashboardPage;
import ca.banklite.e2e.pages.MoveMoneyPage;
import ca.banklite.e2e.support.TestContext;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import static org.assertj.core.api.Assertions.assertThat;

public class AdminSteps {

    private final TestContext context;
    private final CommonSteps common;

    public AdminSteps(TestContext context, CommonSteps common) {
        this.context = context;
        this.common = common;
    }

    private AdminPage page() {
        return new AdminPage(context.driver()).waitUntilLoaded();
    }

    @When("I freeze that customer's {string} account")
    public void freeze(String type) {
        context.put("frozenAccountId", type.equals("savings") ? context.customer().savingsId() : context.customer().chequingId());
        page().freeze(context.customer().email(), type);
    }

    @When("I unfreeze that customer's {string} account")
    public void unfreeze(String type) {
        page().unfreeze(context.customer().email(), type);
    }

    @Then("that customer's {string} account shows status {string}")
    public void status(String type, String status) {
        assertThat(page().status(context.customer().email(), type)).isEqualTo(status);
    }

    @Then("the audit log shows an {string} entry for that customer")
    public void auditEntry(String action) {
        AdminPage page = page();
        page.filterAudit(action);
        assertThat(page.auditRowsText()).anyMatch(row -> row.contains(action) && row.contains(context.customer().email()));
    }

    @When("that customer tries to withdraw {string} from {string}")
    public void customerWithdraws(String amount, String type) {
        common.iAmSignedInAs(context.customer().email());
        assertThat(new DashboardPage(context.driver()).openAccount(type).isFrozen()).isTrue();
        new MoveMoneyPage(context.driver()).open("withdraw").withdraw(type, amount);
    }

    @Then("the withdrawal is refused with {string}")
    public void withdrawalRefused(String text) {
        assertThat(new MoveMoneyPage(context.driver()).cashResult("withdraw", "error")).containsIgnoringCase(text);
    }
}
