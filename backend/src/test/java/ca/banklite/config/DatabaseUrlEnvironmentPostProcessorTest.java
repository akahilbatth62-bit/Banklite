package ca.banklite.config;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

/** Lives in the same package as the class so it can call the package-private convert(). */
@Tag("unit")
class DatabaseUrlEnvironmentPostProcessorTest {

    @Test
    void convertsRenderStyleUrlToJdbc() {
        var props = DatabaseUrlEnvironmentPostProcessor.convert("postgres://bank:s3cret@db.internal:6543/banklite?sslmode=require");
        assertThat(props).containsEntry("spring.datasource.url", "jdbc:postgresql://db.internal:6543/banklite?sslmode=require")
                .containsEntry("spring.datasource.username", "bank")
                .containsEntry("spring.datasource.password", "s3cret");
    }

    @Test
    void defaultsPortTo5432() {
        assertThat(DatabaseUrlEnvironmentPostProcessor.convert("postgresql://u:p@host/db"))
                .containsEntry("spring.datasource.url", "jdbc:postgresql://host:5432/db");
    }

    @Test
    void ignoresMissingOrJdbcUrls() {
        var env = new MockEnvironment().withProperty("DATABASE_URL", "jdbc:postgresql://x/y");
        new DatabaseUrlEnvironmentPostProcessor().postProcessEnvironment(env, null);
        assertThat(env.getProperty("spring.datasource.url")).isNull();

        var env2 = new MockEnvironment().withProperty("DATABASE_URL", "postgres://u:p@h:1/d");
        new DatabaseUrlEnvironmentPostProcessor().postProcessEnvironment(env2, null);
        assertThat(env2.getProperty("spring.datasource.url")).isEqualTo("jdbc:postgresql://h:1/d");
    }
}
