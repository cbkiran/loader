package com.tariff.loader.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * Dual DataSource configuration.
 *
 * PRIMARY  → H2 in-memory  (Spring Batch metadata: BATCH_JOB_INSTANCE etc.)
 * AS400    → IBM DB2/400   (your actual TARICDATA business table)
 *
 * Spring Batch will auto-use the @Primary datasource for its internal tables,
 * while all business writes go through the explicit as400DataSource bean.
 */
@Configuration
public class DataSourceConfig {

    // ── Primary DataSource: H2 for Spring Batch metadata ─────────────────────

    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource")
    public DataSourceProperties batchDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean
    @Primary
    public DataSource batchDataSource() {
        return batchDataSourceProperties()
                .initializeDataSourceBuilder()
                .build();
    }

    // ── AS400 DataSource: IBM DB2/400 for business data ───────────────────────

    @Bean
    @ConfigurationProperties("as400.datasource.hikari")
    public HikariConfig as400HikariConfig(
            @Value("${as400.datasource.url}")              String url,
            @Value("${as400.datasource.driver-class-name}") String driverClass,
            @Value("${as400.datasource.username}")         String username,
            @Value("${as400.datasource.password}")         String password) {

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setDriverClassName(driverClass);
        config.setUsername(username);
        config.setPassword(password);

        // AS400-specific tuning
        config.addDataSourceProperty("translate binary", "true");
        config.addDataSourceProperty("date format",      "iso");
        config.addDataSourceProperty("time format",      "iso");
        config.addDataSourceProperty("naming",           "system");
        config.addDataSourceProperty("errors",           "full");

        // Performance
        config.setAutoCommit(false);           // Batch manages transactions
        config.setReadOnly(false);

        return config;
    }

    @Bean(name = "as400DataSource")
    public DataSource as400DataSource(HikariConfig as400HikariConfig) {
        return new HikariDataSource(as400HikariConfig);
    }

    @Bean(name = "as400JdbcTemplate")
    public JdbcTemplate as400JdbcTemplate(DataSource as400DataSource) {
        JdbcTemplate tmpl = new JdbcTemplate(as400DataSource);
        tmpl.setFetchSize(5000);   // Tune fetch size for AS400
        return tmpl;
    }
}
