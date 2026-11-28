package lsit.invoices.infrastructure.security;

import java.io.IOException;
import java.time.Instant;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.csrf.CsrfFilter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Two layers of security, as in the course:
 *  1. URL rules here: is the user logged in at all?
 *  2. @PreAuthorize on every controller method: does the user have the role for this action?
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    static final String LOGIN_URL = "/oauth2/authorization/gitlab";

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, GitLabOidcUserService gitLabOidcUserService) throws Exception {
        http
            .authorizeHttpRequests(a -> a
                .requestMatchers("/", "/error", "/css/**", "/favicon.ico").permitAll()
                .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                .anyRequest().authenticated())
            .oauth2Login(o -> o
                .userInfoEndpoint(u -> u.oidcUserService(gitLabOidcUserService))
                .defaultSuccessUrl("/ui/invoices"))
            .logout(l -> l.logoutSuccessUrl("/"))
            // We use a session cookie, so CSRF protection stays on. The token is also put in the
            // XSRF-TOKEN cookie so that Swagger UI (and JavaScript) can send it back as a header.
            .csrf(c -> c.spa())
            .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
            .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint()));
        return http.build();
    }

    /**
     * Not logged in: a browser is sent to the GitLab login, an API client (curl, Swagger fetch)
     * gets a plain 401 in our error format instead of an HTML redirect it cannot follow.
     */
    private static AuthenticationEntryPoint entryPoint() {
        LoginUrlAuthenticationEntryPoint browser = new LoginUrlAuthenticationEntryPoint(LOGIN_URL);
        return (request, response, exception) -> {
            if (isBrowserNavigation(request)) {
                browser.commence(request, response, exception);
            } else {
                writeUnauthorized(response);
            }
        };
    }

    private static boolean isBrowserNavigation(HttpServletRequest request) {
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return "GET".equals(request.getMethod()) && accept != null && accept.contains(MediaType.TEXT_HTML_VALUE);
    }

    private static void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("""
                {"status":401,"code":"UNAUTHORIZED","message":"Log in with GitLab first: %s","timestamp":"%s"}"""
                .formatted(LOGIN_URL, Instant.now()));
    }
}
