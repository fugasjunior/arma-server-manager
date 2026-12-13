package cz.forgottenempire.servermanager.additionalserver

import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.DisabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

@DisabledOnOs(OS.WINDOWS, disabledReason = "Relies on POSIX executable permissions")
class StatusScriptsTest {

    @TempDir
    private lateinit var basePath: Path

    private val scriptsDirectory: Path get() = basePath.resolve(StatusScripts.DIRECTORY_NAME)

    @Test
    fun `lists executable files sorted, skipping other files and directories`() {
        givenScript("quake3.sh")
        givenScript("minecraft-java.sh")
        Files.writeString(scriptsDirectory.resolve("README.md"), "not executable")
        Files.createDirectory(scriptsDirectory.resolve("gamedig"))

        assertThat(statusScripts().list()).containsExactly("minecraft-java.sh", "quake3.sh")
    }

    @Test
    fun `lists nothing without the directory`() {
        assertThat(statusScripts().list()).isEmpty()
    }

    @Test
    fun `lists nothing and resolves nothing without a base path`() {
        val scripts = StatusScripts(AdditionalServerLaunchSettingsValidator(AdditionalServerProperties(null)))

        assertThat(scripts.list()).isEmpty()
        assertThatThrownBy { scripts.resolve("quake3.sh") }
            .isInstanceOf(CustomUserErrorException::class.java)
            .hasMessageContaining("additional-servers.executable-base-path")
    }

    @Test
    fun `resolves a script to its real path`() {
        val script = givenScript("quake3.sh")

        assertThat(statusScripts().resolve("quake3.sh")).isEqualTo(script.toRealPath())
    }

    @Test
    fun `rejects names that are paths`() {
        givenScript("quake3.sh")

        for (name in listOf("../quake3.sh", "sub/quake3.sh", ".", "..", "", " ")) {
            assertThatThrownBy { statusScripts().resolve(name) }
                .`as`(name)
                .isInstanceOf(CustomUserErrorException::class.java)
        }
    }

    @Test
    fun `rejects missing and non-executable files`() {
        givenScript("quake3.sh")
        Files.writeString(scriptsDirectory.resolve("notes.txt"), "text")

        assertThatThrownBy { statusScripts().resolve("missing.sh") }.isInstanceOf(CustomUserErrorException::class.java)
        assertThatThrownBy { statusScripts().resolve("notes.txt") }.isInstanceOf(CustomUserErrorException::class.java)
    }

    @Test
    fun `rejects and doesn't list symlinks pointing outside the directory`() {
        Files.createDirectories(scriptsDirectory)
        val outside = Files.writeString(basePath.resolve("outside.sh"), "#!/bin/sh\n")
        outside.toFile().setExecutable(true)
        Files.createSymbolicLink(scriptsDirectory.resolve("escape.sh"), outside)

        assertThat(statusScripts().list()).isEmpty()
        assertThatThrownBy { statusScripts().resolve("escape.sh") }.isInstanceOf(CustomUserErrorException::class.java)
    }

    private fun statusScripts() =
        StatusScripts(AdditionalServerLaunchSettingsValidator(AdditionalServerProperties(basePath.toString())))

    private fun givenScript(name: String): Path {
        Files.createDirectories(scriptsDirectory)
        val script = Files.writeString(scriptsDirectory.resolve(name), "#!/bin/sh\necho '{}'\n")
        script.toFile().setExecutable(true)
        return script
    }
}
