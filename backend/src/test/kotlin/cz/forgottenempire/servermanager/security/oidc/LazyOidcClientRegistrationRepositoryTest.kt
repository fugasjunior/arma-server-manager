package cz.forgottenempire.servermanager.security.oidc

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.security.oauth2.client.registration.ClientRegistration
import org.springframework.security.oauth2.core.AuthorizationGrantType

class LazyOidcClientRegistrationRepositoryTest {

    private val registration = ClientRegistration.withRegistrationId("oidc")
        .clientId("asm")
        .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
        .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
        .authorizationUri("https://idp.example.com/authorize")
        .tokenUri("https://idp.example.com/token")
        .build()

    @Test
    fun `does not resolve until first lookup, then caches`() {
        var resolutions = 0
        val repository = LazyOidcClientRegistrationRepository { resolutions++; registration }
        assertThat(resolutions).isZero()

        assertThat(repository.findByRegistrationId("oidc")).isSameAs(registration)
        assertThat(repository.findByRegistrationId("oidc")).isSameAs(registration)
        assertThat(resolutions).isEqualTo(1)
    }

    @Test
    fun `failed resolution is retried on next lookup`() {
        var idpReachable = false
        val repository = LazyOidcClientRegistrationRepository {
            check(idpReachable) { "Unable to resolve Configuration with the provided Issuer" }
            registration
        }

        assertThatThrownBy { repository.findByRegistrationId("oidc") }.isInstanceOf(IllegalStateException::class.java)
        idpReachable = true
        assertThat(repository.findByRegistrationId("oidc")).isSameAs(registration)
    }

    @Test
    fun `unknown registration id returns null without resolving`() {
        val repository = LazyOidcClientRegistrationRepository { error("must not resolve") }

        assertThat(repository.findByRegistrationId("google")).isNull()
    }
}
