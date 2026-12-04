package cz.forgottenempire.servermanager.security.oidc

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/** Advanced setup: local login disabled, single sign-on is the only way in. */
@TestPropertySource(properties = ["auth.local-login-enabled=false"])
class LocalLoginDisabledFlowTest : AbstractOidcFlowTest() {

    @Test
    fun `auth config reports only single sign-on`() {
        mockMvc.perform(get("/api/auth/config"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.localLoginEnabled").value(false))
            .andExpect(jsonPath("$.oidcEnabled").value(true))
    }

    @Test
    fun `valid local credentials no longer authenticate`() {
        val result = mockMvc.perform(
            post("/api/login")
                .param("username", "testuser")
                .param("password", "testpassword")
                .with(csrf()),
        ).andReturn()

        assertThat(result.response.status).isNotEqualTo(200)
        val session = result.request.getSession(false)
        val meStatus = if (session == null) {
            401
        } else {
            mockMvc.perform(
                get("/api/users/me").session(session as org.springframework.mock.web.MockHttpSession),
            ).andReturn().response.status
        }
        assertThat(meStatus).isEqualTo(401)
    }

    @Test
    fun `single sign-on still works`() {
        val browser = newBrowser()

        val callback = browser.ssoLogin("sub-ivy", mapOf("preferred_username" to "sso-ivy"))

        assertThat(callback.location()).isEqualTo("/")
        assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(200)
    }
}
