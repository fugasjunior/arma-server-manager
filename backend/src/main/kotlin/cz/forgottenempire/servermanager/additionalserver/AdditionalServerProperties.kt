package cz.forgottenempire.servermanager.additionalserver

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * [executableBasePath] is the directory additional server executables must live in. While it's unset, launch
 * settings can't be changed through the API, because they let a user run any program as the ASM user.
 */
@ConfigurationProperties("additional-servers")
class AdditionalServerProperties(val executableBasePath: String? = null)
