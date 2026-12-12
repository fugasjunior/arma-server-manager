package cz.forgottenempire.servermanager.additionalserver

import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.DisabledOnOs
import org.junit.jupiter.api.condition.OS
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class AdditionalServerLaunchSettingsValidatorTest {

    @TempDir
    lateinit var tempDir: Path

    private lateinit var baseDir: Path
    private lateinit var workingDir: Path
    private lateinit var validator: AdditionalServerLaunchSettingsValidator

    @BeforeEach
    fun setUp() {
        baseDir = Files.createDirectories(tempDir.resolve("scripts"))
        workingDir = Files.createDirectories(tempDir.resolve("server"))
        validator = AdditionalServerLaunchSettingsValidator(AdditionalServerProperties(baseDir.toString()))
    }

    @Test
    fun `executable inside base path is accepted`() {
        val script = executableFile(baseDir.resolve("start.sh"))

        assertThatCode { validator.validate(script.toString(), workingDir.toString()) }.doesNotThrowAnyException()
    }

    @Test
    fun `executable in nested directory of base path is accepted`() {
        val script = executableFile(Files.createDirectories(baseDir.resolve("gmod")).resolve("ttt.sh"))

        assertThatCode { validator.validate(script.toString(), workingDir.toString()) }.doesNotThrowAnyException()
    }

    @Test
    fun `unset base path disables launch settings`() {
        val unset = AdditionalServerLaunchSettingsValidator(AdditionalServerProperties(" "))

        assertThat(unset.launchSettingsEditable).isFalse()
        assertThat(unset.executableBasePath).isNull()
        assertRejected(unset, baseDir.resolve("start.sh"), "can't be changed from the UI")
    }

    @Test
    fun `executable outside base path is rejected`() {
        val outside = executableFile(tempDir.resolve("outside.sh"))

        assertRejected(validator, outside, "must be located in")
    }

    @Test
    fun `dot-dot escape from base path is rejected`() {
        executableFile(tempDir.resolve("outside.sh"))

        assertRejected(validator, baseDir.resolve("../outside.sh"), "must be located in")
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    fun `symlink inside base path pointing outside is rejected`() {
        val outside = executableFile(tempDir.resolve("outside.sh"))
        val link = Files.createSymbolicLink(baseDir.resolve("link.sh"), outside)

        assertRejected(validator, link, "must be located in")
    }

    @Test
    fun `missing executable is rejected`() {
        assertRejected(validator, baseDir.resolve("missing.sh"), "doesn't exist")
    }

    @Test
    fun `directory as executable is rejected`() {
        assertRejected(validator, Files.createDirectories(baseDir.resolve("dir")), "isn't an executable file")
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    fun `file without execute permission is rejected`() {
        val script = Files.writeString(baseDir.resolve("start.sh"), "#!/bin/sh")

        assertRejected(validator, script, "isn't an executable file")
    }

    @Test
    fun `relative executable is rejected`() {
        assertThatThrownBy { validator.validate("start.sh", workingDir.toString()) }
            .isInstanceOf(CustomUserErrorException::class.java)
            .hasMessageContaining("must be an absolute path")
    }

    @Test
    fun `missing working directory is rejected`() {
        val script = executableFile(baseDir.resolve("start.sh"))

        assertThatThrownBy { validator.validate(script.toString(), tempDir.resolve("missing").toString()) }
            .isInstanceOf(CustomUserErrorException::class.java)
            .hasMessageContaining("Working directory")
    }

    @Test
    fun `missing base path is reported as configuration problem`() {
        val misconfigured = AdditionalServerLaunchSettingsValidator(
            AdditionalServerProperties(tempDir.resolve("missing-base").toString()),
        )

        assertRejected(misconfigured, baseDir.resolve("start.sh"), "executable-base-path")
    }

    private fun assertRejected(validator: AdditionalServerLaunchSettingsValidator, executable: Path, message: String) {
        assertThatThrownBy { validator.validate(executable.toString(), workingDir.toString()) }
            .isInstanceOf(CustomUserErrorException::class.java)
            .hasMessageContaining(message)
    }

    private fun executableFile(path: Path): Path {
        Files.writeString(path, "#!/bin/sh")
        path.toFile().setExecutable(true)
        return path
    }
}
