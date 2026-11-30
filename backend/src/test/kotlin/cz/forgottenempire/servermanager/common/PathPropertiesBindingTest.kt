package cz.forgottenempire.servermanager.common

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration

class PathPropertiesBindingTest {

    @EnableConfigurationProperties(DirectoryProperties::class, SteamCmdProperties::class)
    class Config

    private val contextRunner = ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration::class.java))
        .withUserConfiguration(Config::class.java)

    private val validProperties = arrayOf(
        "directory.servers=/data/servers",
        "directory.mods=/data/mods",
        "directory.logs=/data/logs",
        "steamcmd.path=/opt/steamcmd/steamcmd.sh",
        "steamcmd.cache.path=/opt/steamcmd/config.vdf",
    )

    @Test
    fun `binds all paths`() {
        contextRunner.withPropertyValues(*validProperties).run { context ->
            assertThat(context).hasNotFailed()
            assertThat(context.getBean(DirectoryProperties::class.java).logs).isEqualTo("/data/logs")
            assertThat(context.getBean(SteamCmdProperties::class.java).cache.path).isEqualTo("/opt/steamcmd/config.vdf")
        }
    }

    @Test
    fun `blank directory fails startup naming the property`() {
        contextRunner.withPropertyValues(*validProperties, "directory.servers=").run { context ->
            assertThat(context).hasFailed()
            assertThat(context.startupFailure).rootCause().hasMessageContaining("directory.servers")
        }
    }

    @Test
    fun `missing nested steamcmd cache path fails startup naming the property`() {
        val withoutCachePath = validProperties.filterNot { it.startsWith("steamcmd.cache.path") }.toTypedArray()
        contextRunner.withPropertyValues(*withoutCachePath).run { context ->
            assertThat(context).hasFailed()
            assertThat(context.startupFailure).rootCause().hasMessageContaining("steamcmd.cache.path")
        }
    }
}
