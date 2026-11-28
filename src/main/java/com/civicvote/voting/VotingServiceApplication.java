package com.civicvote.voting;

import com.civicvote.common.config.ConfigClientLauncher;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurerSupport;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import com.civicvote.common.security.ServletSecurityConfig;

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
 *
 * Cache failures (for example Redis being down) are logged and skipped so the
 * service falls back to reading PostgreSQL instead of failing the request.
 */
@SpringBootApplication(
        scanBasePackages = {"com.civicvote.voting", "com.civicvote.common"},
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
@EnableCaching
public class VotingServiceApplication extends CachingConfigurerSupport {

    private static final Logger log = LoggerFactory.getLogger(VotingServiceApplication.class);

    /** Resolves lb://-style service names (e.g. http://election-service) through Eureka. */
    @Bean
    @LoadBalanced
    public RestTemplate loadBalancedRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(5000);
        return new RestTemplate(factory);
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache read failed for {}::{}, falling back to the database", cache.getName(), key, e);
            }

            @Override
            public void handleCachePutError(RuntimeException e, Cache cache, Object key, Object value) {
                log.warn("Cache write failed for {}::{}", cache.getName(), key, e);
            }

            @Override
            public void handleCacheEvictError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache eviction failed for {}::{}", cache.getName(), key, e);
            }

            @Override
            public void handleCacheClearError(RuntimeException e, Cache cache) {
                log.warn("Cache clear failed for {}", cache.getName(), e);
            }
        };
    }


    public static void main(String[] args) {
        ConfigClientLauncher.run(VotingServiceApplication.class, args);
    }
}
