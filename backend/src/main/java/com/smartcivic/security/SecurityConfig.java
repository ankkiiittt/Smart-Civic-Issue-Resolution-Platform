package com.smartcivic.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final KeycloakJwtAuthenticationConverter keycloakJwtAuthenticationConverter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final List<String> allowedOrigins;

    public SecurityConfig(
            KeycloakJwtAuthenticationConverter keycloakJwtAuthenticationConverter,
            JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
            @Value("${app.cors.allowed-origins:http://localhost:3000,http://localhost:5173,https://smart-civic-issue-resolution.netlify.app}") String allowedOriginsRaw) {
        this.keycloakJwtAuthenticationConverter = keycloakJwtAuthenticationConverter;
        this.jwtAuthenticationEntryPoint = jwtAuthenticationEntryPoint;
        this.allowedOrigins = Arrays.stream(allowedOriginsRaw.split(","))
                .map(String::trim)
                .map(s -> s.replaceAll("/+$", ""))
                .filter(s -> !s.isEmpty())
                .toList();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .exceptionHandling(exception -> exception.authenticationEntryPoint(jwtAuthenticationEntryPoint))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Public documentation, healthcheck, static uploaded photos, and WS handshake
                .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/ws/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/uploads/**").permitAll()

                // Public GET endpoints for viewing civic issues
                .requestMatchers(HttpMethod.GET, "/api/issues/officers").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/issues", "/api/issues/nearby", "/api/issues/{id:\\d+}").permitAll()

                // Role-protected issue & analytics endpoints
                .requestMatchers(HttpMethod.POST, "/api/issues").hasAnyRole("USER", "OFFICER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/issues/*/upvote").hasAnyRole("USER", "OFFICER", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/issues/*/upvote").hasAnyRole("USER", "OFFICER", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/issues/*/status").hasAnyRole("OFFICER", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/issues/*").hasAnyRole("USER", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/issues/*/assign").hasRole("ADMIN")
                .requestMatchers("/api/analytics/**").hasAnyRole("OFFICER", "ADMIN")
                .requestMatchers("/api/auth/me").authenticated()

                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakJwtAuthenticationConverter))
                .authenticationEntryPoint(jwtAuthenticationEntryPoint)
            );

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Cache-Control"));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
