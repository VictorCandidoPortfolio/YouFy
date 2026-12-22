package io.youfy.foundation;

import io.youfy.YouFyApplication;
import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import javax.sql.DataSource;
import java.nio.file.Path;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class PersistenceTest {
    @TempDir Path folder;

    @Test
    void migratesAndConfiguresEveryConnectionAndRejectsASecondOwner() throws Exception {
        try (var context = start()) {
            var source = context.getBean(DataSource.class);
            var factory = context.getBean(EntityManagerFactory.class)
                .unwrap(org.hibernate.engine.spi.SessionFactoryImplementor.class);
            assertEquals("SQLiteDialect", factory.getJdbcServices().getDialect().getClass().getSimpleName());
            assertEquals("2", context.getBean(Flyway.class).info().current().getVersion().toString());
            try (var first = source.getConnection(); var second = source.getConnection()) {
                assertEquals("3.55.0", value(first, "SELECT sqlite_version()"));
                assertEquals("wal", value(first, "PRAGMA journal_mode"));
                assertEquals("2", value(first, "PRAGMA synchronous"));
                assertEquals("5000", value(first, "PRAGMA busy_timeout"));
                assertEquals("1", value(first, "PRAGMA foreign_keys"));
                assertEquals("1", value(second, "PRAGMA foreign_keys"));
                first.createStatement().execute("CREATE TABLE parent (id INTEGER PRIMARY KEY)");
                first.createStatement().execute("CREATE TABLE child (parent_id INTEGER REFERENCES parent(id))");
                assertThrows(SQLException.class, () -> second.createStatement().execute("INSERT INTO child VALUES (2)"));
            }
            assertThrows(Exception.class, this::start);
            var writes = context.getBean(DatabaseWrites.class);
            var firstInside = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var secondInside = new CountDownLatch(1);
            try (var workers = Executors.newFixedThreadPool(2)) {
                var first = workers.submit(() -> writes.inTransaction(() -> {
                    firstInside.countDown();
                    try {
                        if (!release.await(3, TimeUnit.SECONDS)) throw new IllegalStateException("Test writer timed out");
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(e);
                    }
                    return 1;
                }));
                assertTrue(firstInside.await(3, TimeUnit.SECONDS));
                var second = workers.submit(() -> writes.inTransaction(() -> {
                    secondInside.countDown();
                    return 2;
                }));
                try {
                    assertFalse(secondInside.await(150, TimeUnit.MILLISECONDS));
                } finally {
                    release.countDown();
                }
                assertEquals(1, first.get(3, TimeUnit.SECONDS));
                assertEquals(2, second.get(3, TimeUnit.SECONDS));
            }
        }
        try (var restarted = start()) {
            var flyway = Flyway.configure().dataSource(restarted.getBean(DataSource.class))
                .locations("classpath:db/migration", "classpath:db/upgrade-fixture").load();
            assertEquals(1, flyway.migrate().migrationsExecuted);
            assertTrue(flyway.validateWithResult().validationSuccessful);
            assertEquals("3", flyway.info().current().getVersion().toString());
        }
        assertFalse(Files.exists(folder.resolve("inherited-development")));
    }

    private org.springframework.context.ConfigurableApplicationContext start() {
        var environment = new StandardEnvironment();
        Path inheritedDevelopment = folder.resolve("inherited-development");
        environment.getPropertySources().replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
            new SystemEnvironmentPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                Map.of("YOUFY_DATA_DIR", inheritedDevelopment.toString())));
        assertEquals(inheritedDevelopment.toString(), environment.getProperty("youfy.data-dir"));
        return new SpringApplicationBuilder(YouFyApplication.class).web(WebApplicationType.NONE)
            .environment(environment).run("--youfy.data-dir=" + folder);
    }

    private String value(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement(); var rows = statement.executeQuery(sql)) {
            assertTrue(rows.next());
            return rows.getString(1);
        }
    }
}
