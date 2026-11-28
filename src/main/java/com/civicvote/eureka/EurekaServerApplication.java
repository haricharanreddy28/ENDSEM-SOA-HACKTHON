package com.civicvote.eureka;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayClassPathWarningAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayMetricsAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayNoLoadBalancerClientAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayReactiveLoadBalancerClientAutoConfiguration;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

/**
 * Service registry for all CivicVote microservices.
 * DataSource/JPA auto-configuration is excluded since the Eureka
 * profile does not configure a database connection. Gateway
 * auto-configuration is excluded because Spring Cloud Gateway's
 * classpath check unconditionally fails startup when Spring MVC
 * (spring-boot-starter-web) is present on the classpath, which it
 * always is here since this module shares one classpath across all
 * six services; the remaining gateway auto-configurations are excluded
 * because they depend on beans that only GatewayAutoConfiguration
 * provides.
 */
@SpringBootApplication(
        scanBasePackages = "com.civicvote.eureka",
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
@EnableEurekaServer
public class EurekaServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(EurekaServerApplication.class, args);
    }
}
