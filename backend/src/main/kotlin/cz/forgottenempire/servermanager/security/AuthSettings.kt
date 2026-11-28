package cz.forgottenempire.servermanager.security

import cz.forgottenempire.servermanager.security.oidc.LazyOidcClientRegistrationRepository
import cz.forgottenempire.servermanager.security.user.AuthSource
import cz.forgottenempire.servermanager.security.user.User
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component

/**
 * Effective login configuration. OIDC is opt-in: it is enabled only when a client registration
 * with id [OIDC_REGISTRATION_ID] is configured; local login stays the default.
 */
@Component
class AuthSettings(
    private val properties: AuthProperties,
    oidcClientRegistrations: ObjectProvider<LazyOidcClientRegistrationRepository>,
) {

    // Presence of the (lazy) repository, not a lookup: a lookup would contact the identity provider at startup.
    val oidcEnabled: Boolean = oidcClientRegistrations.ifAvailable != null

    val localLoginEnabled: Boolean
        get() = properties.localLoginEnabled

    val groupSyncEnabled: Boolean
        get() = oidcEnabled && properties.oidc.groupSync

    val oidcDisplayName: String
        get() = properties.oidc.displayName

    fun rolesManagedExternally(user: User): Boolean =
        groupSyncEnabled && user.authSource == AuthSource.OIDC

    companion object {
        const val OIDC_REGISTRATION_ID = "oidc"
        const val OIDC_LOGIN_URL = "/oauth2/authorization/$OIDC_REGISTRATION_ID"
    }
}
