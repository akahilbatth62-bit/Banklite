package ca.banklite;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point. {@code @SpringBootApplication} turns on component scanning (finds every
 * {@code @Service}, {@code @RestController}...) and auto-configuration (sets up Tomcat, JPA,
 * Jackson... based on what is on the classpath). Think of it as {@code app.listen()} in Express
 * plus a dependency-injection container that wires everything for you.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class BankliteApplication {
    public static void main(String[] args) {
        SpringApplication.run(BankliteApplication.class, args);
    }
}
