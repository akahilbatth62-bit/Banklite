package ca.banklite.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

import java.math.BigDecimal;

public class DashboardPage extends BasePage {

    private static final By TOTAL = By.cssSelector("[data-testid='total-balance']");

    public DashboardPage(WebDriver driver) {
        super(driver);
    }

    public DashboardPage open() {
        navigate("/");
        return waitUntilLoaded();
    }

    public DashboardPage waitUntilLoaded() {
        visible(TOTAL);
        return this;
    }

    public String heading() {
        return text(By.tagName("h1"));
    }

    public BigDecimal balance(String accountType) {
        return money(text(By.cssSelector("[data-testid='balance-" + accountType.toLowerCase() + "']")));
    }

    public boolean hasAccount(String accountType) {
        return visible(By.cssSelector("[data-testid='account-card-" + accountType.toLowerCase() + "']")).isDisplayed();
    }

    public AccountDetailsPage openAccount(String accountType) {
        click(By.cssSelector("[data-testid='account-card-" + accountType.toLowerCase() + "'] a"));
        return new AccountDetailsPage(driver).waitUntilLoaded();
    }

    public String signedInUser() {
        return text(By.cssSelector("[data-testid='current-user']"));
    }
}
