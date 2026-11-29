package cz.forgottenempire.servermanager.common

import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException
import java.nio.file.Path

object SafePaths {

    /**
     * Resolves a user-supplied [fileName] inside [dir]. Rejects with 400 anything that would not land
     * directly in [dir] (traversal, absolute paths, subdirectories).
     */
    @JvmStatic
    fun resolveChild(dir: Path, fileName: String): Path {
        val resolved = dir.resolve(fileName).normalize()
        if (resolved.parent != dir.normalize()) {
            throw CustomUserErrorException("Invalid file name '$fileName'")
        }
        return resolved
    }
}
