package ca.banklite.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;

import java.util.List;

public class AdminPage extends BasePage {

    public AdminPage(WebDriver driver) {
        super(driver);
    }

    public AdminPage open() {
        navigate("/admin");
        return waitUntilLoaded();
    }

    public AdminPage waitUntilLoaded() {
        visible(By.cssSelector("[data-testid='customers-table']"));
        return this;
    }

    private static String xpathFor(String customerEmail, String accountType) {
        // Each account row carries the customer's email; the account type is in the row text.
        return "//tr[@data-customer='" + customerEmail + "'][.//td[contains(., '"
                + (accountType.equalsIgnoreCase("savings") ? "Savings" : "Chequing") + "')]]";
    }

    private By rowFor(String customerEmail, String accountType) {
        return By.xpath(xpathFor(customerEmail, accountType));
    }

    public void freeze(String customerEmail, String accountType) {
        WebElement row = visible(rowFor(customerEmail, accountType));
        row.findElement(By.cssSelector("[data-testid='freeze-button']")).click();
        waitForStatus(customerEmail, accountType, "FROZEN");
    }

    public void unfreeze(String customerEmail, String accountType) {
        WebElement row = visible(rowFor(customerEmail, accountType));
        row.findElement(By.cssSelector("[data-testid='unfreeze-button']")).click();
        waitForStatus(customerEmail, accountType, "ACTIVE");
    }

    public String status(String customerEmail, String accountType) {
        return texts(By.xpath(xpathFor(customerEmail, accountType) + "//*[@data-testid='account-status']")).get(0);
    }

    private void waitForStatus(String email, String type, String status) {
        wait.until(d -> status.equals(status(email, type)));
    }

    public List<String> customerEmails() {
        return allVisible(By.cssSelector("tr[data-customer]")).stream().map(r -> r.getAttribute("data-customer")).distinct().toList();
    }

    public void filterAudit(String action) {
        new Select(visible(By.id("audit-action"))).selectByValue(action);
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector("[data-testid='audit-table'] tbody"), action));
    }

    public List<String> auditRowsText() {
        return texts(By.cssSelector("[data-testid='audit-row']"));
    }
}
