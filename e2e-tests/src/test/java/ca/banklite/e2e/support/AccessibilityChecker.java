package ca.banklite.e2e.support;

import com.deque.html.axecore.results.Results;
import com.deque.html.axecore.results.Rule;
import com.deque.html.axecore.selenium.AxeBuilder;
import org.openqa.selenium.WebDriver;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Runs axe-core inside the browser on the current page and returns violations of WCAG 2.1 A/AA
 * rules. We fail on "serious" and "critical" impact (a common, pragmatic team policy) and report
 * the rest.
 */
public final class AccessibilityChecker {

    private AccessibilityChecker() {
    }

    public static Results analyze(WebDriver driver) {
        return new AxeBuilder()
                .withTags(List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa"))
                .analyze(driver);
    }

    public static List<Rule> blocking(Results results) {
        return results.getViolations().stream()
                .filter(v -> "serious".equals(v.getImpact()) || "critical".equals(v.getImpact()))
                .toList();
    }

    public static String describe(List<Rule> violations) {
        return violations.stream()
                .map(v -> "- [" + v.getImpact() + "] " + v.getId() + ": " + v.getHelp() + " (" + v.getNodes().size() + " element(s))\n  "
                        + v.getNodes().stream().map(n -> String.valueOf(n.getTarget())).limit(3).collect(Collectors.joining(", ")))
                .collect(Collectors.joining("\n"));
    }
}
