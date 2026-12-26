package cz.forgottenempire.servermanager.steamcmd

import cz.forgottenempire.servermanager.api.model.SessionStatus
import cz.forgottenempire.servermanager.common.PathsFactory
import cz.forgottenempire.servermanager.common.ProcessFactory
import cz.forgottenempire.servermanager.steamauth.SteamAuth
import cz.forgottenempire.servermanager.steamauth.SteamAuthService
import cz.forgottenempire.servermanager.steamauth.SteamLoginService
import cz.forgottenempire.servermanager.steamauth.SteamSessionStatusHolder
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyList
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.io.File

private const val USERNAME = "username"

@ExtendWith(MockitoExtension::class)
class SteamSessionProbeServiceUnitTest {

    @Mock(stubOnly = true)
    private lateinit var steamAuthService: SteamAuthService

    @Mock(stubOnly = true)
    private lateinit var loginService: SteamLoginService

    @Mock(stubOnly = true)
    private lateinit var steamCmdService: SteamCmdService

    @Mock(stubOnly = true)
    private lateinit var processFactory: ProcessFactory

    @Mock(stubOnly = true)
    private lateinit var pathsFactory: PathsFactory

    @Mock(stubOnly = true)
    private lateinit var process: Process

    private val sessionStatusHolder = SteamSessionStatusHolder()

    private lateinit var probeService: SteamSessionProbeService

    @BeforeEach
    fun setUp() {
        `when`(steamAuthService.isAuthConfigured()).thenReturn(true)
        `when`(steamAuthService.getAuthAccount()).thenReturn(SteamAuth(username = USERNAME))
        `when`(pathsFactory.getSteamCmdExecutable()).thenReturn(File("/usr/bin/steamcmd"))
        `when`(processFactory.startProcessWithUnbufferedOutput(any(), anyList())).thenReturn(process)
        `when`(process.waitFor(anyLong(), any())).thenReturn(true)
        probeService = SteamSessionProbeService(
            steamAuthService,
            loginService,
            steamCmdService,
            sessionStatusHolder,
            processFactory,
            pathsFactory,
        )
    }

    @Test
    fun `when cached login succeeds, then session is ACTIVE`() {
        givenSteamCmdOutputs("Logging in user '$USERNAME' [U:1:0] to Steam Public...OK")

        probeService.probe()

        assertThat(sessionStatusHolder.status).isEqualTo(SessionStatus.ACTIVE)
    }

    @Test
    fun `when post-logon notice is printed before the login OK, then session is ACTIVE`() {
        givenSteamCmdOutputs(
            "Logging in user '$USERNAME' [U:1:0] to Steam Public...Waiting for compat in post-logon took: 0.012115sOK",
        )

        probeService.probe()

        assertThat(sessionStatusHolder.status).isEqualTo(SessionStatus.ACTIVE)
    }

    @Test
    fun `when cached login fails, then session is EXPIRED`() {
        givenSteamCmdOutputs(
            "Logging in user '$USERNAME' [U:1:0] to Steam Public...\n" +
                "ERROR (Cached credentials not found)",
        )

        probeService.probe()

        assertThat(sessionStatusHolder.status).isEqualTo(SessionStatus.EXPIRED)
    }

    private fun givenSteamCmdOutputs(output: String) {
        `when`(process.inputStream).thenReturn(output.byteInputStream())
    }
}
