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
    fun `non-ASCII line breaks are replaced`() {
        assertThat(logSafe("a\u0085b c d")).isEqualTo("a?b?c?d")
    }

    @Test
    fun `detects control characters`() {
        assertThat(containsControlCharacters("alice\tx")).isTrue()
        assertThat(containsControlCharacters("alice.o'neil@example.com")).isFalse()
    }

    @Test
    fun `detects invisible and bidi characters used for look-alike usernames`() {
        assertThat(containsControlCharacters("admin​")).isTrue()
        assertThat(containsControlCharacters("‮nimda")).isTrue()
        assertThat(containsControlCharacters("Jürgen Ødegård")).isFalse()
    }
}
