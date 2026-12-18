package ru.tehnosklad.server.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }

    /** Отключает автогенерацию дефолтного пользователя Spring Security и лишний пароль в server.log. */
    @Bean
    UserDetailsService noDefaultUserDetailsService() {
        return username -> { throw new UsernameNotFoundException(username); };
    }

    @Bean
    SecurityFilterChain api(HttpSecurity http, JdbcClient db) throws Exception {
        http
            // API без cookie-сессий: CSRF неприменим, состояние — только токен в заголовке
            .csrf(c -> c.disable())
            .cors(c -> c.disable())
            .formLogin(f -> f.disable())
            .httpBasic(b -> b.disable())
            .logout(l -> l.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(h -> h
                .contentTypeOptions(c -> {})
                .frameOptions(f -> f.deny())
                .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                .httpStrictTransportSecurity(t -> t.includeSubDomains(true).maxAgeInSeconds(31536000)))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/auth/login", "/api/health").permitAll()
                // права проверяются здесь, до разбора тела запроса; @PreAuthorize в контроллерах — второй рубеж
                // уровни доступа — security/Roles
                .requestMatchers("/api/users/**").hasRole("ADMIN")
                .requestMatchers("/api/audit/**").hasAnyRole(Roles.AUDIT)
                .requestMatchers("/api/currencies/**").hasRole("ADMIN")
                .requestMatchers("/api/products/*/discount").hasAnyRole(Roles.DISCOUNT)
                .requestMatchers(HttpMethod.POST, "/api/stock/move").hasAnyRole(Roles.MOVE)
                .requestMatchers(HttpMethod.GET, "/api/stock/operations").hasAnyRole(Roles.REPORTS)
                .requestMatchers("/api/stock/**").hasAnyRole(Roles.STOCK)
                .requestMatchers("/api/reports/**").hasAnyRole(Roles.REPORTS)
                .requestMatchers(HttpMethod.POST, "/api/sales").hasAnyRole(Roles.SELL)
                .requestMatchers(HttpMethod.POST, "/api/sales/*/cancel").hasAnyRole(Roles.SALES_VIEW)
                .requestMatchers(HttpMethod.GET, "/api/sales").hasAnyRole(Roles.SALES_VIEW)
                .requestMatchers(HttpMethod.PUT, "/api/products/*/photo").hasAnyRole(Roles.CATALOG)
                .requestMatchers(HttpMethod.DELETE, "/api/products/*/photo").hasAnyRole(Roles.CATALOG)
                .requestMatchers(HttpMethod.POST, "/api/products").hasAnyRole(Roles.CATALOG)
                .requestMatchers(HttpMethod.PUT, "/api/products/*").hasAnyRole(Roles.CATALOG)
                .requestMatchers(HttpMethod.DELETE, "/api/products/*").hasRole("ADMIN")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().denyAll())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) ->
                        JsonErrors.write(res, 401, "UNAUTHORIZED", "Требуется вход в систему"))
                .accessDeniedHandler((req, res, ex) ->
                        JsonErrors.write(res, 403, "FORBIDDEN", "Недостаточно прав для этого действия")))
            .addFilterBefore(new RateLimitFilter(), UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(new TokenAuthFilter(db), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
