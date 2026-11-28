package cz.forgottenempire.servermanager.security.oidc

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.core.AuthenticationException
import org.springframework.security.oauth2.core.OAuth2AuthenticationException
import org.springframework.security.web.authentication.AuthenticationFailureHandler
import org.springframework.stereotype.Component

/** Redirects failed single sign-on attempts back to the SPA login page with a known error code. */
@Component
class OidcLoginFailureHandler : AuthenticationFailureHandler {

    override fun onAuthenticationFailure(
        request: HttpServletRequest,
        response: HttpServletResponse,
        exception: AuthenticationException,
    ) {
        val code = (exception as? OAuth2AuthenticationException)?.error?.errorCode
            ?.takeIf { it in OidcLoginError.KNOWN_CODES }
            ?: OidcLoginError.SSO_FAILED
        log.warn("Single sign-on login failed ({}): {}", code, exception.message)
        response.sendRedirect("${request.contextPath}/login?error=$code")
    }

    companion object {
        private val log = LoggerFactory.getLogger(OidcLoginFailureHandler::class.java)
    }
}
