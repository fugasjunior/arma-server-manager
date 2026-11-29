package cz.forgottenempire.servermanager.support.fakes

import cz.forgottenempire.servermanager.common.ServerLifecycleExecutor

/** Queues lifecycle operations until [runPending], so tests can observe the state before they run. */
class DeferringServerLifecycleExecutor : ServerLifecycleExecutor() {

    private val pending = mutableListOf<Runnable>()

    override fun execute(task: Runnable) {
        pending += task
    }

    fun pendingCount(): Int = pending.size

    fun runPending() {
        val tasks = pending.toList()
        pending.clear()
        tasks.forEach(Runnable::run)
    }
}
