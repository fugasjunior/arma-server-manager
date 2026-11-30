package cz.forgottenempire.servermanager.common

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class ConfiguredPathsValidatorTest {

    @TempDir
    lateinit var tempDir: Path

    private fun directories(servers: Path) =
        DirectoryProperties(servers.toString(), tempDir.resolve("mods").toString(), tempDir.resolve("logs").toString())

    private fun steamCmd(path: Path) = SteamCmdProperties(path.toString(), SteamCmdProperties.Cache("unused"))

    @Test
    fun `creates missing data directories`() {
        val servers = tempDir.resolve("nested/servers")

        ConfiguredPathsValidator(directories(servers), steamCmd(tempDir.resolve("steamcmd.sh")))

        assertThat(servers).isDirectory()
        assertThat(tempDir.resolve("mods")).isDirectory()
        assertThat(tempDir.resolve("logs")).isDirectory()
    }

    @Test
    fun `fails naming the property when a directory cannot be created`() {
        val file = Files.createFile(tempDir.resolve("not-a-directory"))

        assertThatThrownBy {
            ConfiguredPathsValidator(directories(file.resolve("servers")), steamCmd(tempDir.resolve("steamcmd.sh")))
        }.isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("directory.servers")
            .hasMessageContaining(file.resolve("servers").toString())
    }

    @Test
    fun `missing SteamCMD does not fail startup`() {
        assertThatCode {
            ConfiguredPathsValidator(directories(tempDir.resolve("servers")), steamCmd(tempDir.resolve("missing")))
        }.doesNotThrowAnyException()
    }
}
