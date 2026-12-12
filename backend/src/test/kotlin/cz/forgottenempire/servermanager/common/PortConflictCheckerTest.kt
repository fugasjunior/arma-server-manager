package cz.forgottenempire.servermanager.common

import cz.forgottenempire.servermanager.serverinstance.exceptions.PortAlreadyTakenException
import org.assertj.core.api.Assertions.assertThatCode
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class PortConflictCheckerTest {

    private val nativeServer = PortUsage(ServerKind.NATIVE, 1, "Arma 3", setOf(2302, 2303))
    private val additionalServer = PortUsage(ServerKind.ADDITIONAL, 1, "Garry's Mod", setOf(27015))
    private val checker =
        PortConflictChecker(
            listOf(
                RunningServerPorts {
                    listOf(nativeServer)
                },
                RunningServerPorts { listOf(additionalServer) },
            ),
        )

    @Test
    fun `additional server conflicting with running native server is refused`() {
        assertThatThrownBy { checker.requirePortsFree(ServerKind.ADDITIONAL, 2, "Minecraft", listOf(25565, 2303)) }
            .isInstanceOf(PortAlreadyTakenException::class.java)
            .hasMessage("Port conflict: Server 'Arma 3' already uses port 2303.")
    }

    @Test
    fun `native server conflicting with running additional server is refused`() {
        assertThatThrownBy { checker.requirePortsFree(ServerKind.NATIVE, 2, "DayZ", listOf(27015, 27016)) }
            .isInstanceOf(PortAlreadyTakenException::class.java)
            .hasMessage("Port conflict: Server 'Garry's Mod' already uses port 27015.")
    }

    @Test
    fun `server doesn't conflict with itself`() {
        assertThatCode { checker.requirePortsFree(ServerKind.ADDITIONAL, 1, "Garry's Mod", listOf(27015)) }
            .doesNotThrowAnyException()
    }

    @Test
    fun `same id of the other server kind is a different server`() {
        assertThatThrownBy { checker.requirePortsFree(ServerKind.ADDITIONAL, 1, "Garry's Mod", listOf(2302)) }
            .isInstanceOf(PortAlreadyTakenException::class.java)
    }

    @Test
    fun `free ports are accepted`() {
        assertThatCode { checker.requirePortsFree(ServerKind.ADDITIONAL, 2, "Minecraft", listOf(25565)) }
            .doesNotThrowAnyException()
    }
}
