package ca.banklite.e2e.pages;

import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;

public class LoginPage extends BasePage {

    private static final By EMAIL = By.id("email");
    private static final By PASSWORD = By.id("password");
    private static final By SUBMIT = By.cssSelector("[data-testid='login-submit']");
    private static final By ERROR = By.cssSelector("[data-testid='login-error']");
    private static final By LOGGED_OUT = By.cssSelector("[data-testid='logged-out-message']");

    public LoginPage(WebDriver driver) {
        super(driver);
    }

    public LoginPage open() {
        navigate("/login");
        visible(EMAIL);
        return this;
    }

    public void signIn(String email, String password) {
        type(EMAIL, email);
        type(PASSWORD, password);
        click(SUBMIT);
    }

    public String errorMessage() {
        return text(ERROR);
    }

    public boolean showsSignedOutMessage() {
        return visible(LOGGED_OUT).isDisplayed();
    }
}
