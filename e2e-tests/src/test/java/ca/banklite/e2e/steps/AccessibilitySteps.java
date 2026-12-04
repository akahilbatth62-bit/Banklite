package ca.banklite.e2e.steps;

import ca.banklite.e2e.config.TestConfig;
import ca.banklite.e2e.support.AccessibilityChecker;
import ca.banklite.e2e.support.TestContext;
import com.deque.html.axecore.results.Results;
import com.deque.html.axecore.results.Rule;
import io.cucumber.java.Scenario;
import io.cucumber.java.Before;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class AccessibilitySteps {

    private final TestContext context;
    private Scenario scenario;

    public AccessibilitySteps(TestContext context) {
        this.context = context;
    }

    @Before
    public void rememberScenario(Scenario scenario) {
        this.scenario = scenario;
    }

    @When("I open the page {string}")
    public void openPage(String path) {
        context.driver().get(TestConfig.baseUrl() + path);
    }

    @Then("the page has no serious accessibility violations")
    public void noSeriousViolations() {
        WebDriverWait wait = new WebDriverWait(context.driver(), TestConfig.timeout());
        // wait until the React app has rendered real content (no loading spinner, an h1 present)
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.tagName("h1")));
        wait.until(ExpectedConditions.invisibilityOfElementLocated(By.cssSelector(".spinner")));

        Results results = AccessibilityChecker.analyze(context.driver());
        List<Rule> blocking = AccessibilityChecker.blocking(results);
        scenario.attach("Violations: " + results.getViolations().size() + " (blocking: " + blocking.size() + ")\n"
                + AccessibilityChecker.describe(results.getViolations()), "text/plain", "axe-core report");
        assertThat(blocking).as("Serious/critical axe violations:\n" + AccessibilityChecker.describe(blocking)).isEmpty();
    }
}
