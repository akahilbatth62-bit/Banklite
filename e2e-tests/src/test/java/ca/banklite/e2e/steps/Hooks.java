package ca.banklite.e2e.steps;

import ca.banklite.e2e.driver.DriverFactory;
import ca.banklite.e2e.support.ApiClient;
import ca.banklite.e2e.support.TestContext;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Hooks {

    private final TestContext context;

    public Hooks(TestContext context) {
        this.context = context;
    }

    @Before(order = 0)
    public void startBrowser() {
        context.setDriver(DriverFactory.create());
    }

    /** On failure: screenshot into the Allure/Cucumber report AND target/screenshots (uploaded by CI). */
    @After(order = 10)
    public void screenshotOnFailure(Scenario scenario) throws IOException {
        if (!scenario.isFailed() || !context.hasDriver()) {
            return;
        }
        byte[] png = ((TakesScreenshot) context.driver()).getScreenshotAs(OutputType.BYTES);
        scenario.attach(png, "image/png", "Screenshot at failure");
        scenario.attach(context.driver().getCurrentUrl(), "text/plain", "URL at failure");
        Path dir = Path.of("target", "screenshots");
        Files.createDirectories(dir);
        String name = scenario.getName().replaceAll("[^A-Za-z0-9-_]+", "_") + "_" + System.currentTimeMillis() + ".png";
        Files.write(dir.resolve(name), png);
    }

    /** Leave shared data clean even if an admin scenario failed half-way. */
    @After(value = "@admin", order = 5)
    public void unfreezeAccounts() {
        Long frozen = context.get("frozenAccountId");
        if (frozen != null) {
            ApiClient.unfreezeIfFrozen(frozen);
        }
    }

    @After(order = 0)
    public void quitBrowser() {
        if (context.hasDriver()) {
            context.driver().quit();
        }
    }
}
