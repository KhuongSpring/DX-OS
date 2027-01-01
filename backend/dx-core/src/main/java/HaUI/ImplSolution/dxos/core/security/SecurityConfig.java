// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.core.security;

import HaUI.ImplSolution.dxos.core.api.security.ClientAllowListPolicy;
import HaUI.ImplSolution.dxos.core.api.security.ClientRestrictionPolicy;
import HaUI.ImplSolution.dxos.core.api.security.EndpointPolicyContributor;
import HaUI.ImplSolution.dxos.core.api.security.RateLimitContributor;
import HaUI.ImplSolution.dxos.core.api.security.RateLimitRule;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.ObjectMapper;

// OAuth2 Resource Server: chỉ xác thực token do Keycloak cấp, không tự quản lý user/password.
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

  private static final String[] OPENAPI_ENDPOINTS = {"/v3/api-docs/**"};

  // Docker healthcheck gọi endpoint này không kèm Authorization header.
  private static final String ACTUATOR_HEALTH_ENDPOINT = "/actuator/health/**";

  // Used by the web client to show whether the backing services are up.
  private static final String SYSTEM_STATUS_ENDPOINT = "/api/v1/system/status";

  // Validates the signature and expiry like the default decoder, plus the audience: tokens that
  // were not issued for this API are rejected. The issuer is deliberately not checked, see
  // sso/README.md.
  @Bean
  public JwtDecoder jwtDecoder(
      @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri,
      @Value("${security.jwt.audience}") String audience) {
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefault(), audienceValidator(audience)));
    return decoder;
  }

  static OAuth2TokenValidator<Jwt> audienceValidator(String audience) {
    return new JwtClaimValidator<Collection<String>>(
        JwtClaimNames.AUD, audiences -> audiences != null && audiences.contains(audience));
  }

  @Bean
  public SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      RestAuthenticationEntryPoint authenticationEntryPoint,
      RestAccessDeniedHandler accessDeniedHandler,
      ServiceApiKeyAuthenticationFilter serviceApiKeyAuthenticationFilter,
      MetricsBasicAuthFilter metricsBasicAuthFilter,
      ObjectProvider<EndpointPolicyContributor> endpointPolicies,
      ObjectProvider<ClientRestrictionPolicy> clientPolicies,
      ObjectProvider<ClientAllowListPolicy> allowListPolicies,
      ObjectProvider<RateLimitContributor> rateLimitContributors,
      UserRateLimiter userRateLimiter,
      ObjectMapper objectMapper,
      AppRoles appRoles,
      @Value("${security.rate-limit.enabled:true}") boolean rateLimitEnabled)
      throws Exception {
    List<String> publicGetPaths =
        endpointPolicies
            .orderedStream()
            .flatMap(policy -> policy.publicGetPaths().stream())
            .toList();
    List<ClientRestrictionPolicy> restrictions = clientPolicies.orderedStream().toList();
    http.csrf(csrf -> csrf.disable())
        .cors(Customizer.withDefaults())
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .exceptionHandling(
            ex ->
                ex.authenticationEntryPoint(authenticationEntryPoint)
                    .accessDeniedHandler(accessDeniedHandler))
        .authorizeHttpRequests(
            auth -> {
              auth.requestMatchers(HttpMethod.OPTIONS, "/**")
                  .permitAll()
                  .requestMatchers(OPENAPI_ENDPOINTS)
                  .permitAll()
                  .requestMatchers(HttpMethod.GET, ACTUATOR_HEALTH_ENDPOINT, SYSTEM_STATUS_ENDPOINT)
                  .permitAll();
              if (!publicGetPaths.isEmpty()) {
                auth.requestMatchers(HttpMethod.GET, publicGetPaths.toArray(String[]::new))
                    .permitAll();
              }
              // The metrics scraper reads the numbers with the metrics password; nobody else does.
              auth.requestMatchers(HttpMethod.GET, "/actuator/prometheus")
                  .hasAuthority("ROLE_METRICS");
              // AI chỉ được gọi GET qua service API key - mọi method khác ở /internal/v1/**
              // bị chặn hẳn, kể cả nếu lỡ có endpoint ghi được thêm sau này.
              auth.requestMatchers(HttpMethod.GET, "/internal/v1/**")
                  .hasAuthority("ROLE_AI_SERVICE")
                  .requestMatchers("/internal/v1/**")
                  .denyAll()
                  .anyRequest()
                  .authenticated();
            })
        .addFilterBefore(serviceApiKeyAuthenticationFilter, BearerTokenAuthenticationFilter.class)
        .addFilterBefore(metricsBasicAuthFilter, BearerTokenAuthenticationFilter.class)
        .oauth2ResourceServer(
            oauth2 ->
                oauth2
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
    if (!restrictions.isEmpty()) {
      http.addFilterAfter(
          new ClientRestrictionFilter(restrictions, appRoles.staffRoles(), accessDeniedHandler),
          BearerTokenAuthenticationFilter.class);
    }
    List<ClientAllowListPolicy> allowLists = allowListPolicies.orderedStream().toList();
    if (!allowLists.isEmpty()) {
      http.addFilterAfter(
          new ClientAllowListFilter(allowLists, accessDeniedHandler),
          BearerTokenAuthenticationFilter.class);
    }
    List<RateLimitRule> rateLimits =
        rateLimitContributors
            .orderedStream()
            .flatMap(contributor -> contributor.rateLimits().stream())
            .toList();
    if (rateLimitEnabled && !rateLimits.isEmpty()) {
      http.addFilterAfter(
          new UserRateLimitFilter(
              rateLimits,
              allowLists.stream().map(ClientAllowListPolicy::clientId).collect(Collectors.toSet()),
              userRateLimiter,
              objectMapper),
          BearerTokenAuthenticationFilter.class);
    }
    return http.build();
  }

  @Bean
  public UserRateLimiter userRateLimiter() {
    return new UserRateLimiter();
  }

  // Per signed-in user and minute: every API call, and the knowledge questions that run the
  // retrieval and answer models.
  @Bean
  public RateLimitContributor coreRateLimits() {
    return () ->
        List.of(
            new RateLimitRule(null, "/api/**", 300),
            RateLimitRule.post("/api/v1/knowledge/ask", 20));
  }

  private JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());
    return converter;
  }

  @Bean
  public CorsConfigurationSource corsConfigurationSource(
      @Value("${security.cors.allowed-origins}") List<String> configuredOrigins) {
    CorsConfiguration configuration = new CorsConfiguration();
    configuration.setAllowedOrigins(CorsOrigins.validate(configuredOrigins));
    configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    configuration.setAllowedHeaders(List.of("*"));
    // A browser hides these from a web app of another origin: the clock of the server and the name
    // of a downloaded file.
    configuration.setExposedHeaders(List.of("Date", "Content-Disposition"));

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/api/**", configuration);
    return source;
  }
}
