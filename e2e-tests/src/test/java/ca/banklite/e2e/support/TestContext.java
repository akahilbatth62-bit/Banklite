package ca.banklite.e2e.support;

import org.openqa.selenium.WebDriver;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-scenario shared state. PicoContainer creates ONE instance per scenario and injects it into
 * every step class's constructor, so steps in different classes can share the browser and data
 * without static variables (which would break parallel runs).
 */
public class TestContext {

    private WebDriver driver;
    private final Map<String, Object> data = new HashMap<>();
    private ApiClient.Customer customer;

    public WebDriver driver() {
        if (driver == null) {
            throw new IllegalStateException("Browser not started - is the Hooks class on the glue path?");
        }
        return driver;
    }

    public void setDriver(WebDriver driver) { this.driver = driver; }
    public boolean hasDriver() { return driver != null; }

    public ApiClient.Customer customer() { return customer; }
    public void setCustomer(ApiClient.Customer customer) { this.customer = customer; }

    public void put(String key, Object value) { data.put(key, value); }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) { return (T) data.get(key); }
}
