package cz.forgottenempire.servermanager.common;

import cz.forgottenempire.servermanager.common.exceptions.ServerNotInitializedException;
import cz.forgottenempire.servermanager.util.SystemUtils;
import cz.forgottenempire.servermanager.util.SystemUtils.OSType;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;

@Component
public class PathsFactory {

    @Getter
    private final Path modsBasePath;
    @Getter
    private final Path serversBasePath;
    @Getter
    private final Path logsBasePath;
    private final String steamCmdPathString;
    private final String steamCmdCacheFilePath;

    @Autowired
    public PathsFactory(DirectoryProperties directories, SteamCmdProperties steamCmd) {
        this(directories.getServers(), directories.getMods(), directories.getLogs(),
                steamCmd.getPath(), steamCmd.getCache().getPath());
    }

    public PathsFactory(
            String serversPathString,
            String modsPathString,
            String logsPathString,
            String steamCmdPathString,
            String steamCmdCacheFilePath
    ) {
        serversBasePath = Path.of(serversPathString);
        modsBasePath = Path.of(modsPathString);
        logsBasePath = Path.of(logsPathString);
        this.steamCmdPathString = steamCmdPathString;
        this.steamCmdCacheFilePath = steamCmdCacheFilePath;
    }

    public Path getServerPath(ServerType type) {
        return Path.of(getServersBasePath().toString(), type.name());
    }

    public Path getModsPath(ServerType type) {
        return Path.of(getModsBasePath().toString(), "steamapps", "workshop", "content",
                String.valueOf(Constants.GAME_IDS.get(type)));
    }

    public Path getWorkshopAcfPath(ServerType type) {
        return Path.of(getModsBasePath().toString(), "steamapps", "workshop",
                "appworkshop_" + Constants.GAME_IDS.get(type) + ".acf");
    }

    public Path getModInstallationPath(Long modId, ServerType type) {
        return Path.of(getModsPath(type).toString(), String.valueOf(modId));
    }

    public Path getModLinkPath(String modName, ServerType type) {
        return Path.of(getServerPath(type).toString(), modName);
    }

    public Path getServerKeysPath(ServerType type) {
        return Path.of(getServerPath(type).toString(), "keys");
    }

    public Path getServerKeyPath(String keyName, ServerType type) {
        return Path.of(getServerKeysPath(type).toString(), keyName);
    }

    public Path getLocalModsBasePath(ServerType type) {
        return Path.of(getModsBasePath().toString(), "local", type.name());
    }

    public Path getLocalModPath(String dirName, ServerType type) {
        return Path.of(getLocalModsBasePath(type).toString(), dirName);
    }

    public Path getLocalModLinkPath(String dirName, ServerType type) {
        return Path.of(getServerPath(type).toString(), dirName);
    }

    public Path getConfigFilePath(ServerType type, String configName) {
        return Path.of(getServerPath(type).toString(), configName).toAbsolutePath();
    }

    public Path getReforgerProfilePath(long serverId) {
        return Path.of(getServerPath(ServerType.REFORGER).toString(), "profiles", String.valueOf(serverId));
    }

    public Path getReforgerAddonDownloadPath() {
        return Path.of(getModsBasePath().toString(), "reforger");
    }

    public File getServerExecutableWithFallback(ServerType type) {
        File executable;
        if (SystemUtils.getOsType() == OSType.WINDOWS) {
            executable = new File(getServerExecutable(type).toAbsolutePath() + ".exe");
        } else {
            executable = getServerExecutable(type).toFile();
        }

        if (executable.isFile()) {
            return executable;
        }

        // no x64 executable found, try fallback
        String pathString = executable.toString();
        // remove '_x64' suffix
        pathString = getServerExecutable(type).toAbsolutePath().toString().substring(0, pathString.length() - 4);
        if (SystemUtils.getOsType() == OSType.WINDOWS) {
            pathString += ".exe";
        }
        executable = new File(pathString);
        if (executable.isFile()) {
            return executable;
        }

        throw new ServerNotInitializedException("Couldn't find any server executable for " + type + " server");
    }

    public File getServerLogFile(ServerType type, long id) {
        return Path.of(logsBasePath.toString(), type.name() + "_" + id + ".log").toFile();
    }

    public File getServerDryRunLogFile(ServerType type) {
        return Path.of(logsBasePath.toString(), type.name() + "_dryrun.log").toFile();
    }

    public File getHeadlessClientLogFile(long serverId, int headlessClientId) {
        return Path.of(logsBasePath.toString(), "ARMA3_" + serverId + "_HC " + headlessClientId + ".log").toFile();
    }

    public File getApplicationLogFile() {
        return Path.of("logs", "spring-boot-logger.log").toFile();
    }

    public File getSteamCmdLogFile() {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyMMdd");
        String formattedDate = dateFormat.format(new Date());

        return Path.of(logsBasePath.toString(), "steamcmd", "steamcmd_" + formattedDate + ".log").toFile();
    }

    public File getSteamCmdExecutable() {
        File steamCmdFile = new File(steamCmdPathString);

        if (!steamCmdFile.exists()) {
            throw new IllegalStateException("Invalid path to SteamCMD executable given.");
        }

        return steamCmdFile;
    }

    public File getSteamCmdCacheFile() {
        return new File(steamCmdCacheFilePath);
    }

    private Path getServerExecutable(ServerType type) {
        return Path.of(getServerPath(type).toString(), Constants.SERVER_EXECUTABLES.get(type));
    }
}
