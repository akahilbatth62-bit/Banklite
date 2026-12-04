package ca.banklite.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class MoveMoneyPage extends BasePage {

    public MoveMoneyPage(WebDriver driver) {
        super(driver);
    }

    public MoveMoneyPage open(String tab) {
        navigate("/move-money?tab=" + tab);
        visible(By.cssSelector("[data-testid='tab-" + tab + "'][aria-selected='true']"));
        return this;
    }

    // ----- transfer -----
    public void transferBetweenOwnAccounts(String fromType, String toType, String amount) {
        click(By.cssSelector("[data-testid='mode-own']"));
        selectByVisibleTextContaining(By.id("from-account"), label(fromType));
        selectByVisibleTextContaining(By.id("to-account"), label(toType));
        type(By.id("amount"), amount);
        click(By.cssSelector("[data-testid='transfer-submit']"));
    }

    public void transferToCustomer(String email, String amount, String message) {
        click(By.cssSelector("[data-testid='mode-other']"));
        selectByVisibleTextContaining(By.id("from-account"), "Chequing");
        type(By.id("recipient-email"), email);
        type(By.id("amount"), amount);
        if (message != null) type(By.id("description"), message);
        click(By.cssSelector("[data-testid='transfer-submit']"));
    }

    public String transferSuccess() {
        return text(By.cssSelector("[data-testid='transfer-success']"));
    }

    public String transferError() {
        return text(By.cssSelector("[data-testid='transfer-error']"));
    }

    public String amountFieldError() {
        return text(By.cssSelector("[data-testid='amount-error'], [data-testid='cash-amount-error']"));
    }

    public String remainingDailyLimit() {
        click(By.cssSelector("[data-testid='mode-other']"));
        return text(By.cssSelector("[data-testid='remaining-limit']"));
    }

    // ----- deposit / withdraw -----
    public void deposit(String accountType, String amount) {
        cash("deposit", accountType, amount);
    }

    public void withdraw(String accountType, String amount) {
        cash("withdraw", accountType, amount);
    }

    private void cash(String kind, String accountType, String amount) {
        selectByVisibleTextContaining(By.id("cash-account"), label(accountType));
        type(By.id("cash-amount"), amount);
        click(By.cssSelector("[data-testid='" + kind + "-submit']"));
    }

    public String cashResult(String kind, String outcome) {
        return text(By.cssSelector("[data-testid='" + kind + "-" + outcome + "']"));
    }

    private static String label(String type) {
        return type.equalsIgnoreCase("savings") ? "Savings" : "Chequing";
    }
}
