package cz.forgottenempire.servermanager.common

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * Fails startup when a data directory can't be used, instead of failing on the first install or server start.
 * A missing SteamCMD only warns: the web app stays usable, and dev/test setups often have none.
 */
@Component
class ConfiguredPathsValidator(directories: DirectoryProperties, steamCmd: SteamCmdProperties) {
    private val log = LoggerFactory.getLogger(ConfiguredPathsValidator::class.java)

    init {
        ensureWritableDirectory("directory.servers", directories.servers)
        ensureWritableDirectory("directory.mods", directories.mods)
        ensureWritableDirectory("directory.logs", directories.logs)
        warnIfSteamCmdMissing(steamCmd.path)
    }

    private fun ensureWritableDirectory(property: String, value: String) {
        val dir = Path.of(value)
        try {
            Files.createDirectories(dir)
        } catch (e: IOException) {
            throw IllegalStateException("$property: cannot create directory '$value' ($e)", e)
        }
        check(Files.isWritable(dir)) { "$property: directory '$value' is not writable by the application user" }
    }

    private fun warnIfSteamCmdMissing(value: String) {
        if (!Files.isExecutable(Path.of(value))) {
            log.warn(
                "steamcmd.path: no executable SteamCMD at '{}'. Installing and updating servers and mods will fail " +
                    "until it is available.",
                value,
            )
        }
    }
}
