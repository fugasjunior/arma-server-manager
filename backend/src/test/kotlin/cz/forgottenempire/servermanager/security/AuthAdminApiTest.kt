package cz.forgottenempire.servermanager.security

import com.jayway.jsonpath.JsonPath
import cz.forgottenempire.servermanager.security.role.RoleRepository
import cz.forgottenempire.servermanager.security.user.AuthSource
import cz.forgottenempire.servermanager.security.user.User
import cz.forgottenempire.servermanager.security.user.UserRepository
import cz.forgottenempire.servermanager.support.AbstractIntegrationTest
import org.hamcrest.Matchers.contains
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/** Default configuration (no OIDC registration): local login only, existing behaviour preserved. */
class AuthAdminApiTest : AbstractIntegrationTest() {

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var roleRepository: RoleRepository

    private val createdUserIds = mutableListOf<Long>()
    private val createdRoleIds = mutableListOf<Long>()

    @AfterEach
    fun cleanUp() {
        userRepository.deleteAllById(createdUserIds)
        roleRepository.deleteAllById(createdRoleIds)
    }

    @Test
    fun `auth config is public and reports local login only by default`() {
        mockMvc.perform(get("/api/auth/config"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.localLoginEnabled").value(true))
            .andExpect(jsonPath("$.oidcEnabled").value(false))
            .andExpect(jsonPath("$.oidcLoginUrl").doesNotExist())
            .andExpect(jsonPath("$.oidcDisplayName").doesNotExist())
    }

    @Test
    fun `current user reports local auth source`() {
        api().get("/api/users/me")
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.authSource").value("LOCAL"))
    }

    @Test
    fun `role IdP groups are created, kept when omitted and replaced when sent`() {
        val created = api().postJson(
            "/api/roles",
            """{"name": "SsoOperators", "permissions": ["SERVER_VIEW"], "idpGroups": ["asm-ops", " /asm/ops "]}""",
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.idpGroups", contains("/asm/ops", "asm-ops")))
            .andReturn()
        val roleId = JsonPath.read<Int>(created.response.contentAsString, "$.id").toLong()
        createdRoleIds += roleId

        api().put("/api/roles/$roleId", """{"description": "changed", "permissions": ["SERVER_VIEW"]}""")
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.idpGroups", contains("/asm/ops", "asm-ops")))

        api().put("/api/roles/$roleId", """{"permissions": ["SERVER_VIEW"], "idpGroups": ["asm-admins"]}""")
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.idpGroups", contains("asm-admins")))
    }

    @Test
    fun `SSO user is listed with its source and roles stay editable without group sync`() {
        val user = saveOidcUser("sso-carol")

        api().get("/api/users/${user.id}")
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.authSource").value("OIDC"))
            .andExpect(jsonPath("$.rolesManagedExternally").value(false))

        api().put("/api/users/${user.id}/roles", """{"roleIds": []}""")
            .andExpect(status().isOk)
    }

    @Test
    fun `admin cannot reset password of SSO user`() {
        val user = saveOidcUser("sso-dave")

        api().put("/api/users/${user.id}/password", """{"newPassword": "newpassword"}""")
            .andExpect(status().isBadRequest)
    }

    private fun saveOidcUser(username: String): User {
        val user = userRepository.save(
            User().apply {
                this.username = username
                this.authSource = AuthSource.OIDC
                this.externalIssuer = "https://idp.example.com"
                this.externalSubject = "sub-$username"
            },
        )
        createdUserIds += user.id
        return user
    }
}
