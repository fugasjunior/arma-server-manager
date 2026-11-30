package cz.forgottenempire.servermanager.security.oidc

import cz.forgottenempire.servermanager.support.AbstractIntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/** Issuer discovery is deferred to the first SSO attempt: ASM and local login start while the IdP is down. */
@TestPropertySource(
    properties = [
        "spring.security.oauth2.client.registration.oidc.client-id=asm",
        "spring.security.oauth2.client.registration.oidc.client-secret=secret",
        "spring.security.oauth2.client.registration.oidc.scope=openid,profile",
        "spring.security.oauth2.client.provider.oidc.issuer-uri=http://localhost:1/unreachable",
    ],
)
class IdpUnreachableAtStartupTest : AbstractIntegrationTest() {

    @Test
    fun `application starts and still offers SSO`() {
        mockMvc.perform(get("/api/auth/config"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.oidcEnabled").value(true))
            .andExpect(jsonPath("$.localLoginEnabled").value(true))
    }

    @Test
    fun `local login works while the IdP is unreachable`() {
        api().get("/api/users/me").andExpect(status().isOk)
    }

    @Test
    fun `SSO attempt while the IdP is unreachable returns to the login page`() {
        mockMvc.perform(get("/oauth2/authorization/oidc"))
            .andExpect(status().is3xxRedirection)
            .andExpect(redirectedUrl("/login?error=sso_failed"))
    }
}
