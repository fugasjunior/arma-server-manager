package cz.forgottenempire.servermanager.security.oidc

import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService
import org.springframework.security.oauth2.core.oidc.user.OidcUser
import org.springframework.stereotype.Component

/** Loads the OIDC user via Spring's default service, then binds it to a local ASM user. */
@Component
class LocalOidcUserService(
    private val provisioningService: OidcUserProvisioningService,
) : OAuth2UserService<OidcUserRequest, OidcUser> {

    private val delegate = OidcUserService()

    override fun loadUser(userRequest: OidcUserRequest): OidcUser =
        provisioningService.provision(delegate.loadUser(userRequest))
}
