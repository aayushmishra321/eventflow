package com.eventflow.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.DispatcherType;
import java.time.Clock;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class SecurityConfig {
    @Bean
    @Order(1)
    @Profile("secure")
    SecurityFilterChain prometheusScrape(HttpSecurity http, @Value("${EVENTFLOW_METRICS_TOKEN:}") String token)
            throws Exception {
        if (!token.isBlank() && token.length() < 32) {
            throw new IllegalArgumentException("EVENTFLOW_METRICS_TOKEN must have at least 32 characters");
        }
        byte[] expected = ("Bearer " + token).getBytes(StandardCharsets.UTF_8);
        return http.securityMatcher("/actuator/prometheus")
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(rules -> rules.anyRequest().access((auth, context) -> {
                    String header = context.getRequest().getHeader("Authorization");
                    return new AuthorizationDecision(!token.isBlank() && header != null
                            && MessageDigest.isEqual(expected, header.getBytes(StandardCharsets.UTF_8)));
                })).build();
    }

    @Bean
    @Profile("!secure")
    SecurityFilterChain localDemo(HttpSecurity http) throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll()).build();
    }

    @Bean
    @Profile("secure")
    SecurityFilterChain secured(HttpSecurity http, Clock clock,
            @Value("${eventflow.auth.api-requests-per-minute:600}") int requests,
            @Value("${eventflow.auth.auth-requests-per-minute:30}") int authRequests) throws Exception {
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        var authentication = new JwtAuthenticationConverter();
        authentication.setJwtGrantedAuthoritiesConverter(roles);
        return http.csrf(csrf -> csrf.disable()).cors(Customizer.withDefaults())
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new ApiRateLimitFilter(clock, requests, authRequests), BearerTokenAuthenticationFilter.class)
                .authorizeHttpRequests(rules -> rules
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/", "/index.html", "/dashboard/**", "/actuator/health", "/ws/messages",
                                "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login",
                                "/api/auth/refresh", "/api/auth/logout").permitAll()
                        .requestMatchers("/api/deliveries/**", "/api/publishers", "/api/system", "/actuator/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/subscribers").hasRole("ADMIN")
                        .requestMatchers("/api/auth/socket-ticket", "/api/subscribers/**",
                                "/api/topics/*/subscriptions/**", "/api/messages/**").hasAnyRole("ADMIN", "SUBSCRIBER")
                        .requestMatchers(HttpMethod.POST, "/api/topics", "/api/topics/*/messages").hasAnyRole("ADMIN", "PUBLISHER")
                        .requestMatchers(HttpMethod.DELETE, "/api/topics/*").hasAnyRole("ADMIN", "PUBLISHER")
                        .requestMatchers(HttpMethod.GET, "/api/topics").authenticated()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resource -> resource.jwt(token -> token.jwtAuthenticationConverter(authentication)))
                .build();
    }

    @Bean
    @Profile("secure")
    SecretKey jwtKey(@Value("${EVENTFLOW_JWT_SECRET}") String base64) {
        byte[] key = Base64.getDecoder().decode(base64);
        if (key.length < 32) {
            throw new IllegalArgumentException("EVENTFLOW_JWT_SECRET must contain at least 32 random bytes encoded as Base64");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    @Profile("secure")
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    @Profile("secure")
    JwtDecoder jwtDecoder(SecretKey key, Clock clock, @Value("${eventflow.auth.issuer:eventflow}") String issuer) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        var timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamps, new JwtIssuerValidator(issuer),
                new JwtClaimValidator<Instant>("exp", Objects::nonNull),
                new JwtClaimValidator<List<String>>("aud", audience -> audience != null && audience.contains("eventflow-api"))));
        return decoder;
    }

    @Bean
    @Profile("secure")
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    @Profile("secure")
    CorsConfigurationSource corsConfigurationSource(@Value("${eventflow.auth.allowed-origins:}") String origins) {
        var config = new CorsConfiguration();
        List<String> allowed = Arrays.stream(origins.split(",")).map(String::trim).filter(origin -> !origin.isEmpty()).toList();
        if (allowed.stream().anyMatch(origin -> origin.contains("*"))) {
            throw new IllegalArgumentException("Configure explicit CORS origins");
        }
        config.setAllowedOrigins(allowed);
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowCredentials(false);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    @Profile("secure")
    ApplicationRunner adminBootstrap(AuthService auth, @Value("${EVENTFLOW_ADMIN_EMAIL:}") String email,
            @Value("${EVENTFLOW_ADMIN_PASSWORD:}") String password) {
        return arguments -> {
            if (email.isBlank() != password.isBlank()) {
                throw new IllegalArgumentException("Configure both EVENTFLOW_ADMIN_EMAIL and EVENTFLOW_ADMIN_PASSWORD");
            }
            if (!email.isBlank()) {
                auth.bootstrapAdmin(email, password);
            }
        };
    }
}
