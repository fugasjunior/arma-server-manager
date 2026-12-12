package cz.forgottenempire.servermanager.additionalserver;

import cz.forgottenempire.servermanager.api.model.AdditionalServerDto;
import cz.forgottenempire.servermanager.api.model.AdditionalServerRequestDto;
import cz.forgottenempire.servermanager.common.DateTimeMapper;
import cz.forgottenempire.servermanager.common.ServerStatus;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", uses = {DateTimeMapper.class})
interface AdditionalServerMapper {

    @Mapping(source = "additionalServer.id", target = "id")
    @Mapping(source = "additionalServer.name", target = "name")
    @Mapping(source = "additionalServer.imageUrl", target = "imageUrl")
    @Mapping(source = "additionalServer.autoStart", target = "autoStart")
    @Mapping(source = "additionalServer.executable", target = "executable")
    @Mapping(source = "additionalServer.arguments", target = "arguments")
    @Mapping(source = "additionalServer.workingDirectory", target = "workingDirectory")
    @Mapping(source = "additionalServer.ports", target = "ports")
    @Mapping(source = "additionalServer.queryType", target = "queryType")
    @Mapping(source = "additionalServer.queryPort", target = "queryPort")
    @Mapping(source = "additionalServer.queryScript", target = "queryScript")
    @Mapping(source = "instanceInfo.playersOnline", target = "playersOnline")
    @Mapping(source = "instanceInfo.maxPlayers", target = "maxPlayers")
    @Mapping(source = "instanceInfo.alive", target = "alive")
    @Mapping(source = "instanceInfo.startedAt", target = "startedAt")
    @Mapping(source = "instanceInfo.status", target = "status")
    AdditionalServerDto from(AdditionalServer additionalServer, AdditionalServerInstanceInfo instanceInfo);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "autoStart", ignore = true)
    AdditionalServer toEntity(AdditionalServerRequestDto request);

    default cz.forgottenempire.servermanager.api.model.ServerStatus mapServerStatus(ServerStatus status) {
        if (status == null) return null;
        return cz.forgottenempire.servermanager.api.model.ServerStatus.valueOf(status.name());
    }
}
