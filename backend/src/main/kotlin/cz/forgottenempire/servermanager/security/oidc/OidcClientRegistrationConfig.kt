package cz.forgottenempire.servermanager.security.oidc

import cz.forgottenempire.servermanager.security.AuthSettings
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientProperties
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientPropertiesMapper
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment

/**
 * Replaces Spring Boot's eagerly resolved client registration repository (which fails startup when the
 * issuer is unreachable) with a lazy one. Active only when the `oidc` registration is configured.
 */
@Configuration
class OidcClientRegistrationConfig {

    @Bean
    @ConditionalOnProperty(prefix = "spring.security.oauth2.client.registration.oidc", name = ["client-id"])
    fun oidcClientRegistrationRepository(environment: Environment): LazyOidcClientRegistrationRepository {
        // Bound and validated now, so configuration mistakes still fail fast; only discovery is deferred.
        val properties = Binder.get(environment)
            .bind("spring.security.oauth2.client", OAuth2ClientProperties::class.java)
            .get()
            .apply { validate() }
        return LazyOidcClientRegistrationRepository(resolve = {
            OAuth2ClientPropertiesMapper(properties).asClientRegistrations().getValue(AuthSettings.OIDC_REGISTRATION_ID)
        })
    }
}
