package com.zfsn.visiodroidstudio.ui.editor.database

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import org.junit.Assert.assertTrue
import org.junit.Test

class PhpOperationCoordinatorTest {
    @Test
    fun blockingPhpOperationDoesNotHoldOwnershipStateGate() {
        val stateGate = Any()
        val operationStarted = CountDownLatch(1)
        val finishOperation = CountDownLatch(1)
        val stateGateEntered = AtomicBoolean(false)
        val coordinator = PhpOperationCoordinator(Any(), stateGate)

        val operation = thread {
            coordinator.runIfCurrent(
                isCurrent = { true },
                operation = {
                    operationStarted.countDown()
                    finishOperation.await(1, TimeUnit.SECONDS)
                },
            )
        }
        assertTrue(operationStarted.await(1, TimeUnit.SECONDS))

        val stateAccess = thread {
            synchronized(stateGate) { stateGateEntered.set(true) }
        }
        stateAccess.join(500)

        assertTrue(stateGateEntered.get())
        finishOperation.countDown()
        operation.join(1_000)
    }
}
