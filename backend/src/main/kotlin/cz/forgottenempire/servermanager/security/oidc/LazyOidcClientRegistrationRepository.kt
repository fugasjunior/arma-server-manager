package cz.forgottenempire.servermanager.security.oidc

import cz.forgottenempire.servermanager.security.AuthSettings
import org.springframework.security.oauth2.client.registration.ClientRegistration
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository

/**
 * Resolves the `oidc` client registration (including issuer discovery) on first use instead of at startup,
 * so ASM and its local login start even while the identity provider is unreachable. A failed resolution is
 * not cached; the next single sign-on attempt retries.
 */
class LazyOidcClientRegistrationRepository(
    private val resolve: () -> ClientRegistration,
) : ClientRegistrationRepository {

    @Volatile
    private var registration: ClientRegistration? = null

    override fun findByRegistrationId(registrationId: String): ClientRegistration? {
        if (registrationId != AuthSettings.OIDC_REGISTRATION_ID) return null
        registration?.let { return it }
        return synchronized(this) {
            registration ?: resolve().also { registration = it }
        }
    }
}
