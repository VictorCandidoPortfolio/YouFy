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
        var driver = new SQLiteDataSource(sqlite);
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
