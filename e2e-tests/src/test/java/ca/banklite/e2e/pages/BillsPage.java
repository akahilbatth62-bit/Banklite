package ca.banklite.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;

import java.util.List;

public class BillsPage extends BasePage {

    private static final By SUCCESS = By.cssSelector("[data-testid='bills-success']");

    public BillsPage(WebDriver driver) {
        super(driver);
    }

    public BillsPage open() {
        navigate("/bills");
        visible(By.cssSelector("[data-testid='bill-payments-table']"));
        return this;
    }

    public void addPayee(String name, String accountNumber) {
        type(By.id("payee-name"), name);
        type(By.id("payee-number"), accountNumber);
        click(By.cssSelector("[data-testid='add-payee-submit']"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector("[data-testid='payee-list']"), name));
    }

    public void payBill(String payeeName, String amount, String isoDate) {
        selectByVisibleTextContaining(By.id("bill-payee"), payeeName);
        type(By.id("bill-amount"), amount);
        if (isoDate != null) setDate(By.id("bill-date"), isoDate);
        click(By.cssSelector("[data-testid='pay-bill-submit']"));
    }

    /** Waits until the success banner shows the expected text (it may still show an older message). */
    public String successMessageContaining(String expected) {
        wait.until(ExpectedConditions.textToBePresentInElementLocated(SUCCESS, expected));
        return text(SUCCESS);
    }

    public String errorMessage() {
        return text(By.cssSelector("[data-testid='pay-bill-error']"));
    }

    /** Status badge of the first (newest) payment row for a payee. */
    public String statusOfLatestPaymentTo(String payeeName) {
        List<WebElement> rows = allVisible(By.cssSelector("[data-testid='bill-payment-row']"));
        return rows.stream().filter(r -> r.getText().contains(payeeName)).findFirst()
                .map(r -> r.findElement(By.cssSelector("[data-testid='bill-status']")).getText())
                .orElseThrow(() -> new AssertionError("No payment row for " + payeeName));
    }
}
