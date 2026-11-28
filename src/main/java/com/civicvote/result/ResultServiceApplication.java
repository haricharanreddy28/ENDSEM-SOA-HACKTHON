package com.civicvote.result;

import com.civicvote.common.config.ConfigClientLauncher;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import com.civicvote.common.security.ServletSecurityConfig;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import org.springframework.cloud.gateway.config.GatewayAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayClassPathWarningAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayMetricsAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayNoLoadBalancerClientAutoConfiguration;
import org.springframework.cloud.gateway.config.GatewayReactiveLoadBalancerClientAutoConfiguration;

/**
 * Gateway auto-configuration is excluded because Spring Cloud Gateway's
 * classpath check unconditionally fails startup when Spring MVC is
 * present on the classpath, which it always is here since this module
 * shares one classpath across all six services; the remaining gateway
 * auto-configurations are excluded because they depend on beans that
 * only GatewayAutoConfiguration provides.
 */
@SpringBootApplication(
        scanBasePackages = {"com.civicvote.result", "com.civicvote.common"},
        exclude = {
                GatewayAutoConfiguration.class,
                GatewayClassPathWarningAutoConfiguration.class,
                GatewayMetricsAutoConfiguration.class,
                GatewayReactiveLoadBalancerClientAutoConfiguration.class,
                GatewayNoLoadBalancerClientAutoConfiguration.class
        },
        excludeName = {
                "org.springframework.cloud.gateway.config.GatewayRedisAutoConfiguration",
                "org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration"
        }
)
@EnableDiscoveryClient
@Import(ServletSecurityConfig.class)
public class ResultServiceApplication {

    /** Resolves service names (http://election-service, http://voting-service) through Eureka. */
    @Bean
    @LoadBalanced
    public RestTemplate loadBalancedRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(5000);
        return new RestTemplate(factory);
    }


    public static void main(String[] args) {
        ConfigClientLauncher.run(ResultServiceApplication.class, args);
    }
}
