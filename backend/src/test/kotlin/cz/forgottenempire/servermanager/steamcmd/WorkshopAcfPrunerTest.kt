package cz.forgottenempire.servermanager.steamcmd

import cz.forgottenempire.servermanager.common.PathsFactory
import cz.forgottenempire.servermanager.common.ServerType
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

private const val PRESENT_ID = 450814997L
private const val DELETED_ID = 3375788189L

class WorkshopAcfPrunerTest {
    @TempDir
    private lateinit var tempDir: Path

    private lateinit var pathsFactory: PathsFactory
    private lateinit var pruner: WorkshopAcfPruner
    private lateinit var acfPath: Path

    @BeforeEach
    fun setUp() {
        pathsFactory =
            PathsFactory(
                tempDir.resolve("servers").toString(),
                tempDir.resolve("mods").toString(),
                tempDir.resolve("logs").toString(),
                "/steamcmd/steamcmd",
                "/steamcmd/cache.json",
            )
        pruner = WorkshopAcfPruner(pathsFactory)
        acfPath = pathsFactory.getWorkshopAcfPath(ServerType.ARMA3)
        Files.createDirectories(pathsFactory.getModInstallationPath(PRESENT_ID, ServerType.ARMA3))
    }

    @Test
    fun `removes items without a folder from both sections and keeps the rest unchanged`() {
        Files.writeString(acfPath, acfWithItems(PRESENT_ID, DELETED_ID))

        pruner.pruneItemsMissingOnDisk(ServerType.ARMA3)

        assertThat(Files.readString(acfPath)).isEqualTo(acfWithItems(PRESENT_ID))
    }

    @Test
    fun `keeps Windows line endings`() {
        Files.writeString(acfPath, acfWithItems(PRESENT_ID, DELETED_ID).replace("\n", "\r\n"))

        pruner.pruneItemsMissingOnDisk(ServerType.ARMA3)

        assertThat(Files.readString(acfPath)).isEqualTo(acfWithItems(PRESENT_ID).replace("\n", "\r\n"))
    }

    @Test
    fun `does not rewrite the file when all items have a folder`() {
        val original = acfWithItems(PRESENT_ID).replace("\t\t\"", " \"")
        Files.writeString(acfPath, original)

        pruner.pruneItemsMissingOnDisk(ServerType.ARMA3)

        assertThat(Files.readString(acfPath)).isEqualTo(original)
    }

    @Test
    fun `does nothing when the file does not exist`() {
        pruner.pruneItemsMissingOnDisk(ServerType.ARMA3)

        assertThat(acfPath).doesNotExist()
    }

    @Test
    fun `leaves a file with an unexpected layout unchanged`() {
        val indentedWithSpaces = acfWithItems(PRESENT_ID, DELETED_ID).replace("\t", "    ")
        Files.writeString(acfPath, indentedWithSpaces)

        pruner.pruneItemsMissingOnDisk(ServerType.ARMA3)

        assertThat(Files.readString(acfPath)).isEqualTo(indentedWithSpaces)
    }

    private fun acfWithItems(vararg ids: Long): String {
        val installed =
            ids.joinToString("") {
                "\t\t\"$it\"\n\t\t{\n\t\t\t\"size\"\t\t\"628454\"\n\t\t\t\"timeupdated\"\t\t\"1525975269\"\n" +
                    "\t\t\t\"manifest\"\t\t\"2107160696969528608\"\n\t\t}\n"
            }
        val details =
            ids.joinToString("") {
                "\t\t\"$it\"\n\t\t{\n\t\t\t\"manifest\"\t\t\"2107160696969528608\"\n" +
                    "\t\t\t\"timeupdated\"\t\t\"1525975269\"\n\t\t\t\"latest_manifest\"\t\t\"2107160696969528608\"\n\t\t}\n"
            }
        return "\"AppWorkshop\"\n{\n\t\"appid\"\t\t\"107410\"\n\t\"NeedsUpdate\"\t\t\"0\"\n" +
            "\t\"WorkshopItemsInstalled\"\n\t{\n$installed\t}\n" +
            "\t\"WorkshopItemDetails\"\n\t{\n$details\t}\n}\n"
    }
}
