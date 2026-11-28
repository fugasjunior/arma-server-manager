package cz.forgottenempire.servermanager.security

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("auth")
class AuthProperties(
    val localLoginEnabled: Boolean = true,
    val oidc: Oidc = Oidc(),
) {
    class Oidc(
        val displayName: String = "SSO",
        val usernameClaim: String = "preferred_username",
        val groupsClaim: String = "groups",
        val groupSync: Boolean = false,
    )
}
