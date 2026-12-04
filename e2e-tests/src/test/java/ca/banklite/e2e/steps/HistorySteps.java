package ca.banklite.e2e.steps;

import ca.banklite.e2e.pages.AccountDetailsPage;
import ca.banklite.e2e.support.TestContext;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

public class HistorySteps {

    private final TestContext context;

    public HistorySteps(TestContext context) {
        this.context = context;
    }

    private AccountDetailsPage page() {
        return new AccountDetailsPage(context.driver()).waitUntilLoaded();
    }

    @Then("I see {int} transactions on the page")
    public void transactionsOnPage(int count) {
        assertThat(page().visibleRowCount()).isEqualTo(count);
    }

    @Then("the page indicator starts with {string}")
    public void pageIndicator(String prefix) {
        assertThat(page().pageIndicator()).startsWith(prefix);
    }

    @When("I go to the next page")
    public void nextPage() {
        page().nextPage();
        assertThat(page().isPreviousEnabled()).isTrue();
    }

    @When("I filter by type {string}")
    public void filterByType(String type) {
        AccountDetailsPage page = page();
        page.filterByType(type);
        page.apply();
    }

    @Then("every visible transaction has type {string}")
    public void everyVisibleHasType(String type) {
        assertThat(page().visibleTypes()).isNotEmpty().allMatch(type::equals);
    }

    @When("I filter by amounts from {string} to {string}")
    public void filterByAmounts(String min, String max) {
        AccountDetailsPage page = page();
        page.filterByAmount(min, max);
        page.apply();
    }

    @Then("every visible amount is between {string} and {string}")
    public void amountsBetween(String min, String max) {
        assertThat(page().visibleAmounts()).isNotEmpty()
                .allSatisfy(a -> assertThat(a).isBetween(new BigDecimal(min), new BigDecimal(max)));
    }

    @When("I filter by dates from {string} to {string}")
    public void filterByDates(String from, String to) {
        AccountDetailsPage page = page();
        page.filterByDates(from, to);
        page.apply();
    }

    @Then("I see {int} transactions in total")
    public void totalTransactions(int count) {
        assertThat(page().resultCount()).isEqualTo(count);
    }
}
