package cz.forgottenempire.servermanager.security.user

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.security.core.userdetails.UsernameNotFoundException
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class JpaUserDetailsServiceTest {

    @Mock
    private lateinit var userRepository: UserRepository

    @InjectMocks
    private lateinit var service: JpaUserDetailsService

    @Test
    fun `loads local user`() {
        `when`(userRepository.findByUsername("alice")).thenReturn(Optional.of(user("alice", AuthSource.LOCAL, "hash")))

        val details = service.loadUserByUsername("alice")

        assertThat(details.username).isEqualTo("alice")
        assertThat(details.password).isEqualTo("hash")
    }

    @Test
    fun `rejects OIDC user so it cannot use the login form`() {
        `when`(userRepository.findByUsername("bob")).thenReturn(Optional.of(user("bob", AuthSource.OIDC, null)))

        assertThatThrownBy { service.loadUserByUsername("bob") }
            .isInstanceOf(UsernameNotFoundException::class.java)
    }

    private fun user(username: String, source: AuthSource, passwordHash: String?) = User().apply {
        this.username = username
        this.authSource = source
        this.passwordHash = passwordHash
    }
}
