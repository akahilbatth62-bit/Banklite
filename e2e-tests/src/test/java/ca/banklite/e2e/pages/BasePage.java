package ca.banklite.e2e.pages;

import ca.banklite.e2e.config.TestConfig;
import org.openqa.selenium.*;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.util.List;

/**
 * Page Object Model base class. Tests talk to pages ("loginPage.signIn(...)"), never to raw
 * locators - when the UI changes, only the page object changes, not dozens of tests.
 *
 * <p>Every interaction goes through an EXPLICIT wait (WebDriverWait + ExpectedConditions): we wait
 * for the specific condition we need instead of Thread.sleep() or a global implicit wait. That's
 * the #1 cure for flaky UI tests.
 */
public abstract class BasePage {

    protected final WebDriver driver;
    protected final WebDriverWait wait;

    protected BasePage(WebDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, TestConfig.timeout());
    }

    protected void navigate(String path) {
        driver.get(TestConfig.baseUrl() + path);
    }

    protected WebElement visible(By locator) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
    }

    protected List<WebElement> allVisible(By locator) {
        return wait.until(ExpectedConditions.visibilityOfAllElementsLocatedBy(locator));
    }

    /**
     * Reads the text of every matching element. React may re-render (replace) the elements while we
     * read them, so a StaleElementReferenceException simply means "look them up again" - the wait
     * re-runs the lookup until it gets a consistent read.
     */
    protected List<String> texts(By locator) {
        return wait.ignoring(StaleElementReferenceException.class).until(d -> {
            List<WebElement> elements = d.findElements(locator);
            if (elements.isEmpty()) return null;
            return elements.stream().map(WebElement::getText).toList();
        });
    }

    protected void click(By locator) {
        wait.until(ExpectedConditions.elementToBeClickable(locator)).click();
    }

    /**
     * Replaces an input's value. Selenium's clear() doesn't fire React's onChange, so we select
     * all + delete with the keyboard, exactly like a user would.
     */
    protected void type(By locator, String text) {
        WebElement input = visible(locator);
        input.click();
        input.sendKeys(Keys.chord(Keys.CONTROL, "a"), Keys.BACK_SPACE);
        if (!input.getAttribute("value").isEmpty()) { // macOS uses CMD+A
            input.sendKeys(Keys.chord(Keys.COMMAND, "a"), Keys.BACK_SPACE);
        }
        input.sendKeys(text);
    }

    /** Date inputs are locale-dependent to type into; set the ISO value the way React expects. */
    protected void setDate(By locator, String isoDate) {
        WebElement input = visible(locator);
        ((JavascriptExecutor) driver).executeScript(
                "const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;"
                        + "setter.call(arguments[0], arguments[1]);"
                        + "arguments[0].dispatchEvent(new Event('input', { bubbles: true }));", input, isoDate);
    }

    protected void selectByVisibleTextContaining(By locator, String partialText) {
        Select select = new Select(visible(locator));
        select.getOptions().stream()
                .filter(o -> o.getText().contains(partialText))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("No option containing '" + partialText + "'"))
                .click();
    }

    protected String text(By locator) {
        return visible(locator).getText().trim();
    }

    protected boolean isPresent(By locator) {
        return !driver.findElements(locator).isEmpty();
    }

    public void waitForPath(String path) {
        wait.until(ExpectedConditions.urlMatches(".*" + java.util.regex.Pattern.quote(path) + "([?#].*)?$"));
    }

    public String currentPath() {
        return java.net.URI.create(driver.getCurrentUrl()).getPath();
    }

    public void signOut() {
        click(By.cssSelector("[data-testid='logout-button']"));
        wait.until(ExpectedConditions.urlContains("/login"));
    }

    /** Parses "$1,234.56" (or "−$5.00") into a number for arithmetic assertions. */
    public static java.math.BigDecimal money(String text) {
        String cleaned = text.replace("−", "-").replaceAll("[^0-9.-]", "");
        return new java.math.BigDecimal(cleaned);
    }
}
