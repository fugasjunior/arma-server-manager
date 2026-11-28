package cz.forgottenempire.servermanager.security

import cz.forgottenempire.servermanager.security.role.Role
import cz.forgottenempire.servermanager.security.role.RoleRepository
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension

@ExtendWith(MockitoExtension::class)
class AuthStartupValidatorTest {

    @Mock
    private lateinit var authSettings: AuthSettings

    @Mock
    private lateinit var roleRepository: RoleRepository

    @InjectMocks
    private lateinit var validator: AuthStartupValidator

    @Test
    fun `default local login is valid and skips the role check`() {
        `when`(authSettings.localLoginEnabled).thenReturn(true)

        assertThatCode { validator.validate() }.doesNotThrowAnyException()
        verify(roleRepository, never()).findAll()
    }

    @Test
    fun `local login disabled without OIDC fails startup`() {
        `when`(authSettings.localLoginEnabled).thenReturn(false)
        `when`(authSettings.oidcEnabled).thenReturn(false)

        assertThatThrownBy { validator.validate() }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("nobody could log in")
    }

    @Test
    fun `local login disabled with OIDC is valid`() {
        `when`(authSettings.localLoginEnabled).thenReturn(false)
        `when`(authSettings.oidcEnabled).thenReturn(true)

        assertThatCode { validator.validate() }.doesNotThrowAnyException()
    }

    @Test
    fun `group sync without any linked role is checked even with local login and only warns`() {
        `when`(authSettings.localLoginEnabled).thenReturn(true)
        `when`(authSettings.groupSyncEnabled).thenReturn(true)
        `when`(roleRepository.findAll()).thenReturn(listOf(Role()))

        assertThatCode { validator.validate() }.doesNotThrowAnyException()
        verify(roleRepository).findAll()
    }
}
