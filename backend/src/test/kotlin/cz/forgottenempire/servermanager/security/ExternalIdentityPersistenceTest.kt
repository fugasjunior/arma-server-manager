package cz.forgottenempire.servermanager.security

import cz.forgottenempire.servermanager.security.role.Role
import cz.forgottenempire.servermanager.security.role.RoleRepository
import cz.forgottenempire.servermanager.security.user.AuthSource
import cz.forgottenempire.servermanager.security.user.User
import cz.forgottenempire.servermanager.security.user.UserRepository
import cz.forgottenempire.servermanager.support.AbstractIntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

class ExternalIdentityPersistenceTest : AbstractIntegrationTest() {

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
    fun `existing users default to local auth source`() {
        val seededAdmin = userRepository.findByUsername("testuser").orElseThrow()

        assertThat(seededAdmin.authSource).isEqualTo(AuthSource.LOCAL)
        assertThat(seededAdmin.externalIssuer).isNull()
        assertThat(seededAdmin.externalSubject).isNull()
    }

    @Test
    fun `OIDC user without password is found by issuer and subject`() {
        saveOidcUser("oidc-alice", "https://idp.example.com", "sub-123")

        val found = userRepository.findByExternalIssuerAndExternalSubject("https://idp.example.com", "sub-123")

        assertThat(found).hasValueSatisfying {
            assertThat(it.username).isEqualTo("oidc-alice")
            assertThat(it.passwordHash).isNull()
        }
        assertThat(userRepository.findByExternalIssuerAndExternalSubject("https://other.example.com", "sub-123")).isEmpty()
    }

    @Test
    fun `roles are found by linked IdP groups`() {
        val admins = saveRole("idp-admins", setOf("asm-admins", "/asm/ops"))
        saveRole("idp-unlinked", emptySet())

        val matched = roleRepository.findDistinctByIdpGroupsIn(listOf("asm-admins", "/asm/ops", "unrelated"))

        assertThat(matched).extracting<Long> { it.id }.containsExactly(admins.id)
        assertThat(roleRepository.findById(admins.id).orElseThrow().idpGroups)
            .containsExactlyInAnyOrder("asm-admins", "/asm/ops")
    }

    @Test
    fun `IdP group names match exactly, not case- or accent-insensitively`() {
        val admins = saveRole("idp-exact", setOf("admins"))

        assertThat(roleRepository.findDistinctByIdpGroupsIn(listOf("ADMINS", "Admins", "ádmins", "admins "))).isEmpty()
        assertThat(roleRepository.findDistinctByIdpGroupsIn(listOf("admins"))).extracting<Long> { it.id }
            .containsExactly(admins.id)
    }

    @Test
    fun `groups differing only in case can be linked to the same role`() {
        val role = saveRole("idp-case", setOf("Admins", "admins"))

        assertThat(roleRepository.findById(role.id).orElseThrow().idpGroups).containsExactlyInAnyOrder("Admins", "admins")
    }

    @Test
    fun `OIDC user cannot log in through the local login form`() {
        saveOidcUser("oidc-bob", "https://idp.example.com", "sub-456")

        mockMvc.perform(
            post("/api/login")
                .param("username", "oidc-bob")
                .param("password", "anything")
                .with(csrf())
        ).andExpect(status().isUnauthorized)
    }

    private fun saveOidcUser(username: String, issuer: String, subject: String): User {
        val user = userRepository.save(User().apply {
            this.username = username
            this.authSource = AuthSource.OIDC
            this.externalIssuer = issuer
            this.externalSubject = subject
        })
        createdUserIds += user.id
        return user
    }

    private fun saveRole(name: String, groups: Set<String>): Role {
        val role = roleRepository.save(Role().apply {
            this.name = name
            this.idpGroups = groups.toMutableSet()
        })
        createdRoleIds += role.id
        return role
    }
}
