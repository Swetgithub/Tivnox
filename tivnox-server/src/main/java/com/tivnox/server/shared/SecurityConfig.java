package com.tivnox.server.shared;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            MustChangePasswordFilter mustChangePasswordFilter,
            @Value("${tivnox.security.require-tls:false}") boolean requireTls) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/refresh",
                                "/api/v1/auth/forgot", "/api/v1/auth/reset", "/api/v1/auth/invite").permitAll()
                        .requestMatchers("/api/v1/platform/**").hasRole("PLATFORM_ADMIN")
                        .requestMatchers("/api/v1/device/pairing/**", "/ws/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/stations", "/api/v1/stations/*").hasAnyRole("OWNER", "STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/v1/stations/*/sessions").hasAnyRole("OWNER", "STAFF")
                        .requestMatchers(HttpMethod.POST, "/api/v1/stations/*/sessions", "/api/v1/stations/*/sessions/current/extend",
                                "/api/v1/stations/*/lock", "/api/v1/stations/*/release")
                                .hasAnyRole("OWNER", "STAFF")
                        .requestMatchers("/api/v1/stations/**").hasRole("OWNER")
                        .requestMatchers("/api/v1/staff/**", "/api/v1/audit/**", "/api/v1/settings/**").hasRole("OWNER")
                        .requestMatchers("/api/v1/auth/2fa/**").hasAnyRole("OWNER", "PLATFORM_ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/auth/profile").hasAnyRole("OWNER", "PLATFORM_ADMIN")
                        .anyRequest().authenticated())
                .addFilterAfter(mustChangePasswordFilter, BearerTokenAuthenticationFilter.class)
                .oauth2ResourceServer(oauth -> oauth
                        .bearerTokenResolver(request -> {
                            String path = request.getRequestURI();
                            if (path.startsWith("/ws/") || path.startsWith("/api/v1/device/pairing/")) {
                                return null;
                            }
                            return new DefaultBearerTokenResolver().resolve(request);
                        })
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint((request, response, exception) ->
                                ApiExceptionHandler.write(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required.")))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) ->
                                ApiExceptionHandler.write(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required."))
                        .accessDeniedHandler((request, response, exception) ->
                                ApiExceptionHandler.write(response, HttpStatus.FORBIDDEN, "FORBIDDEN", "You cannot do that.")))
                .headers(configured -> headers(configured, requireTls));
        if (requireTls) {
            http.requiresChannel(channel -> channel.anyRequest().requiresSecure());
        }
        return http.build();
    }

    private void headers(HeadersConfigurer<HttpSecurity> headers, boolean requireTls) {
        headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                "default-src 'none'; script-src 'self'; style-src 'self'; frame-ancestors 'none'; base-uri 'none'"));
        headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::deny);
        headers.contentTypeOptions(Customizer.withDefaults());
        headers.referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER));
        headers.addHeaderWriter(new StaticHeadersWriter("Permissions-Policy", "camera=(), microphone=(), geolocation=()"));
        if (requireTls) {
            headers.httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000));
        } else {
            headers.httpStrictTransportSecurity(HeadersConfigurer.HstsConfig::disable);
        }
    }

    @Bean
    Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            String role = jwt.getClaimAsString("role");
            if (role == null) {
                return List.of();
            }
            return List.of(new SimpleGrantedAuthority("ROLE_" + role));
        });
        return converter;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${tivnox.cors.allowed-origins}") String allowedOrigins) {
        CorsConfiguration cors = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        if (origins.stream().anyMatch("*"::equals)) {
            throw new IllegalStateException("CORS allowlist must not contain *");
        }
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of(HttpMethod.GET.name(), HttpMethod.POST.name(), HttpMethod.PATCH.name(), HttpMethod.DELETE.name()));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Tivnox-Request", "X-Correlation-Id"));
        cors.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    @SuppressWarnings("unused")
    private static void ignore(IOException exception) {
    }
}
