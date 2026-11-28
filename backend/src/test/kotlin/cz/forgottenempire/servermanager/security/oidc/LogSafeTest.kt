package cz.forgottenempire.servermanager.security.oidc

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class LogSafeTest {

    @Test
    fun `control characters are replaced so values cannot forge log lines`() {
        assertThat(logSafe("alice\r\n2026-11-28 WARN forged")).isEqualTo("alice??2026-11-28 WARN forged")
        assertThat(logSafe(listOf("grp\nx"))).isEqualTo("[grp?x]")
        assertThat(logSafe(null)).isEqualTo("null")
    }

    @Test
    fun `detects control characters`() {
        assertThat(containsControlCharacters("alice\tx")).isTrue()
        assertThat(containsControlCharacters("alice.o'neil@example.com")).isFalse()
    }
}
