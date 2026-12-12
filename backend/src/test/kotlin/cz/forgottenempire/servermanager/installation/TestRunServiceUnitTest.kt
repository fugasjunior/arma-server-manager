package cz.forgottenempire.servermanager.installation

import cz.forgottenempire.servermanager.common.PathsFactory
import cz.forgottenempire.servermanager.common.ProcessFactory
import cz.forgottenempire.servermanager.common.ProcessStopper
import cz.forgottenempire.servermanager.common.ServerType
import cz.forgottenempire.servermanager.common.SourceQuery
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.io.TempDir
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyList
import org.mockito.Mock
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.io.File
import java.nio.file.Path

@ExtendWith(MockitoExtension::class)
class TestRunServiceUnitTest {
    @Mock(stubOnly = true)
    private lateinit var processFactory: ProcessFactory

    @Mock(stubOnly = true)
    private lateinit var pathsFactory: PathsFactory

    @Mock
    private lateinit var processStopper: ProcessStopper

    @Mock(stubOnly = true)
    private lateinit var sourceQuery: SourceQuery

    @TempDir
    private lateinit var tempDir: Path

    private lateinit var outputFile: File
    private lateinit var service: TestRunService

    @BeforeEach
    fun setUp() {
        outputFile = tempDir.resolve("ARMA3_dryrun.log").toFile()
        `when`(pathsFactory.getServerPath(ServerType.ARMA3)).thenReturn(tempDir)
        `when`(pathsFactory.getServerDryRunLogFile(ServerType.ARMA3)).thenReturn(outputFile)
        `when`(pathsFactory.getServerExecutableWithFallback(ServerType.ARMA3))
            .thenReturn(tempDir.resolve("arma3server_x64").toFile())
        service = TestRunService(processFactory, pathsFactory, processStopper, sourceQuery)
    }

    @Test
    fun `crashed server fails dry run with its exit code`() {
        givenServerCrashesWith(exitCode = 139, output = "Segmentation fault")

        assertThatThrownBy { service.performServerDryRun(arma3Installation()) }
            .isInstanceOf(ServerCrashedDuringDryRunException::class.java)
            .hasMessageContaining("exit code 139")
    }

    @Test
    fun `output of previous dry run is removed before server starts`() {
        outputFile.writeText("stale output from previous run")
        var outputExistedAtStart = true
        givenServerCrashesWith(exitCode = 1, output = "fresh output") { outputExistedAtStart = it }

        assertThatThrownBy { service.performServerDryRun(arma3Installation()) }
            .isInstanceOf(ServerCrashedDuringDryRunException::class.java)
        assertThat(outputExistedAtStart).isFalse()
        assertThat(outputFile).hasContent("fresh output")
    }

    private fun givenServerCrashesWith(exitCode: Int, output: String, onStart: (outputExists: Boolean) -> Unit = {}) {
        val process = mock(Process::class.java)
        `when`(process.isAlive).thenReturn(false)
        `when`(process.exitValue()).thenReturn(exitCode)
        `when`(processFactory.startProcessWithRedirectedOutput(any(), anyList(), any())).thenAnswer {
            val file = it.getArgument<File>(2)
            onStart(file.exists())
            file.writeText(output)
            process
        }
    }

    private fun arma3Installation() = ServerInstallation().apply { type = ServerType.ARMA3 }
}
