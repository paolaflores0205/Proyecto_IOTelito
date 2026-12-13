package com.iotelito.taxiweb.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/**
 * Panel web: solo el superadmin, con sesión y contraseña BCrypt. El registro de taxistas
 * es público. La API /api/** tiene su propia cadena (ApiSeguridadConfig, orden 1); todo lo
 * demás se rechaza.
 */
@Configuration
@EnableWebSecurity
public class SeguridadConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @Order(2)
    SecurityFilterChain panelWeb(HttpSecurity http,
            com.iotelito.taxiweb.service.FirebaseSuperadminProvider firebaseProvider,
            com.iotelito.taxiweb.service.SuperadminDetailsService usuarios,
            @org.springframework.beans.factory.annotation.Value("${IOTELITO_REMEMBER_KEY:#{T(java.util.UUID).randomUUID().toString()}}") String rememberKey) throws Exception {
        http
                .authenticationManager(new org.springframework.security.authentication.ProviderManager(
                        java.util.List.of(firebaseProvider,
                                new org.springframework.security.authentication.RememberMeAuthenticationProvider(rememberKey))))
                .rememberMe(remember -> remember.key(rememberKey).userDetailsService(usuarios)
                        .tokenValiditySeconds(14 * 24 * 60 * 60).useSecureCookie(true))
                .authorizeHttpRequests(peticion -> peticion
                        .requestMatchers("/", "/error", "/favicon.ico", "/css/**", "/js/**", "/img/**").permitAll()
                        .requestMatchers("/taxistas/registro", "/taxistas/registro/csrf").permitAll()
                        .requestMatchers("/superadmin/**").hasRole("SUPERADMIN")
                        .anyRequest().denyAll())
                .formLogin(login -> login
                        .loginPage("/")
                        .loginProcessingUrl("/login")
                        .usernameParameter("correo")
                        .passwordParameter("password")
                        .defaultSuccessUrl("/superadmin/dashboard", true)
                        .failureUrl("/?error")
                        .permitAll())
                // Los enlaces "Cerrar sesión" de las vistas son <a>, por eso se acepta GET.
                .logout(salida -> salida
                        .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/logout"))
                        .logoutSuccessUrl("/?salio")
                        .permitAll());
        return http.build();
    }
}
