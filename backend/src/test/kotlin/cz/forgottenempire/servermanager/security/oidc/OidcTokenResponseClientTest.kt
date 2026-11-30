package cz.forgottenempire.servermanager.security.oidc

import com.sun.net.httpserver.HttpServer
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient
import org.springframework.security.oauth2.client.registration.ClientRegistration
import org.springframework.security.oauth2.core.AuthorizationGrantType
import org.springframework.security.oauth2.core.OAuth2AuthorizationException
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationExchange
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationResponse
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/** Token endpoint that, like Authentik, rejects Java's HTTP/2 cleartext upgrade attempt. */
class OidcTokenResponseClientTest {

    private lateinit var server: HttpServer
    private val upgradeHeaders = CopyOnWriteArrayList<String>()

    @BeforeEach
    fun startTokenEndpoint() {
        server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        server.createContext("/token") { exchange ->
            val upgrade = exchange.requestHeaders.getFirst("Upgrade")
            upgradeHeaders += upgrade ?: "none"
            val (status, contentType, body) = if (upgrade != null) {
                Triple(400, "text/plain; charset=utf-8", "Invalid HTTP request received.")
            } else {
                Triple(200, "application/json", """{"access_token":"at-123","token_type":"Bearer","expires_in":300}""")
            }
            val bytes = body.toByteArray()
            exchange.responseHeaders.add("Content-Type", contentType)
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/token-error") { exchange ->
            val bytes = """{"error":"invalid_grant","error_description":"Code expired"}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(400, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @AfterEach
    fun stopTokenEndpoint() {
        server.stop(0)
    }

    @Test
    fun `Spring's default client fails against such an endpoint (reproduces the Authentik failure)`() {
        // Only the failure is asserted: its message depends on the Spring Security version
        assertThatThrownBy { RestClientAuthorizationCodeTokenResponseClient().getTokenResponse(grantRequest()) }
        assertThat(upgradeHeaders).contains("h2c")
    }

    @Test
    fun `HTTP-1_1 client gets the token without an upgrade attempt`() {
        val response = OidcTokenResponseClient.create().getTokenResponse(grantRequest())

        assertThat(response.accessToken.tokenValue).isEqualTo("at-123")
        assertThat(upgradeHeaders).containsOnly("none")
    }

    @Test
    fun `token endpoint errors surface as OAuth2 errors with the provider's error code`() {
        assertThatThrownBy { OidcTokenResponseClient.create().getTokenResponse(grantRequest("/token-error")) }
            .isInstanceOfSatisfying(OAuth2AuthorizationException::class.java) { e ->
                assertThat(e.error.errorCode).isEqualTo("invalid_grant")
            }
    }

    private fun grantRequest(tokenPath: String = "/token"): OAuth2AuthorizationCodeGrantRequest {
        val callback = "http://localhost/login/oauth2/code/oidc"
        val registration = ClientRegistration.withRegistrationId("oidc")
            .clientId("asm")
            .clientSecret("secret")
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri(callback)
            .authorizationUri("http://localhost/authorize")
            .tokenUri("http://localhost:${server.address.port}$tokenPath")
            .build()
        val authorizationRequest = OAuth2AuthorizationRequest.authorizationCode()
            .authorizationUri("http://localhost/authorize")
            .clientId("asm")
            .redirectUri(callback)
            .state("state")
            .build()
        val authorizationResponse = OAuth2AuthorizationResponse.success(
            "code",
        ).redirectUri(callback).state("state").build()
        return OAuth2AuthorizationCodeGrantRequest(
            registration,
            OAuth2AuthorizationExchange(authorizationRequest, authorizationResponse),
        )
    }
}
