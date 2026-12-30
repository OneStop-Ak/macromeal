package in.macromeal.identity.web;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import in.macromeal.common.error.NotFoundException;
import in.macromeal.identity.api.UserDirectory;
import in.macromeal.identity.service.IdentityProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Configuration
@EnableConfigurationProperties(IdentityProperties.class)
class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http, UserDirectory users) throws Exception {
        return http
                // Bearer tokens only, no cookies, so there is no session for CSRF to ride on.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/error", "/actuator/health/**", "/api/auth/**",
                                         "/api/payments/webhook").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/menu/**", "/api/flex/options").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/flex/quote", "/api/goals/estimate").permitAll()
                        .requestMatchers("/api/admin/nutrition/**").hasAnyRole("ADMIN", "NUTRITIONIST")
                        .requestMatchers("/api/admin/**", "/actuator/**").hasRole("ADMIN")
                        .requestMatchers("/api/kitchen/**").hasAnyRole("ADMIN", "STAFF")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(t -> authenticate(t, users))))
                .build();
    }

    /** The role is read from the database each time, so revoking staff access is immediate. */
    private static AbstractAuthenticationToken authenticate(Jwt token, UserDirectory users) {
        try {
            var user = users.get(Long.parseLong(token.getSubject()));
            return new JwtAuthenticationToken(token,
                    List.of(new SimpleGrantedAuthority("ROLE_" + user.role())), token.getSubject());
        } catch (NotFoundException e) {
            throw new InvalidBearerTokenException("unknown user");
        }
    }

    @Bean
    JwtEncoder jwtEncoder(IdentityProperties props) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key(props)));
    }

    @Bean
    JwtDecoder jwtDecoder(IdentityProperties props) {
        return NimbusJwtDecoder.withSecretKey(key(props)).macAlgorithm(MacAlgorithm.HS256).build();
    }

    private static SecretKeySpec key(IdentityProperties props) {
        return new SecretKeySpec(props.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
}
