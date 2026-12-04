package ca.banklite.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;

import java.math.BigDecimal;
import java.util.List;

public class AccountDetailsPage extends BasePage {

    private static final By BALANCE = By.cssSelector("[data-testid='account-balance']");
    private static final By ROWS = By.cssSelector("[data-testid='transaction-row']");
    private static final By PAGE = By.cssSelector("[data-testid='page-indicator']");
    private static final By COUNT = By.cssSelector("[data-testid='result-count']");

    public AccountDetailsPage(WebDriver driver) {
        super(driver);
    }

    public AccountDetailsPage waitUntilLoaded() {
        visible(BALANCE);
        visible(PAGE);
        return this;
    }

    public BigDecimal balance() {
        return money(text(BALANCE));
    }

    public boolean isFrozen() {
        return isPresent(By.cssSelector("[data-testid='frozen-badge']"));
    }

    public void filterByType(String typeLabel) {
        new Select(visible(By.id("filter-type"))).selectByVisibleText(typeLabel);
    }

    public void filterByAmount(String min, String max) {
        if (min != null) type(By.id("filter-min"), min);
        if (max != null) type(By.id("filter-max"), max);
    }

    public void filterByDates(String fromIso, String toIso) {
        setDate(By.id("filter-from"), fromIso);
        setDate(By.id("filter-to"), toIso);
    }

    /** Applies filters and waits until the table has re-rendered with the new results. */
    public void apply() {
        String before = text(COUNT);
        WebElement oldTable = visible(By.cssSelector("[data-testid='transactions-table']"));
        click(By.cssSelector("[data-testid='apply-filters']"));
        wait.until(ExpectedConditions.or(
                ExpectedConditions.stalenessOf(oldTable),
                ExpectedConditions.not(ExpectedConditions.textToBe(COUNT, before))));
        visible(PAGE);
    }

    public int resultCount() {
        return Integer.parseInt(text(COUNT).split(" ")[0]);
    }

    public List<String> visibleTypes() {
        if (driver.findElements(ROWS).isEmpty()) return List.of();
        return texts(By.cssSelector("[data-testid='transaction-row'] [data-testid='transaction-type']"));
    }

    public List<BigDecimal> visibleAmounts() {
        if (driver.findElements(ROWS).isEmpty()) return List.of();
        return texts(By.cssSelector("[data-testid='transaction-row'] [data-testid='transaction-amount']"))
                .stream().map(t -> money(t).abs()).toList();
    }

    public int visibleRowCount() {
        return driver.findElements(ROWS).size();
    }

    public String pageIndicator() {
        return text(PAGE);
    }

    public void nextPage() {
        String before = pageIndicator();
        click(By.cssSelector("[data-testid='next-page']"));
        wait.until(ExpectedConditions.not(ExpectedConditions.textToBe(PAGE, before)));
    }

    public boolean isPreviousEnabled() {
        return visible(By.cssSelector("[data-testid='prev-page']")).isEnabled();
    }
}
