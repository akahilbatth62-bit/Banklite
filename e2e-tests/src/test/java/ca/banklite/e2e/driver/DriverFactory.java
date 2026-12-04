package ca.banklite.e2e.driver;

import ca.banklite.e2e.config.TestConfig;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;

import java.time.Duration;

/**
 * Creates a browser. Selenium 4's built-in Selenium Manager finds or downloads the matching
 * driver (chromedriver / geckodriver) automatically - no WebDriverManager library needed.
 */
public final class DriverFactory {

    private DriverFactory() {
    }

    public static WebDriver create() {
        WebDriver driver = switch (TestConfig.browser()) {
            case "firefox" -> new FirefoxDriver(firefoxOptions());
            case "edge" -> new EdgeDriver(edgeOptions());
            case "chrome" -> new ChromeDriver(chromeOptions());
            default -> throw new IllegalArgumentException("Unsupported browser: " + TestConfig.browser());
        };
        // Explicit waits ONLY: an implicit wait mixed with explicit waits causes unpredictable timeouts.
        driver.manage().timeouts().implicitlyWait(Duration.ZERO);
        driver.manage().timeouts().pageLoadTimeout(Duration.ofSeconds(30));
        driver.manage().window().setSize(new Dimension(1366, 900));
        return driver;
    }

    private static ChromeOptions chromeOptions() {
        ChromeOptions options = new ChromeOptions();
        if (TestConfig.headless()) {
            options.addArguments("--headless=new");
        }
        options.addArguments("--no-sandbox", "--disable-dev-shm-usage", "--window-size=1366,900", "--lang=en-CA");
        String binary = System.getProperty("chrome.binary", System.getenv("CHROME_BINARY"));
        if (binary != null && !binary.isBlank()) {
            options.setBinary(binary);
        }
        return options;
    }

    private static FirefoxOptions firefoxOptions() {
        FirefoxOptions options = new FirefoxOptions();
        if (TestConfig.headless()) {
            options.addArguments("-headless");
        }
        options.addPreference("intl.accept_languages", "en-CA");
        return options;
    }

    private static EdgeOptions edgeOptions() {
        EdgeOptions options = new EdgeOptions();
        if (TestConfig.headless()) {
            options.addArguments("--headless=new");
        }
        return options;
    }
}
