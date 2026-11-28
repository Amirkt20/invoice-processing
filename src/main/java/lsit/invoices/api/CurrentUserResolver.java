package lsit.invoices.api;

import java.util.EnumSet;
import java.util.Set;

import org.springframework.core.MethodParameter;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import lsit.invoices.application.CurrentUser;
import lsit.invoices.core.model.Role;

/**
 * Lets controller methods simply declare a CurrentUser parameter (same idea as @PathVariable:
 * the framework fills the argument). This is the only place that knows about OIDC classes.
 */
@Component
public class CurrentUserResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return CurrentUser.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mav,
                                  NativeWebRequest request, WebDataBinderFactory binderFactory) {
        return current();
    }

    public static CurrentUser current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AuthenticationCredentialsNotFoundException("Not logged in");
        }
        return from(auth);
    }

    public static CurrentUser from(Authentication auth) {
        String subject;
        String issuer = "gitlab";
        String name;
        if (auth.getPrincipal() instanceof OidcUser oidc) {
            subject = oidc.getSubject();
            if (oidc.getIssuer() != null) {
                issuer = oidc.getIssuer().toString();
            }
            name = firstNonBlank(oidc.getFullName(), oidc.getPreferredUsername(), oidc.getEmail(), subject);
        } else if (auth.getPrincipal() instanceof OAuth2User user) {
            Object sub = user.getAttribute("sub");
            subject = sub != null ? sub.toString() : user.getName();
            name = firstNonBlank(user.getAttribute("name"), user.getAttribute("nickname"), subject);
        } else {
            subject = auth.getName();
            name = auth.getName();
        }
        return new CurrentUser(issuer + "#" + subject, subject, name, rolesOf(auth));
    }

    private static Set<Role> rolesOf(Authentication auth) {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        for (GrantedAuthority authority : auth.getAuthorities()) {
            String value = authority.getAuthority();
            if (value != null && value.startsWith("ROLE_")) {
                try {
                    roles.add(Role.valueOf(value.substring(5)));
                } catch (IllegalArgumentException notOurs) {
                    // some other authority, ignore
                }
            }
        }
        return roles;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return "unknown";
    }
}
