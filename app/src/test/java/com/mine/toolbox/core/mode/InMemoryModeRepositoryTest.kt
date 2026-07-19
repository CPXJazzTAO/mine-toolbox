package com.mine.toolbox.core.mode

import com.mine.toolbox.core.model.RunMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class InMemoryModeRepositoryTest {
    @Test
    fun defaultsToLocalAndCanSwitchToCloud() = runTest {
        val repository = InMemoryModeRepository()

        assertEquals(RunMode.LOCAL, repository.mode.value)
        repository.setMode(RunMode.CLOUD)
        assertEquals(RunMode.CLOUD, repository.mode.value)
    }
}
