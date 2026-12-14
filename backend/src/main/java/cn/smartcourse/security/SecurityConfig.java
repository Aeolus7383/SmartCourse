package cn.smartcourse.security;

import cn.smartcourse.common.ApiResponse;
import cn.smartcourse.mapper.AccountMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.web.*;

@Configuration
public class SecurityConfig {

    static final String ISSUER = "smartcourse";

    @Bean
    SecretKey signingKey(@Value("${smartcourse.jwt-secret}") String encoded) {
        byte[] bytes = Base64.getDecoder().decode(encoded);
        if (bytes.length < 32) throw new IllegalArgumentException("JWT 密钥至少需要 32 字节");
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder encoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder decoder(SecretKey key, AccountMapper accounts) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).build();
        OAuth2TokenValidator<Jwt> accountStatus = jwt -> {
            Number version = jwt.getClaim("version");
            if (
                jwt.getSubject() != null &&
                jwt.getSubject().matches("[1-9][0-9]{0,17}") &&
                version != null &&
                accounts.sessionValid(
                    Long.parseLong(jwt.getSubject()),
                    version.intValue(),
                    jwt.getClaimAsString("role")
                )
            ) {
                return OAuth2TokenValidatorResult.success();
            }
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        };
        decoder.setJwtValidator(
            new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(ISSUER), accountStatus)
        );
        return decoder;
    }

    @Bean
    BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, ObjectMapper json) throws Exception {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthorityPrefix("ROLE_");
        roles.setAuthoritiesClaimName("role");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        AuthenticationEntryPoint unauthorized = (request, response, ex) ->
            writeError(json, response, 401, "UNAUTHENTICATED", "请重新登录");
        return http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth ->
                auth
                    .requestMatchers(
                        "/doc.html",
                        "/webjars/**",
                        "/swagger-ui/**",
                        "/swagger-ui.html",
                        "/v3/api-docs/**"
                    )
                    .permitAll()
                    .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/auth/login")
                    .permitAll()
                    .requestMatchers("/api/student/**")
                    .hasRole("STUDENT")
                    .requestMatchers("/api/teacher/**")
                    .hasRole("TEACHER")
                    .requestMatchers("/api/admin/**")
                    .hasRole("ADMIN")
                    .anyRequest()
                    .authenticated()
            )
            .exceptionHandling(errors ->
                errors
                    .authenticationEntryPoint(unauthorized)
                    .accessDeniedHandler((req, res, ex) ->
                        writeError(json, res, 403, "FORBIDDEN", "当前角色无权访问")
                    )
            )
            .oauth2ResourceServer(server ->
                server
                    .authenticationEntryPoint(unauthorized)
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(converter))
            )
            .build();
    }

    private static void writeError(
        ObjectMapper json,
        HttpServletResponse response,
        int status,
        String code,
        String message
    ) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        json.writeValue(response.getOutputStream(), new ApiResponse<>(code, message, null));
    }
}
