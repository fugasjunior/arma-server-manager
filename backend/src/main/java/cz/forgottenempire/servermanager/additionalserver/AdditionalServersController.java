package cz.forgottenempire.servermanager.additionalserver;

import cz.forgottenempire.servermanager.api.AdditionalServersApi;
import cz.forgottenempire.servermanager.api.model.AdditionalServerDto;
import cz.forgottenempire.servermanager.api.model.AdditionalServerRequestDto;
import cz.forgottenempire.servermanager.api.model.AdditionalServerStatusScriptsDto;
import cz.forgottenempire.servermanager.api.model.AdditionalServersDto;
import cz.forgottenempire.servermanager.api.model.AutoStartDto;
import cz.forgottenempire.servermanager.common.exceptions.NotFoundException;
import cz.forgottenempire.servermanager.security.permission.PermissionCode;
import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdditionalServersController implements AdditionalServersApi {

    private final AdditionalServersService serversService;
    private final AdditionalServerMapper serverMapper;

    @Autowired
    public AdditionalServersController(AdditionalServersService serversService, AdditionalServerMapper serverMapper) {
        this.serversService = serversService;
        this.serverMapper = serverMapper;
    }

    @Override
    @PreAuthorize("hasAuthority('" + PermissionCode.ADDITIONAL_SERVER_VIEW + "')")
    public ResponseEntity<AdditionalServersDto> getAdditionalServers() {
        List<AdditionalServerDto> servers = serversService.getAllServers().stream()
                .map(model -> serverMapper.from(model, serversService.getServerInstanceInfo(model.getId())))
                .sorted(Comparator.comparing(AdditionalServerDto::getName))
                .collect(Collectors.toList());

        return ResponseEntity.ok(new AdditionalServersDto()
                .servers(servers)
                .launchSettingsEditable(serversService.isLaunchSettingsEditable())
                .executableBasePath(serversService.getExecutableBasePath()));
    }

    @Override
    @PreAuthorize("hasAuthority('" + PermissionCode.ADDITIONAL_SERVER_MANAGE + "')")
    public ResponseEntity<AdditionalServerStatusScriptsDto> getAdditionalServerStatusScripts() {
        return ResponseEntity.ok(new AdditionalServerStatusScriptsDto().scripts(serversService.getStatusScripts()));
    }

    @Override
    @PreAuthorize("hasAuthority('" + PermissionCode.ADDITIONAL_SERVER_MANAGE + "')")
    public ResponseEntity<AdditionalServerDto> createAdditionalServer(AdditionalServerRequestDto request) {
        AdditionalServer server = serversService.createServer(serverMapper.toEntity(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(server));
    }

    @Override
    @PreAuthorize("hasAuthority('" + PermissionCode.ADDITIONAL_SERVER_MANAGE + "')")
    public ResponseEntity<AdditionalServerDto> updateAdditionalServer(Long serverId,
            AdditionalServerRequestDto request) {
        AdditionalServer server = serversService.updateServer(serverId, serverMapper.toEntity(request));
        return ResponseEntity.ok(toDto(server));
    }

    @Override
    @PreAuthorize("hasAuthority('" + PermissionCode.ADDITIONAL_SERVER_MANAGE + "')")
    public ResponseEntity<Void> deleteAdditionalServer(Long serverId) {
        serversService.deleteServer(serverId);
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasAuthority('" + PermissionCode.ADDITIONAL_SERVER_LOGS_VIEW + "')")
    public ResponseEntity<String> getAdditionalServerLog(Long serverId, Integer count) {
        return ResponseEntity.ok(serversService.getLog(serverId).getLastLines(count));
    }

    @Override
    @PreAuthorize("hasAuthority('" + PermissionCode.ADDITIONAL_SERVER_LOGS_VIEW + "')")
    public ResponseEntity<Resource> downloadAdditionalServerLog(Long serverId) {
        try {
            Resource resource = serversService.getLog(serverId).asResource()
                    .orElseThrow(() -> new NotFoundException("Log file for additional server ID " + serverId
                            + " doesn't exist"));

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + resource.getFile().getName());
            return ResponseEntity.ok()
                    .headers(headers)
                    .contentLength(resource.contentLength())
                    .contentType(MediaType.TEXT_PLAIN)
                    .body(resource);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read log file for additional server ID " + serverId, e);
        }
    }

    @Override
    @PreAuthorize("hasAuthority('" + PermissionCode.ADDITIONAL_SERVER_VIEW + "')")
    public ResponseEntity<AdditionalServerDto> getAdditionalServer(Long serverId) {
        AdditionalServer server = serversService.getServer(serverId)
                .orElseThrow(() -> new NotFoundException("Additional server ID " + serverId + " not found"));

        return ResponseEntity.ok(toDto(server));
    }

    @Override
    @PreAuthorize("hasAuthority('" + PermissionCode.ADDITIONAL_SERVER_OPERATE + "')")
    public ResponseEntity<Void> startAdditionalServer(Long serverId) {
        serversService.startServer(serverId);
        return ResponseEntity.ok().build();
    }

    @Override
    @PreAuthorize("hasAuthority('" + PermissionCode.ADDITIONAL_SERVER_OPERATE + "')")
    public ResponseEntity<Void> stopAdditionalServer(Long serverId) {
        serversService.stopServer(serverId);
        return ResponseEntity.ok().build();
    }

    @Override
    @PreAuthorize("hasAuthority('" + PermissionCode.ADDITIONAL_SERVER_OPERATE + "')")
    public ResponseEntity<Void> setAdditionalServerAutoStart(Long serverId, AutoStartDto autoStartDto) {
        serversService.setAutoStart(serverId, Boolean.TRUE.equals(autoStartDto.getEnabled()));
        return ResponseEntity.ok().build();
    }

    private AdditionalServerDto toDto(AdditionalServer server) {
        return serverMapper.from(server, serversService.getServerInstanceInfo(server.getId()));
    }
}
