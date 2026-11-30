package cz.forgottenempire.servermanager.security.oidc

import org.springframework.http.HttpStatusCode
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.http.converter.FormHttpMessageConverter
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter
import org.springframework.web.client.RestClient
import java.net.http.HttpClient
import java.time.Duration

/**
 * Token endpoint client equal to Spring Security's default, except that it speaks HTTP/1.1. Java's HttpClient
 * otherwise attempts an HTTP/2 cleartext upgrade (`Upgrade: h2c`) on `http://` token URLs, which some identity
 * providers reject (Authentik answers `400 Invalid HTTP request received.`), e.g. on internal Docker addresses.
 */
object OidcTokenResponseClient {

    fun create(): OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> {
        val http11 = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(CONNECT_TIMEOUT)
            .build()
        val requestFactory = JdkClientHttpRequestFactory(http11).apply { setReadTimeout(READ_TIMEOUT) }
        val oauth2Errors = OAuth2ErrorResponseErrorHandler()
        val restClient = RestClient.builder()
            .requestFactory(requestFactory)
            .configureMessageConverters { converters ->
                converters.addCustomConverter(FormHttpMessageConverter())
                converters.addCustomConverter(OAuth2AccessTokenResponseHttpMessageConverter())
            }
            // Spring Security still passes the handler directly (deprecated for removal in Spring 7.1); same
            // behaviour: its default handler treats every 4xx/5xx as an error
            .defaultStatusHandler(HttpStatusCode::isError) { request, response ->
                oauth2Errors.handleError(request.uri, request.method, response)
            }
            .build()
        return RestClientAuthorizationCodeTokenResponseClient().apply { setRestClient(restClient) }
    }

    // Spring Security's issuer discovery uses 30 s for both; connecting should not take that long
    private val CONNECT_TIMEOUT = Duration.ofSeconds(10)
    private val READ_TIMEOUT = Duration.ofSeconds(30)
}
