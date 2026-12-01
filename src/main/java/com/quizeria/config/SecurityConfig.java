package com.quizeria.config;

import com.quizeria.security.AccountStatusFilter;
import com.quizeria.security.RateLimitFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final AccountStatusFilter accountStatusFilter;
    private final RateLimitFilter rateLimitFilter;

    public SecurityConfig(AccountStatusFilter accountStatusFilter, RateLimitFilter rateLimitFilter) {
        this.accountStatusFilter = accountStatusFilter;
        this.rateLimitFilter = rateLimitFilter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(accountStatusFilter, SecurityContextHolderFilter.class)
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/", "/home", "/login", "/auth/**", "/css/**", "/js/**", "/images/**", "/error").permitAll()
                .requestMatchers("/super-admin/**").hasRole("SUPER_ADMIN")
                .requestMatchers("/admin/**", "/faculty/**").hasRole("FACULTY")
                .requestMatchers("/api/analytics/**").hasAnyRole("FACULTY", "STUDENT")
                .requestMatchers("/user/**", "/student/**", "/api/attempts/**").hasRole("STUDENT")
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .usernameParameter("email")
                .successHandler((request, response, authentication) -> {
                    String redirectURL = request.getContextPath();
                    if (authentication.getAuthorities().stream()
                            .anyMatch(a -> a.getAuthority().equals("ROLE_SUPER_ADMIN"))) {
                        redirectURL += "/super-admin";
                    } else if (authentication.getAuthorities().stream()
                            .anyMatch(a -> a.getAuthority().equals("ROLE_FACULTY"))) {
                        redirectURL += "/admin";
                    } else if (authentication.getAuthorities().stream()
                            .anyMatch(a -> a.getAuthority().equals("ROLE_STUDENT"))) {
                        redirectURL += "/student";
                    } else {
                        redirectURL += "/";
                    }
                    response.sendRedirect(redirectURL);
                })
                .failureUrl("/login?error=true")
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/login?logout=true")
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID")
                .permitAll()
            );
        return http.build();
    }
}
