package ca.banklite.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class RegisterPage extends BasePage {

    private static final By SUBMIT = By.cssSelector("[data-testid='register-submit']");

    public RegisterPage(WebDriver driver) {
        super(driver);
    }

    public RegisterPage open() {
        navigate("/register");
        visible(By.id("firstName"));
        return this;
    }

    public void register(String first, String last, String email, String password, String confirm) {
        type(By.id("firstName"), first);
        type(By.id("lastName"), last);
        type(By.id("email"), email);
        type(By.id("password"), password);
        type(By.id("confirm"), confirm);
        click(SUBMIT);
    }

    /** Error text shown under a field, e.g. fieldError("password"). */
    public String fieldError(String fieldId) {
        return text(By.cssSelector("[data-testid='" + fieldId + "-error']"));
    }

    public boolean isFieldMarkedInvalid(String fieldId) {
        return "true".equals(visible(By.id(fieldId)).getAttribute("aria-invalid"));
    }
}
