package com.civicvote.gateway;

import com.civicvote.common.config.ConfigClientLauncher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.gateway.config.GatewayClassPathWarningAutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Central entry point that routes /auth, /elections, /votes and /results
 * to their respective load-balanced services via Eureka discovery.
 * Routes come from the Config Server (config-repo/api-gateway.properties).
 * DataSource/JPA auto-configuration is excluded since the Gateway
 * profile does not configure a database connection. The gateway
 * classpath-warning check is excluded because it unconditionally fails
 * startup when Spring MVC is present on the classpath, which it always
 * is here since this module shares one classpath across all
 * services; the real gateway routing auto-configuration stays enabled.
 */
@SpringBootApplication(scanBasePackages = "com.civicvote.gateway", exclude = {
        DataSourceAutoConfiguration.class,
        HibernateJpaAutoConfiguration.class,
        GatewayClassPathWarningAutoConfiguration.class
}, excludeName = "org.springframework.boot.autoconfigure.security.reactive.ReactiveUserDetailsServiceAutoConfiguration")
@EnableDiscoveryClient
public class ApiGatewayApplication {

    @Bean
    public JwtAuthenticationFilter jwtGatewayFilter(@Value("${jwt.secret}") String secret) {
        return new JwtAuthenticationFilter(secret);
    }

    public static void main(String[] args) {
        ConfigClientLauncher.run(ApiGatewayApplication.class, args);
    }
}
