package com.civicvote.common.config;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Map;

/**
 * Starts a service that loads its configuration from the Config Server.
 * The Config Server library shares this module's classpath and, very early in
 * startup, turns the config client off unless spring.cloud.config.enabled is
 * already true. Default properties are visible at that point (unlike
 * application*.properties), and can still be overridden by any other source.
 */
public final class ConfigClientLauncher {

    private ConfigClientLauncher() {
    }

    public static ConfigurableApplicationContext run(Class<?> applicationClass, String[] args) {
        SpringApplication application = new SpringApplication(applicationClass);
        application.setDefaultProperties(Map.of("spring.cloud.config.enabled", "true"));
        return application.run(args);
    }
}
