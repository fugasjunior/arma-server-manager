package cz.forgottenempire.servermanager.installation;

import com.ibasco.agql.protocols.valve.source.query.SourceQueryClient;
import com.ibasco.agql.protocols.valve.source.query.info.SourceQueryInfoResponse;
import com.ibasco.agql.protocols.valve.source.query.info.SourceServer;
import cz.forgottenempire.servermanager.common.PathsFactory;
import cz.forgottenempire.servermanager.common.ProcessFactory;
import cz.forgottenempire.servermanager.common.ProcessStopper;
import cz.forgottenempire.servermanager.common.ServerType;
import cz.forgottenempire.servermanager.util.SystemUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class TestRunService {

    private static final String LOCALHOST = "localhost";
    private static final int OUTPUT_TAIL_LINES = 50;

    private final ProcessFactory processFactory;
    private final PathsFactory pathsFactory;
    private final ProcessStopper processStopper;

    @Autowired
    public TestRunService(
            ProcessFactory processFactory, PathsFactory pathsFactory, ProcessStopper processStopper) {
        this.processFactory = processFactory;
        this.pathsFactory = pathsFactory;
        this.processStopper = processStopper;
    }

    public synchronized void performServerDryRun(ServerInstallation serverInstallation) {

        int port = findAvailablePort();
        int queryPort = port + 1;

        ServerType type = serverInstallation.getType();

        File configFile;
        File outputFile = pathsFactory.getServerDryRunLogFile(type);
        Process serverProcess;
        try {
            configFile = createTestConfigFile(type, port, queryPort);
            serverProcess = startServerForDryRun(type, port, configFile, outputFile);
        } catch (IOException e) {
            log.error("Error when launching server executable", e);
            throw new RuntimeException(e);
        }

        int attempts = 0;
        while (attempts < 10) {
            failIfCrashed(serverProcess, outputFile, null);
            try (SourceQueryClient sourceQueryClient = new SourceQueryClient()) {
                InetSocketAddress serverAddress = new InetSocketAddress(LOCALHOST, queryPort);

                SourceQueryInfoResponse sourceQueryInfoResponse = sourceQueryClient.getInfo(serverAddress).get(30, TimeUnit.SECONDS);;
                SourceServer sourceServer = sourceQueryInfoResponse.getResult();
                serverInstallation.setVersion(sourceServer.getGameVersion());
                break;
            } catch (Exception e) {
                failIfCrashed(serverProcess, outputFile, e);
                // no matter of the timeout set for CompletableFuture#get(), the several first query requests fail
                // automatically after 5 seconds. That's why this ugly loop for retrying is needed.
                attempts++;
                if (attempts == 10) {
                    processStopper.stop(serverProcess);
                    throw new RuntimeException(e);
                }
            }
        }
        processStopper.stop(serverProcess);
        configFile.delete();
    }

    private Process startServerForDryRun(ServerType type, int port, File configFile, File outputFile)
            throws IOException {
        List<String> parameters = getLaunchParameters(type, port, configFile);
        File executable = pathsFactory.getServerExecutableWithFallback(type);
        log.info("Starting server '{}' for dry run with parameters: {}, output: {}", type, parameters, outputFile);
        Files.deleteIfExists(outputFile.toPath());
        return processFactory.startProcessWithRedirectedOutput(executable, parameters, outputFile);
    }

    private void failIfCrashed(Process serverProcess, File outputFile, Exception cause) {
        if (serverProcess.isAlive()) {
            return;
        }
        String message = "Server crashed before it could be queried (exit code " + serverProcess.exitValue() + ")";
        log.error("{}. Last {} lines of its output ({}):\n{}",
                message, OUTPUT_TAIL_LINES, outputFile, readOutputTail(outputFile));
        throw new ServerCrashedDuringDryRunException(message, cause);
    }

    private String readOutputTail(File outputFile) {
        try {
            List<String> lines = Files.readAllLines(outputFile.toPath(), StandardCharsets.ISO_8859_1);
            return String.join("\n", lines.subList(Math.max(0, lines.size() - OUTPUT_TAIL_LINES), lines.size()));
        } catch (IOException e) {
            return "<output unavailable: " + e.getMessage() + ">";
        }
    }

    private File createTestConfigFile(ServerType type, int port, int queryPort) throws IOException {
        File testCfgFile = Path.of(pathsFactory.getServerPath(type).toString(), "TEST_CONFIG.cfg").toFile();
        if (testCfgFile.isFile()) {
            testCfgFile.delete();
        }

        try (BufferedWriter writer = new BufferedWriter(new FileWriter(testCfgFile))) {
            String config = "";
            if (type == ServerType.ARMA3) {
                config = getArma3TestConfig();
            } else if (type == ServerType.DAYZ || type == ServerType.DAYZ_EXP) {
                config = getDayZTestConfig(queryPort);
            } else if (type == ServerType.REFORGER) {
                config = getReforgerTestConfig(port, queryPort);
            }
            writer.write(config);
        }
        return testCfgFile;
    }

    private List<String> getLaunchParameters(ServerType type, int port, File configFile) {
        List<String> parameters = new ArrayList<>();
        if (type == ServerType.ARMA3) {
            addArma3LaunchParameters(parameters, port);
        } else if (type == ServerType.DAYZ || type == ServerType.DAYZ_EXP) {
            addDayZLaunchParameters(parameters, port);
        } else if (type == ServerType.REFORGER) {
            addReforgerLaunchParameters(parameters, configFile.getAbsolutePath());
        }
        return parameters;
    }

    private void addArma3LaunchParameters(List<String> parameters, int port) {
        parameters.add("-nosplash");
        parameters.add("-skipIntro");
        parameters.add("-world=empty");
        parameters.add("-config=TEST_CONFIG.cfg");
        parameters.add("-port=" + port);
    }

    private void addDayZLaunchParameters(List<String> parameters, int port) {
        parameters.add("-limitFPS=30");
        parameters.add("-freezeCheck");
        parameters.add("-config=TEST_CONFIG.cfg");
        parameters.add("-port=" + port);
    }

    private void addReforgerLaunchParameters(List<String> parameters, String configFilePath) {
        parameters.add("-config");
        parameters.add(configFilePath);
        parameters.add("-backendlog");
        parameters.add("-nothrow");
        parameters.add("-maxFPS=30");
    }

    private String getArma3TestConfig() {
        return """
                hostName="TEST SERVER";
                """;
    }

    private String getDayZTestConfig(int queryPort) {
        return """
                hostName="TEST SERVER"
                instanceId=9999
                steamQueryPort=%d
                """.formatted(queryPort);
    }

    private String getReforgerTestConfig(int port, int queryPort) {
        return """
                {
                	"bindAddress": "",
                	"bindPort": %d,
                	"publicAddress": "",
                	"publicPort": %d,
                	"a2s": {
                		"address": "127.0.0.1",
                		"port": %d
                	},
                	"game": {
                		"name": "TEST SERVER",
                		"scenarioId": "{ECC61978EDCC2B5A}Missions/23_Campaign.conf",
                		"visible": false
                	}
                }
                 """.formatted(port, port, queryPort);
    }

    private int findAvailablePort() {
        int port = 3000;
        while (!SystemUtils.isPortAvailable(port) || !SystemUtils.isPortAvailable(port + 1)) {
            port += 2;
        }
        return port;
    }
}