package ca.banklite.e2e.runners;

import io.cucumber.testng.AbstractTestNGCucumberTests;
import io.cucumber.testng.CucumberOptions;
import org.testng.annotations.DataProvider;

/**
 * TestNG entry point for Cucumber. Each Gherkin scenario becomes a TestNG test.
 * parallel = true runs scenarios concurrently (thread count: -Ddataproviderthreadcount=N);
 * this is safe because every scenario gets its own browser and its own test customer.
 *
 * Filter by tag: mvn test -Dcucumber.filter.tags="@smoke and not @a11y"
 */
@CucumberOptions(
        features = "classpath:features",
        glue = "ca.banklite.e2e.steps",
        plugin = {
                "pretty",
                "summary",
                "io.qameta.allure.cucumber7jvm.AllureCucumber7Jvm",
                "html:target/cucumber-report.html",
                "json:target/cucumber.json"
        })
public class RunCucumberTest extends AbstractTestNGCucumberTests {

    @Override
    @DataProvider(parallel = true)
    public Object[][] scenarios() {
        return super.scenarios();
    }
}
