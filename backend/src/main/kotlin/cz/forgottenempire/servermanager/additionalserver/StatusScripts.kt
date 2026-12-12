package cz.forgottenempire.servermanager.additionalserver

import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException
import org.springframework.stereotype.Component
import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path

/**
 * The status scripts admins put into the `status-queries` directory inside the executable base path. Every
 * executable file directly in it can be chosen as a server's status query.
 */
@Component
class StatusScripts(private val launchSettingsValidator: AdditionalServerLaunchSettingsValidator) {

    /** File names of the usable scripts, sorted; empty without a base path or directory. */
    fun list(): List<String> {
        val directory = realDirectoryOrNull() ?: return emptyList()
        return Files.list(directory).use { files ->
            files.map { it.fileName.toString() }
                .filter { resolveIn(directory, it) != null }
                .sorted()
                .toList()
        }
    }

    /** The script's real path; throws [CustomUserErrorException] unless [name] is a usable script. */
    fun resolve(name: String): Path {
        val directory = directory()
            ?: throw CustomUserErrorException(
                "Status scripts can't be used. Set additional-servers.executable-base-path to allow them.",
            )
        if (!isPlainFileName(name)) {
            throw CustomUserErrorException("Status script '$name' must be a file name, not a path")
        }
        val realDirectory = realDirectoryOrNull()
            ?: throw CustomUserErrorException("Status script directory '$directory' doesn't exist")
        return resolveIn(realDirectory, name)
            ?: throw CustomUserErrorException("Status script '$name' isn't an executable file in '$directory'")
    }

    private fun directory(): Path? = launchSettingsValidator.executableBasePath?.let { Path.of(it, DIRECTORY_NAME) }

    private fun realDirectoryOrNull(): Path? = try {
        directory()?.toRealPath()?.takeIf { Files.isDirectory(it) }
    } catch (_: IOException) {
        null
    }

    /** Null unless the script is an executable regular file that, symlinks resolved, stays in [realDirectory]. */
    private fun resolveIn(realDirectory: Path, name: String): Path? {
        val script = try {
            realDirectory.resolve(name).toRealPath()
        } catch (_: IOException) {
            return null
        } catch (_: InvalidPathException) {
            return null
        }
        val usable = script.parent == realDirectory && Files.isRegularFile(script) && Files.isExecutable(script)
        return script.takeIf { usable }
    }

    private fun isPlainFileName(name: String) =
        name.isNotBlank() && name != "." && name != ".." && '/' !in name && '\\' !in name

    companion object {
        const val DIRECTORY_NAME = "status-queries"
    }
}
