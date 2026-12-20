package com.zfsn.visiodroidstudio.baselineprofile

import android.os.SystemClock
import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppJourneyBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun startupHomeAndEditor() {
        measureJourney(CompilationMode.None())
    }

    @Test
    fun startupHomeAndEditorWithBaselineProfile() {
        measureJourney(CompilationMode.Partial(BaselineProfileMode.Require))
    }

    private fun measureJourney(compilationMode: CompilationMode) {
        requireArm64Target()
        benchmarkRule.measureRepeated(
            packageName = PACKAGE_NAME,
            metrics = listOf(StartupTimingMetric(), FrameTimingMetric()),
            compilationMode = compilationMode,
            startupMode = StartupMode.COLD,
            iterations = 5,
            setupBlock = {
                pressHome()
                device.executeShellCommand("pm clear $PACKAGE_NAME")
                device.executeShellCommand("mkdir -p $PROJECT_DIR")
                device.executeShellCommand("printf '%s' '$PROJECT_JSON' > $PROJECT_DIR/project.json")
                device.executeShellCommand("printf '%s' '<h1>Macrobenchmark</h1>' > $PROJECT_DIR/index.html")
                device.executeShellCommand("appops set $PACKAGE_NAME MANAGE_EXTERNAL_STORAGE allow")
                device.executeShellCommand("appops set $PACKAGE_NAME READ_EXTERNAL_STORAGE allow")
                device.executeShellCommand("appops set $PACKAGE_NAME WRITE_EXTERNAL_STORAGE allow")
                device.executeShellCommand("appops set $PACKAGE_NAME REQUEST_INSTALL_PACKAGES allow")
            }
        ) {
            startActivityAndWait()
            completeConsentIfShown()
            completeOnboardingIfShown()
            requireNotNull(waitForHome()) { "主页未显示" }

            requireNotNull(device.wait(Until.findObject(By.desc("搜索")), TIMEOUT)).click()
            requireNotNull(
                device.wait(Until.findObject(By.clazz("android.widget.EditText")), TIMEOUT)
            ) { "主页搜索框未显示" }.setText(PROJECT_NAME)
            requireNotNull(device.wait(Until.findObject(By.text(PROJECT_NAME)), TIMEOUT)) {
                "主页搜索未找到基准测试项目"
            }
            requireNotNull(device.wait(Until.findObject(By.desc("退出搜索")), TIMEOUT)).click()

            requireNotNull(device.wait(Until.findObject(By.desc("排序")), TIMEOUT)).click()
            requireNotNull(device.wait(Until.findObject(By.text("四宫格")), TIMEOUT)).click()
            requireNotNull(device.wait(Until.findObject(By.text(PROJECT_NAME)), TIMEOUT)).click()
            requireNotNull(device.wait(Until.findObject(By.desc("菜单")), TIMEOUT)).click()
            requireNotNull(device.wait(Until.findObject(By.desc("一键展开")), TIMEOUT)) {
                "文件树展开入口未显示"
            }.click()
            device.pressBack()
            requireNotNull(device.wait(Until.findObject(By.desc("预览")), TIMEOUT)).click()
            check(device.wait(Until.gone(By.desc("预览")), TIMEOUT)) { "预览页面未打开" }
            requireNotNull(device.wait(Until.findObject(By.desc("刷新")), TIMEOUT)) {
                "预览内容未显示"
            }
        }
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.completeConsentIfShown() {
        if (device.wait(Until.findObject(By.text("同意并继续")), SHORT_TIMEOUT) == null) return
        SystemClock.sleep(8_250L)
        repeat(MAX_CONSENT_SCROLLS) {
            device.findObject(By.text("同意并继续").enabled(true))?.let { agree ->
                agree.click()
                device.waitForIdle()
                return
            }
            device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 12)
        }
        val agree = requireNotNull(
            device.wait(Until.findObject(By.text("同意并继续").enabled(true)), SHORT_TIMEOUT)
        ) { "协议阅读条件未满足" }
        agree.click()
        device.waitForIdle()
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.completeOnboardingIfShown() {
        repeat(5) {
            device.findObject(By.desc("开启之旅"))?.let { finish ->
                finish.click()
                device.waitForIdle()
                return
            }
            val next = device.wait(Until.findObject(By.desc("下一步")), SHORT_TIMEOUT) ?: return
            next.click()
        }
    }

    private fun androidx.benchmark.macro.MacrobenchmarkScope.waitForHome() = device.wait(
        Until.findObject(By.desc("打开侧边栏")),
        SHORT_TIMEOUT
    ) ?: run {
        repeat(3) {
            device.pressBack()
            device.wait(Until.findObject(By.desc("打开侧边栏")), SHORT_TIMEOUT)?.let { return@run it }
        }
        device.wait(Until.findObject(By.desc("打开侧边栏")), TIMEOUT)
    }

    private companion object {
        const val PACKAGE_NAME = "com.zfsn.visiodroidstudio"
        const val PROJECT_NAME = "BaselineProfileProject"
        const val PROJECT_DIR = "/storage/emulated/0/VisioDroidStudio/Projects/$PROJECT_NAME"
        const val PROJECT_JSON = "{\"name\":\"$PROJECT_NAME\",\"projectType\":\"WEB\",\"packageName\":\"com.example.baselineprofile\"}"
        const val TIMEOUT = 15_000L
        const val SHORT_TIMEOUT = 3_000L
        const val MAX_CONSENT_SCROLLS = 16
    }
}
