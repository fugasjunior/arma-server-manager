package cz.forgottenempire.servermanager.security.oidc

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.security.oauth2.client.registration.ClientRegistration
import org.springframework.security.oauth2.core.AuthorizationGrantType
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class LazyOidcClientRegistrationRepositoryTest {

    private val registration = ClientRegistration.withRegistrationId("oidc")
        .clientId("asm")
        .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
        .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
        .authorizationUri("https://idp.example.com/authorize")
        .tokenUri("https://idp.example.com/token")
        .build()

    private var now = Instant.parse("2026-11-28T12:00:00Z")
    private val clock = object : Clock() {
        override fun instant(): Instant = now
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
    }

    @Test
    fun `does not resolve until first lookup, then caches`() {
        var resolutions = 0
        val repository = LazyOidcClientRegistrationRepository({
            resolutions++
            registration
        }, clock = clock)
        assertThat(resolutions).isZero()

        assertThat(repository.findByRegistrationId("oidc")).isSameAs(registration)
        assertThat(repository.findByRegistrationId("oidc")).isSameAs(registration)
        assertThat(resolutions).isEqualTo(1)
    }

    @Test
    fun `failure is remembered during the backoff, then retried`() {
        var idpReachable = false
        var attempts = 0
        val repository = LazyOidcClientRegistrationRepository({
            attempts++
            check(idpReachable) { "Unable to resolve Configuration with the provided Issuer" }
            registration
        }, Duration.ofSeconds(10), clock)

        assertThatThrownBy { repository.findByRegistrationId("oidc") }.hasMessageContaining("provided Issuer")
        idpReachable = true
        now = now.plusSeconds(5)
        assertThatThrownBy { repository.findByRegistrationId("oidc") }.hasMessageContaining("less than")
        assertThat(attempts).isEqualTo(1)

        now = now.plusSeconds(6)
        assertThat(repository.findByRegistrationId("oidc")).isSameAs(registration)
        assertThat(attempts).isEqualTo(2)
    }

    @Test
    fun `concurrent lookup fails fast instead of waiting for a slow identity provider`() {
        val resolving = CountDownLatch(1)
        val release = CountDownLatch(1)
        val repository = LazyOidcClientRegistrationRepository({
            resolving.countDown()
            release.await(5, TimeUnit.SECONDS)
            registration
        }, clock = clock)
        val slowRequest = thread { repository.findByRegistrationId("oidc") }
        resolving.await(5, TimeUnit.SECONDS)

        assertThatThrownBy { repository.findByRegistrationId("oidc") }.hasMessageContaining("currently contacting")

        release.countDown()
        slowRequest.join(5000)
        assertThat(repository.findByRegistrationId("oidc")).isSameAs(registration)
    }

    @Test
    fun `unknown registration id returns null without resolving`() {
        val repository = LazyOidcClientRegistrationRepository({ error("must not resolve") }, clock = clock)

        assertThat(repository.findByRegistrationId("google")).isNull()
    }
}
