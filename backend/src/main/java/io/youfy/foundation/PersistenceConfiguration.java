package io.youfy.foundation;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;

@Configuration(proxyBeanMethods = false)
class PersistenceConfiguration {
    @Bean
    DataArea dataArea(@Value("${youfy.data-dir}") String root) throws IOException {
        return new DataArea(Path.of(root));
    }

    @Bean
    HikariDataSource dataSource(DataArea area) throws SQLException {
        var sqlite = new SQLiteConfig();
        sqlite.setJournalMode(SQLiteConfig.JournalMode.WAL);
        sqlite.setSynchronous(SQLiteConfig.SynchronousMode.FULL);
        sqlite.enforceForeignKeys(true);
        sqlite.setBusyTimeout(5_000);
        var driver = new SQLiteDataSource(sqlite) {
            @Override public org.sqlite.SQLiteConnection getConnection(String user, String password) throws SQLException {
                var connection = super.getConnection(user, password);
                try {
                    org.sqlite.Function.create(connection, "youfy_casefold", new org.sqlite.Function() {
                        @Override protected void xFunc() throws SQLException {
                            result(value_text(0).toLowerCase(java.util.Locale.ROOT));
                        }
                    }, 1, org.sqlite.Function.FLAG_DETERMINISTIC);
                    return connection;
                } catch (SQLException error) {
                    connection.close();
                    throw error;
                }
            }
        };
        driver.setUrl("jdbc:sqlite:" + area.database());
        var pool = new HikariConfig();
        pool.setDataSource(driver);
        pool.setMaximumPoolSize(4);
        pool.setMinimumIdle(1);
        pool.setConnectionTimeout(5_000);
        var source = new HikariDataSource(pool);
        try (var connection = source.getConnection();
             var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT sqlite_version()")) {
            if (!result.next() || !"3.55.0".equals(result.getString(1))) {
                throw new SQLException("A versão SQLite nativa não corresponde à versão qualificada.");
            }
            return source;
        } catch (SQLException | RuntimeException e) {
            source.close();
            throw e;
        }
    }
}
