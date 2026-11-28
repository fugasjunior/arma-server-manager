package cz.forgottenempire.servermanager.security.oidc

import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.http.converter.FormHttpMessageConverter
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter
import org.springframework.web.client.RestClient
import java.net.http.HttpClient

/**
 * Token endpoint client equal to Spring Security's default, except that it speaks HTTP/1.1. Java's HttpClient
 * otherwise attempts an HTTP/2 cleartext upgrade (`Upgrade: h2c`) on `http://` token URLs, which some identity
 * providers reject (Authentik answers `400 Invalid HTTP request received.`), e.g. on internal Docker addresses.
 */
object OidcTokenResponseClient {

    fun create(): OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> {
        val http11 = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()
        val restClient = RestClient.builder()
            .requestFactory(JdkClientHttpRequestFactory(http11))
            .configureMessageConverters { converters ->
                converters.addCustomConverter(FormHttpMessageConverter())
                converters.addCustomConverter(OAuth2AccessTokenResponseHttpMessageConverter())
            }
            .defaultStatusHandler(OAuth2ErrorResponseErrorHandler())
            .build()
        return RestClientAuthorizationCodeTokenResponseClient().apply { setRestClient(restClient) }
    }
}
