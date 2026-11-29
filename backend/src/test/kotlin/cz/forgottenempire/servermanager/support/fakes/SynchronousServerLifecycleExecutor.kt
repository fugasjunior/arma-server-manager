package cz.forgottenempire.servermanager.support.fakes

import cz.forgottenempire.servermanager.common.ServerLifecycleExecutor
import org.springframework.context.annotation.Primary
import org.springframework.stereotype.Component

/** Runs lifecycle operations inline so integration tests observe the final server state on return. */
@Component
@Primary
class SynchronousServerLifecycleExecutor : ServerLifecycleExecutor() {
    override fun execute(task: Runnable) = task.run()
}
