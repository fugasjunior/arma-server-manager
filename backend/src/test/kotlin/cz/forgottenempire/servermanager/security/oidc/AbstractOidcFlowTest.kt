package cz.forgottenempire.servermanager.security.oidc

import cz.forgottenempire.servermanager.security.role.RoleRepository
import cz.forgottenempire.servermanager.security.user.AuthSource
import cz.forgottenempire.servermanager.security.user.UserRepository
import cz.forgottenempire.servermanager.support.AbstractIntegrationTest
import no.nav.security.mock.oauth2.MockOAuth2Server
import no.nav.security.mock.oauth2.token.DefaultOAuth2TokenCallback
import org.junit.jupiter.api.AfterEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

/**
 * Runs the real authorization code flow against an in-JVM mock IdP (no Docker):
 * `/oauth2/authorization/oidc` → mock IdP → `/login/oauth2/code/oidc` → session.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class AbstractOidcFlowTest : AbstractIntegrationTest() {

    companion object {
        private const val ISSUER_ID = "default"
        val oauthServer = MockOAuth2Server().apply { start() }

        @JvmStatic
        @DynamicPropertySource
        fun oidcProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.security.oauth2.client.registration.oidc.client-id") { "asm" }
            registry.add("spring.security.oauth2.client.registration.oidc.client-secret") { "secret" }
            registry.add("spring.security.oauth2.client.registration.oidc.scope") { "openid,profile" }
            registry.add("spring.security.oauth2.client.provider.oidc.issuer-uri") {
                oauthServer.issuerUrl(ISSUER_ID).toString()
            }
        }
    }

    @LocalServerPort
    var port: Int = 0

    @Autowired
    protected lateinit var userRepository: UserRepository

    @Autowired
    protected lateinit var roleRepository: RoleRepository

    protected val createdRoleIds = mutableListOf<Long>()

    protected val baseUrl: String
        get() = "http://localhost:$port"

    @AfterEach
    fun deleteSsoUsersAndRoles() {
        userRepository.deleteAll(userRepository.findAll().filter { it.authSource == AuthSource.OIDC })
        roleRepository.deleteAllById(createdRoleIds)
    }

    protected fun newBrowser(): HttpClient = HttpClient.newBuilder()
        .cookieHandler(CookieManager(null, CookiePolicy.ACCEPT_ALL))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build()

    protected fun HttpClient.get(path: String): HttpResponse<String> {
        val uri = if (path.startsWith("http")) URI(path) else URI("$baseUrl$path")
        return send(HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.ofString())
    }

    protected fun HttpResponse<String>.location(): String = headers().firstValue("Location").orElse("")

    /** Performs single sign-on as the given IdP user and returns the final redirect from ASM's callback. */
    protected fun HttpClient.ssoLogin(subject: String, claims: Map<String, Any> = emptyMap()): HttpResponse<String> {
        oauthServer.enqueueCallback(
            DefaultOAuth2TokenCallback(issuerId = ISSUER_ID, subject = subject, claims = claims),
        )
        val toIdp = get("/oauth2/authorization/oidc")
        val toCallback = get(toIdp.location())
        return get(toCallback.location())
    }
}
