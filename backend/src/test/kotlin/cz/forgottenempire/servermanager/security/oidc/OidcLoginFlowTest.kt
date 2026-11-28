package cz.forgottenempire.servermanager.security.oidc

import cz.forgottenempire.servermanager.security.user.AuthSource
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/** OIDC enabled, group sync off (default): users are created on first login without roles. */
class OidcLoginFlowTest : AbstractOidcFlowTest() {

    @Test
    fun `first SSO login creates user without roles and establishes session`() {
        val browser = newBrowser()

        val callback = browser.ssoLogin("sub-alice", mapOf("preferred_username" to "sso-alice"))

        assertThat(callback.statusCode()).isEqualTo(302)
        assertThat(callback.location()).isEqualTo("$baseUrl/")
        val me = browser.get("/api/users/me")
        assertThat(me.statusCode()).isEqualTo(200)
        assertThat(me.body()).contains("\"username\":\"sso-alice\"", "\"authSource\":\"OIDC\"", "\"permissions\":[]")
        assertThat(browser.get("/api/users").statusCode()).isEqualTo(403)

        val user = userRepository.findByUsername("sso-alice").orElseThrow()
        assertThat(user.authSource).isEqualTo(AuthSource.OIDC)
        assertThat(user.externalSubject).isEqualTo("sub-alice")
        assertThat(user.roles).isEmpty()
    }

    @Test
    fun `later login reuses user by subject and keeps original username`() {
        newBrowser().ssoLogin("sub-bob", mapOf("preferred_username" to "sso-bob"))
        val browser = newBrowser()

        browser.ssoLogin("sub-bob", mapOf("preferred_username" to "renamed-bob"))

        assertThat(browser.get("/api/users/me").body()).contains("\"username\":\"sso-bob\"")
        assertThat(userRepository.findByUsername("renamed-bob")).isEmpty()
    }

    @Test
    fun `IdP user matching an existing local username cannot take over that account`() {
        val browser = newBrowser()

        val callback = browser.ssoLogin("testuser", mapOf("preferred_username" to "testuser"))

        assertThat(callback.location()).isEqualTo("$baseUrl/login?error=username_taken")
        assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(401)
    }

    @Test
    fun `disabled SSO user is rejected`() {
        newBrowser().ssoLogin("sub-dave", mapOf("preferred_username" to "sso-dave"))
        val user = userRepository.findByUsername("sso-dave").orElseThrow()
        user.isEnabled = false
        userRepository.save(user)
        val browser = newBrowser()

        val callback = browser.ssoLogin("sub-dave", mapOf("preferred_username" to "sso-dave"))

        assertThat(callback.location()).isEqualTo("$baseUrl/login?error=account_disabled")
        assertThat(browser.get("/api/users/me").statusCode()).isEqualTo(401)
    }

    @Test
    fun `unauthenticated API call still gets JSON 401 instead of redirect to IdP`() {
        val response = newBrowser().get("/api/users/me")

        assertThat(response.statusCode()).isEqualTo(401)
        assertThat(response.location()).isEmpty()
        assertThat(response.body()).contains("UNAUTHORIZED")
    }

    @Test
    fun `login route is not replaced by Spring's generated login page`() {
        val response = newBrowser().get("/login")

        assertThat(response.statusCode()).isNotEqualTo(302)
        assertThat(response.body()).doesNotContain("Please sign in")
    }

    @Test
    fun `local form login keeps working with OIDC enabled`() {
        api().get("/api/users/me").andExpect(status().isOk)
    }
}
