package cz.forgottenempire.servermanager.security.oidc

import cz.forgottenempire.servermanager.security.AuthProperties
import cz.forgottenempire.servermanager.security.AuthSettings
import cz.forgottenempire.servermanager.security.permission.Permission
import cz.forgottenempire.servermanager.security.role.Role
import cz.forgottenempire.servermanager.security.role.RoleRepository
import cz.forgottenempire.servermanager.security.user.AuthSource
import cz.forgottenempire.servermanager.security.user.User
import cz.forgottenempire.servermanager.security.user.UserRepository
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.any
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.oauth2.core.oidc.OidcIdToken
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import java.time.Instant
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class OidcUserProvisioningServiceTest {

    @Mock
    private lateinit var userRepository: UserRepository

    @Mock
    private lateinit var roleRepository: RoleRepository

    @Mock
    private lateinit var authSettings: AuthSettings

    @Test
    fun `existing user is found by issuer and subject and named by local username`() {
        val existing = localOidcUser("alice", "sub-1", role("Viewer", "SERVER_VIEW"))
        `when`(userRepository.findByExternalIssuerAndExternalSubject(ISSUER, "sub-1")).thenReturn(Optional.of(existing))
        stubSaveReturnsArgument()

        val principal = service().provision(oidcUser("sub-1", mapOf("preferred_username" to "renamed-in-idp")))

        assertThat(principal.name).isEqualTo("alice")
        assertThat(principal.authorities.map { it.authority }).containsExactly("SERVER_VIEW")
    }

    @Test
    fun `first login creates OIDC user without roles when group sync is off`() {
        stubSaveReturnsArgument()

        val principal = service().provision(oidcUser("sub-1", mapOf("preferred_username" to "alice")))

        assertThat(principal.name).isEqualTo("alice")
        assertThat(principal.authorities).isEmpty()
        val saved = savedUser()
        assertThat(saved.authSource).isEqualTo(AuthSource.OIDC)
        assertThat(saved.externalIssuer).isEqualTo(ISSUER)
        assertThat(saved.externalSubject).isEqualTo("sub-1")
        assertThat(saved.passwordHash).isNull()
        assertThat(saved.roles).isEmpty()
    }

    @Test
    fun `username falls back to email then subject`() {
        stubSaveReturnsArgument()

        assertThat(service().provision(oidcUser("sub-1", mapOf("email" to "bob@example.com"))).name)
            .isEqualTo("bob@example.com")
        assertThat(service().provision(oidcUser("sub-carol")).name).isEqualTo("sub-carol")
    }

    @Test
    fun `username outside allowed length is rejected`() {
        assertRejected(OidcLoginError.INVALID_USERNAME) {
            service().provision(oidcUser("sub-1", mapOf("preferred_username" to "ab")))
        }
    }

    @Test
    fun `username with control characters is rejected`() {
        assertRejected(OidcLoginError.INVALID_USERNAME) {
            service().provision(oidcUser("sub-1", mapOf("preferred_username" to "alice\nWARN forged log line")))
        }
        verify(userRepository, never()).save(any())
    }

    @Test
    fun `username already taken by another user is rejected`() {
        `when`(userRepository.existsByUsername("testuser")).thenReturn(true)

        assertRejected(OidcLoginError.USERNAME_TAKEN) {
            service().provision(oidcUser("testuser", mapOf("preferred_username" to "testuser")))
        }
        verify(userRepository, never()).save(any())
    }

    @Test
    fun `disabled user is rejected`() {
        val existing = localOidcUser("alice", "sub-1").apply { isEnabled = false }
        `when`(userRepository.findByExternalIssuerAndExternalSubject(ISSUER, "sub-1")).thenReturn(Optional.of(existing))

        assertRejected(OidcLoginError.ACCOUNT_DISABLED) { service().provision(oidcUser("sub-1")) }
    }

    @Test
    fun `disabled user is reported as disabled even without a matching group`() {
        val existing = localOidcUser("alice", "sub-1").apply { isEnabled = false }
        `when`(userRepository.findByExternalIssuerAndExternalSubject(ISSUER, "sub-1")).thenReturn(Optional.of(existing))

        assertRejected(OidcLoginError.ACCOUNT_DISABLED) {
            service().provision(oidcUser("sub-1", mapOf("groups" to listOf("unlinked"))))
        }
    }

    @Test
    fun `group sync replaces roles with mapped roles`() {
        val operators = role("Operators", "SERVER_OPERATE")
        val existing = localOidcUser("alice", "sub-1", role("Viewer", "SERVER_VIEW"))
        `when`(authSettings.groupSyncEnabled).thenReturn(true)
        `when`(roleRepository.findDistinctByIdpGroupsIn(setOf("asm-ops", "other"))).thenReturn(listOf(operators))
        `when`(userRepository.findByExternalIssuerAndExternalSubject(ISSUER, "sub-1")).thenReturn(Optional.of(existing))
        stubSaveReturnsArgument()

        val principal = service().provision(oidcUser("sub-1", mapOf("groups" to listOf("asm-ops", "other"))))

        assertThat(existing.roles).containsExactly(operators)
        assertThat(principal.authorities.map { it.authority }).containsExactly("SERVER_OPERATE")
    }

    @Test
    fun `group sync accepts single string groups claim and creates user with mapped roles`() {
        val operators = role("Operators", "SERVER_OPERATE")
        `when`(authSettings.groupSyncEnabled).thenReturn(true)
        `when`(roleRepository.findDistinctByIdpGroupsIn(setOf("asm-ops"))).thenReturn(listOf(operators))
        stubSaveReturnsArgument()

        service().provision(oidcUser("sub-1", mapOf("preferred_username" to "alice", "groups" to "asm-ops")))

        assertThat(savedUser().roles).containsExactly(operators)
    }

    @Test
    fun `group sync without matching group rejects and creates nothing`() {
        `when`(authSettings.groupSyncEnabled).thenReturn(true)

        assertRejected(OidcLoginError.NO_MATCHING_GROUP) {
            service().provision(
                oidcUser("sub-1", mapOf("preferred_username" to "alice", "groups" to listOf("unlinked"))),
            )
        }
        verify(userRepository, never()).save(any())
    }

    @Test
    fun `group sync without groups claim rejects`() {
        `when`(authSettings.groupSyncEnabled).thenReturn(true)

        assertRejected(OidcLoginError.NO_MATCHING_GROUP) {
            service().provision(oidcUser("sub-1", mapOf("preferred_username" to "alice")))
        }
    }

    @Test
    fun `existing roles are untouched when group sync is off`() {
        val viewer = role("Viewer", "SERVER_VIEW")
        val existing = localOidcUser("alice", "sub-1", viewer)
        `when`(userRepository.findByExternalIssuerAndExternalSubject(ISSUER, "sub-1")).thenReturn(Optional.of(existing))
        stubSaveReturnsArgument()

        service().provision(oidcUser("sub-1", mapOf("groups" to listOf("anything"))))

        assertThat(existing.roles).containsExactly(viewer)
    }

    private fun service() = OidcUserProvisioningService(userRepository, roleRepository, authSettings, AuthProperties())

    private fun stubSaveReturnsArgument() {
        `when`(userRepository.save(any(User::class.java))).thenAnswer { it.getArgument(0) }
    }

    private fun savedUser(): User {
        val captor = org.mockito.ArgumentCaptor.forClass(User::class.java)
        verify(userRepository).save(captor.capture())
        return captor.value
    }

    private fun assertRejected(code: String, call: () -> Unit) {
        assertThatThrownBy(call)
            .isInstanceOfSatisfying(OAuth2AuthenticationException::class.java) {
                assertThat(it.error.errorCode).isEqualTo(code)
            }
    }

    private fun oidcUser(subject: String, claims: Map<String, Any> = emptyMap()): OidcUser {
        val token = OidcIdToken.withTokenValue("id-token")
            .issuer(ISSUER)
            .subject(subject)
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(60))
            .claims { it.putAll(claims) }
            .build()
        return DefaultOidcUser(emptyList(), token)
    }

    private fun localOidcUser(username: String, subject: String, vararg roles: Role) = User().apply {
        this.username = username
        this.authSource = AuthSource.OIDC
        this.externalIssuer = ISSUER
        this.externalSubject = subject
        this.roles = roles.toHashSet()
    }

    private fun role(name: String, vararg permissionCodes: String) = Role().apply {
        this.name = name
        this.permissions = permissionCodes.map { Permission(it, it) }.toHashSet()
    }

    companion object {
        private const val ISSUER = "https://idp.example.com"
    }
}
