package cz.forgottenempire.servermanager.steamcmd

import cz.forgottenempire.servermanager.common.PathsFactory
import cz.forgottenempire.servermanager.common.ServerType
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * SteamCMD keeps a list of installed workshop items in `appworkshop_<appId>.acf` and reuses data from their files
 * when downloading. An item whose folder was deleted but which is still listed there can make unrelated downloads
 * fail with "Missing game files", so such items are removed from the file before each workshop download.
 *
 * Relies on the tab-indented layout SteamCMD writes; a file in any other layout is left unchanged. Must only run
 * while no SteamCMD process is running, as SteamCMD rewrites the file on exit.
 */
@Component
class WorkshopAcfPruner(private val pathsFactory: PathsFactory) {
    fun pruneItemsMissingOnDisk(serverType: ServerType) {
        val acfPath = pathsFactory.getWorkshopAcfPath(serverType)
        if (Files.notExists(acfPath)) return
        try {
            prune(acfPath, pathsFactory.getModsPath(serverType))
        } catch (e: IOException) {
            log.warn("Could not remove stale workshop items from {}", acfPath, e)
        }
    }

    private fun prune(acfPath: Path, modsPath: Path) {
        val removedItemIds = sortedSetOf<String>()
        val pruned =
            ITEM_BLOCK.replace(Files.readString(acfPath)) { block ->
                val itemId = block.groupValues[1]
                if (Files.exists(modsPath.resolve(itemId))) {
                    block.value
                } else {
                    removedItemIds += itemId
                    ""
                }
            }
        if (removedItemIds.isEmpty()) return

        writeAtomically(acfPath, pruned)
        log.info("Removed workshop items with no folder on disk from {}: {}", acfPath, removedItemIds)
    }

    private fun writeAtomically(target: Path, content: String) {
        val temp = target.resolveSibling("${target.fileName}.tmp")
        Files.writeString(temp, content)
        Files.move(temp, target, REPLACE_EXISTING, ATOMIC_MOVE)
    }

    companion object {
        private val log = LoggerFactory.getLogger(WorkshopAcfPruner::class.java)

        /**
         * An installed workshop item: a numeric ID at two tabs of indentation (directly inside
         * WorkshopItemsInstalled or WorkshopItemDetails), followed by its block.
         */
        private val ITEM_BLOCK =
            Regex(
                """^\t\t"(\d+)"\R""" + // item ID
                    """\t\t\{\R""" + // opening brace
                    """(?:\t\t\t.*\R)*""" + // the item's fields, indented deeper
                    """\t\t\}\R""", // closing brace
                RegexOption.MULTILINE,
            )
    }
}
