package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkCancellationSourceTest {
    private val root = File(requireNotNull(System.getProperty("user.dir")))

    @Test
    fun accountAndUpdateNetworkLayersRethrowCoroutineCancellation() {
        val auth = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/UserAuthManager.kt").readText()
        val update = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/UpdateScreen.kt").readText()
        val activity = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/MainActivity.kt").readText()

        assertTrue(auth.contains("catch (cancelled: CancellationException) { throw cancelled }"))
        assertTrue(update.contains("catch (cancelled: CancellationException) { throw cancelled }"))
        assertTrue(activity.contains("catch (cancelled: CancellationException) { throw cancelled }"))
    }
}
