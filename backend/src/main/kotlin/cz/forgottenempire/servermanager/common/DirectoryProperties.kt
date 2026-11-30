package cz.forgottenempire.servermanager.common

import jakarta.validation.constraints.NotBlank
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

/** Data directories. Missing or blank values fail startup with the property name in the message. */
@ConfigurationProperties("directory")
@Validated
class DirectoryProperties(
    @field:NotBlank val servers: String = "",
    @field:NotBlank val mods: String = "",
    @field:NotBlank val logs: String = "",
)
