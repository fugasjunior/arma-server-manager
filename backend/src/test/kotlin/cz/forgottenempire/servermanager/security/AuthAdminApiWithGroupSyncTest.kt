package cz.forgottenempire.servermanager.security

import cz.forgottenempire.servermanager.security.user.AuthSource
import cz.forgottenempire.servermanager.security.user.User
import cz.forgottenempire.servermanager.security.user.UserRepository
import cz.forgottenempire.servermanager.support.AbstractIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * OIDC registration configured with explicit endpoints (no discovery, so no IdP needed at startup)
 * and group sync enabled.
 */
@TestPropertySource(
    properties = [
        "spring.security.oauth2.client.registration.oidc.client-id=asm",
        "spring.security.oauth2.client.registration.oidc.client-secret=secret",
        "spring.security.oauth2.client.registration.oidc.authorization-grant-type=authorization_code",
        "spring.security.oauth2.client.registration.oidc.redirect-uri={baseUrl}/login/oauth2/code/{registrationId}",
        "spring.security.oauth2.client.registration.oidc.scope=openid",
        "spring.security.oauth2.client.provider.oidc.authorization-uri=http://idp.invalid/authorize",
        "spring.security.oauth2.client.provider.oidc.token-uri=http://idp.invalid/token",
        "spring.security.oauth2.client.provider.oidc.jwk-set-uri=http://idp.invalid/jwks",
        "auth.oidc.display-name=Community SSO",
        "auth.oidc.group-sync=true",
    ]
)
class AuthAdminApiWithGroupSyncTest : AbstractIntegrationTest() {

    @Autowired
    private lateinit var userRepository: UserRepository

    private val createdUserIds = mutableListOf<Long>()

    @AfterEach
    fun cleanUp() {
        userRepository.deleteAllById(createdUserIds)
    }

    @Test
    fun `auth config reports OIDC alongside local login`() {
        mockMvc.perform(get("/api/auth/config"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.localLoginEnabled").value(true))
            .andExpect(jsonPath("$.oidcEnabled").value(true))
            .andExpect(jsonPath("$.oidcDisplayName").value("Community SSO"))
            .andExpect(jsonPath("$.oidcLoginUrl").value("/oauth2/authorization/oidc"))
    }

    @Test
    fun `roles of SSO users are managed by the IdP and cannot be edited`() {
        val user = saveOidcUser("sso-erin")

        api().get("/api/users/${user.id}")
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.rolesManagedExternally").value(true))

        api().put("/api/users/${user.id}/roles", """{"roleIds": []}""")
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `roles of local users stay editable with group sync`() {
        val localUserId = userRepository.save(User().apply {
            username = "local-frank"
            passwordHash = "unused"
        }).id
        createdUserIds += localUserId

        api().get("/api/users/$localUserId")
            .andExpect(jsonPath("$.rolesManagedExternally").value(false))
        api().put("/api/users/$localUserId/roles", """{"roleIds": []}""")
            .andExpect(status().isOk)
    }

    private fun saveOidcUser(username: String): User {
        val user = userRepository.save(User().apply {
            this.username = username
            this.authSource = AuthSource.OIDC
            this.externalIssuer = "https://idp.example.com"
            this.externalSubject = "sub-$username"
        })
        createdUserIds += user.id
        return user
    }
}
