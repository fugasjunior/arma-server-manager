package cz.forgottenempire.servermanager.security.oidc

import cz.forgottenempire.servermanager.security.AuthSettings
import org.springframework.security.oauth2.client.registration.ClientRegistration
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.locks.ReentrantLock

/**
 * Resolves the `oidc` client registration (including issuer discovery) on first use instead of at startup,
 * so ASM and its local login start even while the identity provider is unreachable.
 *
 * The endpoint triggering resolution is public, so it must not tie up request threads while the identity
 * provider is slow or down: only one request resolves at a time and concurrent ones fail fast, and a failure
 * is remembered for [failureBackoff] before the next attempt.
 */
class LazyOidcClientRegistrationRepository(
    private val resolve: () -> ClientRegistration,
    private val failureBackoff: Duration = Duration.ofSeconds(10),
    private val clock: Clock = Clock.systemUTC(),
) : ClientRegistrationRepository {

    private val lock = ReentrantLock()

    @Volatile
    private var registration: ClientRegistration? = null

    @Volatile
    private var lastFailure: Instant? = null

    override fun findByRegistrationId(registrationId: String): ClientRegistration? {
        if (registrationId != AuthSettings.OIDC_REGISTRATION_ID) return null
        registration?.let { return it }
        if (isInBackoff()) unavailable("the last attempt failed less than $failureBackoff ago")
        if (!lock.tryLock()) unavailable("another request is currently contacting it")
        try {
            return registration ?: resolveOrRememberFailure()
        } finally {
            lock.unlock()
        }
    }

    private fun resolveOrRememberFailure(): ClientRegistration =
        try {
            resolve().also {
                registration = it
                lastFailure = null
            }
        } catch (e: RuntimeException) {
            lastFailure = clock.instant()
            throw e
        }

    private fun isInBackoff(): Boolean =
        lastFailure?.let { clock.instant().isBefore(it.plus(failureBackoff)) } ?: false

    private fun unavailable(reason: String): Nothing =
        throw IllegalStateException("Identity provider configuration is not available yet: $reason")
}
