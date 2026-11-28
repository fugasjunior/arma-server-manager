package cz.forgottenempire.servermanager.security.oidc

import cz.forgottenempire.servermanager.security.permission.PermissionRepository
import cz.forgottenempire.servermanager.security.role.Role
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.context.TestPropertySource

/** OIDC enabled with group sync: roles follow IdP groups on every login. */
@TestPropertySource(properties = ["auth.oidc.group-sync=true"])
class OidcGroupSyncFlowTest : AbstractOidcFlowTest() {

    @Autowired
    private lateinit var permissionRepository: PermissionRepository

    @Test
    fun `roles and permissions come from mapped IdP groups`() {
        saveRole("SsoViewers", "asm-viewers", "SERVER_VIEW")
        val browser = newBrowser()

        val callback = browser.ssoLogin("sub-erin", mapOf("preferred_username" to "sso-erin", "groups" to listOf("asm-viewers")))

        assertThat(callback.location()).isEqualTo("$baseUrl/")
        val me = browser.get("/api/users/me").body()
        assertThat(me).contains("\"roles\":[\"SsoViewers\"]", "\"permissions\":[\"SERVER_VIEW\"]")
        assertThat(browser.get("/api/users").statusCode()).isEqualTo(403)
    }

    @Test
    fun `roles are re-synced on every login`() {
        saveRole("SsoViewers", "asm-viewers", "SERVER_VIEW")
        saveRole("SsoAdmins", "asm-admins", "USER_ADMIN")
        newBrowser().ssoLogin("sub-gina", mapOf("preferred_username" to "sso-gina", "groups" to listOf("asm-viewers")))
        val browser = newBrowser()

        browser.ssoLogin("sub-gina", mapOf("preferred_username" to "sso-gina", "groups" to listOf("asm-admins")))

        assertThat(browser.get("/api/users/me").body()).contains("\"roles\":[\"SsoAdmins\"]")
        assertThat(browser.get("/api/users").statusCode()).isEqualTo(200)
    }

    @Test
    fun `user without a mapped group is rejected and no account is created`() {
        saveRole("SsoViewers", "asm-viewers", "SERVER_VIEW")
        val browser = newBrowser()

        val callback = browser.ssoLogin("sub-hank", mapOf("preferred_username" to "sso-hank", "groups" to listOf("unlinked")))

        assertThat(callback.location()).isEqualTo("$baseUrl/login?error=no_matching_group")
        assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(401)
        assertThat(userRepository.findByUsername("sso-hank")).isEmpty()
    }

    private fun saveRole(name: String, group: String, permissionCode: String) {
        val role = roleRepository.save(Role().apply {
            this.name = name
            this.idpGroups = mutableSetOf(group)
            this.permissions = mutableSetOf(permissionRepository.findById(permissionCode).orElseThrow())
        })
        createdRoleIds += role.id
    }
}
