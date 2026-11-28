package cz.forgottenempire.servermanager.security.oidc

import org.springframework.security.core.GrantedAuthority
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import org.springframework.security.oauth2.core.oidc.user.OidcUser

/**
 * OIDC principal bound to a local ASM user. [getName] returns the local username (not the IdP `sub`),
 * so code resolving the current user by `Authentication.getName()` works the same as for local login.
 */
class LocalOidcUser(
    private val localUsername: String,
    authorities: Collection<GrantedAuthority>,
    oidcUser: OidcUser,
) : DefaultOidcUser(authorities, oidcUser.idToken, oidcUser.userInfo) {

    override fun getName(): String = localUsername
}
