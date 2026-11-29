package cz.forgottenempire.servermanager.common

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatCode
import org.junit.jupiter.api.Test

class ServerLifecycleExecutorTest {

    private val executor = ServerLifecycleExecutor()

    @Test
    fun `execute after close runs task on caller thread`() {
        executor.close()
        var ranOn: Thread? = null

        executor.execute { ranOn = Thread.currentThread() }

        assertThat(ranOn).isSameAs(Thread.currentThread())
    }

    @Test
    fun `failing task does not propagate`() {
        executor.close()

        assertThatCode { executor.execute { throw IllegalStateException("boom") } }.doesNotThrowAnyException()
    }
}
