package com.civicvote.common.security;

import com.civicvote.common.web.GlobalExceptionHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * Spring Security configuration shared by the Auth, Election, Voting and Result
 * services: stateless JWT authentication, role-based URL rules (plus
 * {@code @PreAuthorize} on controller methods), CORS, and JSON 401/403 bodies.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ServletSecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, @Value("${jwt.secret}") String secret,
                                                   ObjectMapper objectMapper) throws Exception {
        http
                .csrf().disable()
                .cors().and()
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS).and()
                .formLogin().disable()
                .httpBasic().disable()
                .logout().disable()
                .exceptionHandling()
                .authenticationEntryPoint((request, response, e) ->
                        writeError(objectMapper, request, response, HttpStatus.UNAUTHORIZED, "Unauthorized"))
                .accessDeniedHandler((request, response, e) ->
                        writeError(objectMapper, request, response, HttpStatus.FORBIDDEN, "administrator role required"))
                .and()
                .authorizeHttpRequests(auth -> auth
                        // Public endpoints
                        .antMatchers(HttpMethod.POST, "/auth/login").permitAll()
                        .antMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .antMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Auth Service: account management is admin-only
                        .antMatchers("/auth/voters", "/auth/voters/**", "/auth/admins").hasRole("ADMIN")
                        // Election Service: reads for everyone, changes for admins
                        .antMatchers(HttpMethod.POST, "/elections", "/elections/**").hasRole("ADMIN")
                        .antMatchers(HttpMethod.PUT, "/elections/**").hasRole("ADMIN")
                        .antMatchers(HttpMethod.DELETE, "/elections/**").hasRole("ADMIN")
                        // Voting Service: only voters vote; election-wide vote data is admin-only
                        .antMatchers(HttpMethod.POST, "/votes").hasRole("VOTER")
                        .antMatchers(HttpMethod.GET, "/votes/election/**").hasRole("ADMIN")
                        // Result Service: publishing and corrections are admin-only
                        .antMatchers(HttpMethod.POST, "/results", "/results/**").hasRole("ADMIN")
                        .antMatchers(HttpMethod.PUT, "/results/**").hasRole("ADMIN")
                        .antMatchers(HttpMethod.DELETE, "/results/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .addFilterBefore(new JwtTokenFilter(secret), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins:http://localhost:3000,http://localhost:4200,http://localhost:5173,https://hackthon-mu-tan.vercel.app}")
            String allowedOrigins) {
        return corsSource(allowedOrigins);
    }

    /** Browser front-ends allowed to call the API; shared with the gateway's reactive config. */
    public static CorsConfiguration corsConfiguration(String allowedOrigins) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(Arrays.stream(allowedOrigins.split(",")).map(String::trim)
                .filter(origin -> !origin.isEmpty()).toList());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setExposedHeaders(List.of("Location"));
        cors.setMaxAge(3600L);
        return cors;
    }

    private static CorsConfigurationSource corsSource(String allowedOrigins) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfiguration(allowedOrigins));
        return source;
    }

    private static void writeError(ObjectMapper objectMapper, HttpServletRequest request, HttpServletResponse response,
                                   HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(),
                GlobalExceptionHandler.body(status, message, request.getRequestURI()));
    }
}
