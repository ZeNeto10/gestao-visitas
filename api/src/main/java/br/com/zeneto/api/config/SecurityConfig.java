package br.com.zeneto.api.config;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Segurança stateless com JWT e controle de acesso por perfil (matriz de permissões do backlog).
 *
 * <p>As rotas públicas têm uma cadeia própria, que não lê o header {@code Authorization}: um token
 * expirado enviado junto não impede, por exemplo, um novo login.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfig {

    private static final String[] SWAGGER_ENDPOINTS = {"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"};
    private static final Profiles PUBLIC_SWAGGER_PROFILES = Profiles.of("dev & !prod");

    @Bean
    @Order(1)
    SecurityFilterChain publicSecurityFilterChain(HttpSecurity http, Environment environment) throws Exception {
        return stateless(http)
                .securityMatchers(matchers -> {
                    matchers.requestMatchers(HttpMethod.POST, "/api/v1/auth/login");
                    matchers.requestMatchers("/actuator/health/**");
                    // O resource server publicaria metadados OAuth aqui; nesta cadeia a rota responde 404
                    matchers.requestMatchers("/.well-known/oauth-protected-resource/**");
                    if (environment.acceptsProfiles(PUBLIC_SWAGGER_PROFILES)) {
                        matchers.requestMatchers(SWAGGER_ENDPOINTS);
                    }
                })
                .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                .build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain protectedSecurityFilterChain(HttpSecurity http, SecurityProblemHandler problemHandler)
            throws Exception {
        return stateless(http)
                .authorizeHttpRequests(authorize -> authorize
                        // Encaminhamento interno para /error: sem isso, o erro original viraria 401
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/v1/users/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/promoters/**", "/api/v1/settings/**")
                                .hasAnyRole("ADMIN", "SUPERVISOR")
                        .requestMatchers(HttpMethod.GET, "/api/v1/stores/**").authenticated()
                        .requestMatchers("/api/v1/stores/**").hasRole("SUPERVISOR")
                        .requestMatchers("/api/v1/visits/me/**").hasRole("PROMOTER")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/visits/*/check-in",
                                "/api/v1/visits/*/checklist/*", "/api/v1/visits/*/check-out")
                                .hasRole("PROMOTER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/visits/**").authenticated()
                        .requestMatchers("/api/v1/visits/**").hasRole("SUPERVISOR")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .build();
    }

    /**
     * Codificador com prefixo de algoritmo ({@code {bcrypt}...}): BCrypt hoje, permitindo migrar para
     * outro algoritmo no futuro sem invalidar os hashes existentes.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    private static HttpSecurity stateless(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
    }

    /** Claim {@code roles: ["ADMIN"]} vira a authority {@code ROLE_ADMIN}. */
    private static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthoritiesClaimName("roles");
        authoritiesConverter.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
        return converter;
    }
}
