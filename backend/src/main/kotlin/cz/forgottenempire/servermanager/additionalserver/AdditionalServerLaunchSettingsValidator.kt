package cz.forgottenempire.servermanager.additionalserver

import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException
import org.springframework.stereotype.Component
import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path

/** Guards the launch settings of additional servers, which decide what program ASM runs on the host. */
@Component
class AdditionalServerLaunchSettingsValidator(properties: AdditionalServerProperties) {
    val executableBasePath: String? = properties.executableBasePath?.takeIf { it.isNotBlank() }

    val launchSettingsEditable: Boolean get() = executableBasePath != null

    fun validate(executable: String, workingDirectory: String) {
        val basePath = executableBasePath
            ?: throw CustomUserErrorException(
                "Launch settings of additional servers can't be changed from the UI. " +
                    "Set additional-servers.executable-base-path to allow it.",
            )
        validateExecutable(toAbsolutePath(executable, "Executable"), realPathOf(basePath))
        validateWorkingDirectory(toAbsolutePath(workingDirectory, "Working directory"))
    }

    private fun validateExecutable(executable: Path, basePath: Path) {
        val realExecutable = try {
            executable.toRealPath()
        } catch (_: IOException) {
            throw CustomUserErrorException("Executable '$executable' doesn't exist")
        }
        if (!realExecutable.startsWith(basePath)) {
            throw CustomUserErrorException("Executable must be located in '$basePath'")
        }
        if (!Files.isRegularFile(realExecutable) || !Files.isExecutable(realExecutable)) {
            throw CustomUserErrorException("'$executable' isn't an executable file")
        }
    }

    private fun validateWorkingDirectory(workingDirectory: Path) {
        if (!Files.isDirectory(workingDirectory)) {
            throw CustomUserErrorException("Working directory '$workingDirectory' doesn't exist")
        }
    }

    private fun realPathOf(basePath: String): Path = try {
        Path.of(basePath).toRealPath()
    } catch (_: IOException) {
        throw CustomUserErrorException("Configured additional-servers.executable-base-path '$basePath' doesn't exist")
    }

    private fun toAbsolutePath(path: String, label: String): Path {
        val parsed = try {
            Path.of(path)
        } catch (_: InvalidPathException) {
            throw CustomUserErrorException("$label '$path' isn't a valid path")
        }
        if (!parsed.isAbsolute) {
            throw CustomUserErrorException("$label must be an absolute path")
        }
        return parsed
    }
}
