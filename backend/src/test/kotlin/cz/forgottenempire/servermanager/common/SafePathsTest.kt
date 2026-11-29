package cz.forgottenempire.servermanager.common

import cz.forgottenempire.servermanager.common.exceptions.CustomUserErrorException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.nio.file.Path

class SafePathsTest {

    @TempDir
    lateinit var dir: Path

    @ParameterizedTest
    @ValueSource(strings = ["mission.pbo", "TheBig#Mess.pbo", "name with spaces.pbo", "..hidden.pbo"])
    fun `resolveChild returns direct child for plain file names`(name: String) {
        assertThat(SafePaths.resolveChild(dir, name)).isEqualTo(dir.resolve(name))
    }

    @ParameterizedTest
    @ValueSource(strings = ["../escaped.pbo", "../../etc/passwd", "/etc/passwd", "sub/mission.pbo", "..", ".", ""])
    fun `resolveChild rejects names that are not a direct child`(name: String) {
        assertThatThrownBy { SafePaths.resolveChild(dir, name) }
            .isInstanceOf(CustomUserErrorException::class.java)
    }
}
