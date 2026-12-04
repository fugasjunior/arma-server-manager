package cz.forgottenempire.servermanager.security.oidc

import cz.forgottenempire.servermanager.security.AuthProperties
import cz.forgottenempire.servermanager.security.AuthSettings
import cz.forgottenempire.servermanager.security.role.Role
import cz.forgottenempire.servermanager.security.role.RoleRepository
import cz.forgottenempire.servermanager.security.user.AuthSource
import cz.forgottenempire.servermanager.security.user.User
import cz.forgottenempire.servermanager.security.user.UserRepository
import org.slf4j.LoggerFactory
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Maps an authenticated OIDC user onto a local ASM user. Identity is always (issuer, subject);
 * users are created on first login and, with group sync enabled, their roles follow IdP groups.
 */
@Service
class OidcUserProvisioningService(
    private val userRepository: UserRepository,
    private val roleRepository: RoleRepository,
    private val authSettings: AuthSettings,
    private val authProperties: AuthProperties,
) {

    @Transactional
    fun provision(oidcUser: OidcUser): LocalOidcUser {
        val issuer = oidcUser.issuer.toString()
        val subject = requireNotNull(oidcUser.subject) { "OIDC ID token has no 'sub' claim" }
        val existing = userRepository.findByExternalIssuerAndExternalSubject(issuer, subject).orElse(null)
        if (existing != null && !existing.isEnabled) {
            OidcLoginError.reject(OidcLoginError.ACCOUNT_DISABLED, "User '${existing.username}' is disabled")
        }
        // Resolved before any account is created: without a matching group, no account is created at all
        val mappedRoles = if (authSettings.groupSyncEnabled) resolveMappedRoles(oidcUser) else null

        val user = existing ?: createUser(oidcUser, issuer, subject)
        if (mappedRoles != null) {
            user.roles = mappedRoles.toHashSet()
        }

        val saved = userRepository.save(user)
        return LocalOidcUser(saved.username, saved.permissionCodes.map(::SimpleGrantedAuthority), oidcUser)
    }

    private fun resolveMappedRoles(oidcUser: OidcUser): List<Role> {
        val groups = extractGroups(oidcUser.claims[authProperties.oidc.groupsClaim])
        val roles = if (groups.isEmpty()) emptyList() else roleRepository.findDistinctByIdpGroupsIn(groups)
        if (roles.isEmpty()) {
            OidcLoginError.reject(
                OidcLoginError.NO_MATCHING_GROUP,
                "None of the user's groups ${logSafe(groups)} is linked to an ASM role",
            )
        }
        return roles
    }

    private fun extractGroups(claim: Any?): Set<String> = when (claim) {
        is Collection<*> -> claim.filterNotNull().map { it.toString() }.toSet()
        is String -> setOf(claim)
        else -> emptySet()
    }

    private fun createUser(oidcUser: OidcUser, issuer: String, subject: String): User {
        val username = resolveUsername(oidcUser)
        if (username.length !in USERNAME_LENGTH || containsControlCharacters(username)) {
            OidcLoginError.reject(
                OidcLoginError.INVALID_USERNAME,
                "Username '${logSafe(username)}' must be 3-64 characters without control characters",
            )
        }
        if (userRepository.existsByUsername(username)) {
            OidcLoginError.reject(OidcLoginError.USERNAME_TAKEN, "Username '$username' is already taken")
        }
        log.info("Creating single sign-on user '{}' (issuer {}, subject {})", username, issuer, logSafe(subject))
        return User().apply {
            this.username = username
            this.authSource = AuthSource.OIDC
            this.externalIssuer = issuer
            this.externalSubject = subject
        }
    }

    private fun resolveUsername(oidcUser: OidcUser): String =
        listOf(oidcUser.getClaimAsString(authProperties.oidc.usernameClaim), oidcUser.email, oidcUser.subject)
            .firstOrNull { !it.isNullOrBlank() }!!
            .trim()

    companion object {
        private val log = LoggerFactory.getLogger(OidcUserProvisioningService::class.java)
        private val USERNAME_LENGTH = 3..64
    }
}
