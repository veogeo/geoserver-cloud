/* Copyright 2026 VeoGeo. GPL 2.0. */
package org.veogeo.geoservercloud.session;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.Statement;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.session.jdbc.config.annotation.SpringSessionDataSource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.session.jdbc.config.annotation.web.http.EnableJdbcHttpSession;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;

/** Persist browser sessions across independently scaled gateway and WebUI instances. */
@AutoConfiguration
@ConditionalOnProperty(name = "noxt.session.enabled", havingValue = "true")
@EnableJdbcHttpSession(tableName = "pgconfig.noxt_http_session")
public class SharedSessionConfiguration {

    @Bean(destroyMethod = "close")
    @SpringSessionDataSource
    HikariDataSource noxtSessionDataSource(Environment env) throws Exception {
        HikariDataSource ds = new HikariDataSource();
        ds.setJdbcUrl("jdbc:postgresql://" + env.getRequiredProperty("PGCONFIG_HOST") + ":"
                + env.getProperty("PGCONFIG_PORT", "5432") + "/"
                + env.getProperty("PGCONFIG_DATABASE", "geoserver"));
        ds.setUsername(env.getRequiredProperty("PGCONFIG_USERNAME"));
        ds.setPassword(env.getRequiredProperty("PGCONFIG_PASSWORD"));
        ds.setMaximumPoolSize(2);
        ds.setMinimumIdle(0);
        // Serialize first-time schema creation across cold starts.
        try (Connection connection = ds.getConnection(); Statement sql = connection.createStatement()) {
            connection.setAutoCommit(false);
            sql.execute("SELECT pg_advisory_xact_lock(741936251)");
            sql.execute("CREATE TABLE IF NOT EXISTS pgconfig.noxt_http_session ("
                    + "PRIMARY_ID CHAR(36) PRIMARY KEY, SESSION_ID CHAR(36) NOT NULL UNIQUE, "
                    + "CREATION_TIME BIGINT NOT NULL, LAST_ACCESS_TIME BIGINT NOT NULL, "
                    + "MAX_INACTIVE_INTERVAL INTEGER NOT NULL, EXPIRY_TIME BIGINT NOT NULL, "
                    + "PRINCIPAL_NAME VARCHAR(100))");
            sql.execute("CREATE INDEX IF NOT EXISTS noxt_session_expiry_idx ON pgconfig.noxt_http_session (EXPIRY_TIME)");
            sql.execute("CREATE INDEX IF NOT EXISTS noxt_session_principal_idx ON pgconfig.noxt_http_session (PRINCIPAL_NAME)");
            sql.execute("CREATE TABLE IF NOT EXISTS pgconfig.noxt_http_session_attributes ("
                    + "SESSION_PRIMARY_ID CHAR(36) NOT NULL REFERENCES pgconfig.noxt_http_session(PRIMARY_ID) ON DELETE CASCADE, "
                    + "ATTRIBUTE_NAME VARCHAR(200) NOT NULL, ATTRIBUTE_BYTES BYTEA NOT NULL, "
                    + "PRIMARY KEY (SESSION_PRIMARY_ID, ATTRIBUTE_NAME))");
            connection.commit();
        } catch (Exception e) {
            ds.close();
            throw e;
        }
        return ds;
    }

    @Bean("springSessionTransactionOperations")
    TransactionOperations noxtSessionTransactions(
            @Qualifier("noxtSessionDataSource") DataSource dataSource) {
        TransactionTemplate transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return transaction;
    }

    @Bean
    CookieSerializer noxtSessionCookieSerializer(Environment env) {
        DefaultCookieSerializer cookie = new DefaultCookieSerializer();
        cookie.setCookieName(env.getProperty("noxt.session.cookie-name", "NOXT_SESSION"));
        cookie.setCookiePath("/");
        cookie.setUseHttpOnlyCookie(true);
        cookie.setUseSecureCookie(env.getProperty("noxt.session.secure", Boolean.class, true));
        cookie.setSameSite("Lax");
        return cookie;
    }
}
