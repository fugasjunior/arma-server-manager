package cz.forgottenempire.servermanager.common

import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

/** Missing or blank values fail startup; a missing SteamCMD binary only logs a warning (see [ConfiguredPathsValidator]). */
@ConfigurationProperties("steamcmd")
@Validated
class SteamCmdProperties(@field:NotBlank val path: String = "", @field:Valid val cache: Cache = Cache()) {
    class Cache(@field:NotBlank val path: String = "")
}
