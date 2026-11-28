package com.civicvote.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.cloud.config.server.EnableConfigServer;
import org.springframework.cloud.gateway.config.GatewayAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayClassPathWarningAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayMetricsAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayNoLoadBalancerClientAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayReactiveLoadBalancerClientAutoConfiguration;

/**
 * Centralized configuration for every CivicVote service. Serves the files in
 * src/main/resources/config-repo using the "native" (filesystem/classpath)
 * backend: application.properties is shared by all services and
 * {spring.application.name}.properties holds service-specific settings.
 * Placeholders such as ${JWT_SECRET} are resolved by each client, so secrets
 * stay in the environment and never in the repository.
 */
@SpringBootApplication(
        scanBasePackages = "com.civicvote.config",
        exclude = {
                DataSourceAutoConfiguration.class,
                HibernateJpaAutoConfiguration.class,
                GatewayAutoConfiguration.class,
                GatewayClassPathWarningAutoConfiguration.class,
                GatewayMetricsAutoConfiguration.class,
                GatewayReactiveLoadBalancerClientAutoConfiguration.class,
                GatewayNoLoadBalancerClientAutoConfiguration.class
        },
        excludeName = {
                "org.springframework.cloud.gateway.config.GatewayRedisAutoConfiguration",
                "org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration",
                "org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration",
                "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration",
                "org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration"
        }
)
@EnableConfigServer
public class ConfigServerApplication {

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(ConfigServerApplication.class);
        application.setAdditionalProfiles("native");
        application.run(args);
    }
}
