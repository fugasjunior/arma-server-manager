package cz.forgottenempire.servermanager.security.oidc

import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.core.OAuth2Error

/** Error codes passed to the login page as `/login?error=<code>` after a failed single sign-on. */
object OidcLoginError {
    const val NO_MATCHING_GROUP = "no_matching_group"
    const val USERNAME_TAKEN = "username_taken"
    const val ACCOUNT_DISABLED = "account_disabled"
    const val INVALID_USERNAME = "invalid_username"
    const val SSO_FAILED = "sso_failed"

    val KNOWN_CODES = setOf(NO_MATCHING_GROUP, USERNAME_TAKEN, ACCOUNT_DISABLED, INVALID_USERNAME)

    fun reject(code: String, description: String): Nothing =
        throw OAuth2AuthenticationException(OAuth2Error(code, description, null), description)
}
