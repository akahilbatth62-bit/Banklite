package ca.banklite.integration;

import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Integration tests run against a REAL PostgreSQL 16 started in Docker by Testcontainers - the
 * same database engine as production. H2 is great for speed, but only the real database proves
 * that row locks (SELECT ... FOR UPDATE), CHECK constraints and our Flyway SQL behave correctly.
 *
 * <p>{@code disabledWithoutDocker = true}: on a machine without Docker these tests are SKIPPED
 * (reported as skipped, not failed). See README "Integration tests without Docker".
 *
 * <p>{@code @ServiceConnection} makes Spring Boot point the DataSource at the container automatically.
 *
 * <p>"Singleton container" pattern: started once in a static block and shared by every test class.
 * We deliberately do NOT use {@code @Container}, which would stop the database after the first test
 * class while Spring's cached application context still points at it (connection refused).
 * Testcontainers' Ryuk sidecar removes the container when the JVM exits.
 */
@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "banklite.seed.enabled=false")
@ActiveProfiles("postgres")
public abstract class PostgresIntegrationTestBase {

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        if (DockerClientFactory.instance().isDockerAvailable()) {
            POSTGRES.start();
        }
    }
}
