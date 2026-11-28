package lsit.invoices.infrastructure.security;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;

import lsit.invoices.core.model.Role;

/**
 * Hook into the login (step 5 of the authorization code flow): Spring loads the user from
 * GitLab's userinfo endpoint as usual, then we add one ROLE_ authority per role the user's
 * GitLab groups give. Nothing about the user is stored in our database.
 */
@Component
public class GitLabOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {

    private final OidcUserService delegate = new OidcUserService();
    private final GitLabRoleMapper roleMapper;

    public GitLabOidcUserService(GitLabRoleMapper roleMapper) {
        this.roleMapper = roleMapper;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest request) throws OAuth2AuthenticationException {
        OidcUser user = delegate.loadUser(request);

        Set<GrantedAuthority> authorities = new HashSet<>(user.getAuthorities());
        Map<String, Object> claims = user.getClaims(); // ID token claims merged with userinfo
        for (Role role : roleMapper.rolesFor(claims)) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role.name()));
        }
        // "sub" is the stable id of the user at GitLab; name or e-mail can change.
        return new DefaultOidcUser(authorities, user.getIdToken(), user.getUserInfo(), "sub");
    }
}
