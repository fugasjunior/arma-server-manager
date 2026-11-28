package cz.forgottenempire.servermanager.security

import cz.forgottenempire.servermanager.security.role.RoleRepository
import jakarta.annotation.PostConstruct
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/** Refuses to start with a login configuration nobody could log in with, and warns about likely lockouts. */
@Component
class AuthStartupValidator(
    private val authSettings: AuthSettings,
    private val roleRepository: RoleRepository,
) {

    @PostConstruct
    fun validate() {
        check(authSettings.localLoginEnabled || authSettings.oidcEnabled) {
            "auth.local-login-enabled=false requires a configured OIDC client registration " +
                "'${AuthSettings.OIDC_REGISTRATION_ID}' (spring.security.oauth2.client.registration." +
                "${AuthSettings.OIDC_REGISTRATION_ID}.*); otherwise nobody could log in"
        }
        if (authSettings.groupSyncEnabled && roleRepository.findAll().none { it.idpGroups.isNotEmpty() }) {
            log.warn(groupSyncWithoutLinkedRolesMessage())
        }
    }

    private fun groupSyncWithoutLinkedRolesMessage(): String {
        val fix = if (authSettings.localLoginEnabled) {
            "Log in locally and link IdP groups to roles in User Management > Roles."
        } else {
            "Re-enable local login (auth.local-login-enabled=true) to link IdP groups to roles."
        }
        return "Group sync is enabled but no role is linked to an identity provider group, " +
            "so every single sign-on login will be rejected. $fix"
    }

    companion object {
        private val log = LoggerFactory.getLogger(AuthStartupValidator::class.java)
    }
}
