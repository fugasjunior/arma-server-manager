package cz.forgottenempire.servermanager.security

import cz.forgottenempire.servermanager.api.AuthApi
import cz.forgottenempire.servermanager.api.model.AuthConfigDto
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController

@RestController
class AuthConfigController(private val authSettings: AuthSettings) : AuthApi {

    override fun getAuthConfig(): ResponseEntity<AuthConfigDto> {
        val dto = AuthConfigDto()
            .localLoginEnabled(authSettings.localLoginEnabled)
            .oidcEnabled(authSettings.oidcEnabled)
        if (authSettings.oidcEnabled) {
            dto.oidcDisplayName(authSettings.oidcDisplayName)
                .oidcLoginUrl(AuthSettings.OIDC_LOGIN_URL)
        }
        return ResponseEntity.ok(dto)
    }
}
