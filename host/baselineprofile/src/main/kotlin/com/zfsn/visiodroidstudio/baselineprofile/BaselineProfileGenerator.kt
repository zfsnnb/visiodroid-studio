package com.zfsn.visiodroidstudio.baselineprofile

import android.os.SystemClock
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Test
    fun generate() {
        requireArm64Target()
        baselineProfileRule.collect(packageName = PACKAGE_NAME) {
            createBenchmarkProject(device)
            startActivityAndWait()

            completeConsentIfShown(device)
            completeOnboardingIfShown(device)
            requireNotNull(waitForHome(device)) { "主页未显示" }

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
            requireNotNull(device.wait(Until.findObject(By.text(PROJECT_NAME)), TIMEOUT)) {
                "主页布局切换失败"
            }

            val project = requireNotNull(device.wait(Until.findObject(By.text(PROJECT_NAME)), TIMEOUT)) {
                "基准测试项目未显示"
            }
            project.click()
            requireNotNull(device.wait(Until.findObject(By.desc("菜单")), TIMEOUT)) { "编辑器未打开" }
                .click()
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

    private fun completeConsentIfShown(device: UiDevice) {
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

    private fun completeOnboardingIfShown(device: UiDevice) {
        repeat(5) {
            val finish = device.findObject(By.desc("开启之旅"))
            if (finish != null) {
                finish.click()
                device.waitForIdle()
                return
            }
            val next = device.wait(Until.findObject(By.desc("下一步")), SHORT_TIMEOUT)
            if (next != null) {
                next.click()
                return@repeat
            }
            return
        }
    }

    private fun waitForHome(device: UiDevice) = device.wait(
        Until.findObject(By.desc("打开侧边栏")),
        SHORT_TIMEOUT
    ) ?: run {
        // Fresh installs may receive an announcement or update dialog over the home screen.
        repeat(3) {
            device.pressBack()
            device.wait(Until.findObject(By.desc("打开侧边栏")), SHORT_TIMEOUT)?.let { return@run it }
        }
        device.wait(Until.findObject(By.desc("打开侧边栏")), TIMEOUT)
    }

    private fun createBenchmarkProject(device: UiDevice) {
        device.executeShellCommand("pm clear $PACKAGE_NAME")
        device.executeShellCommand("mkdir -p $PROJECT_DIR")
        device.executeShellCommand(
            "printf '%s' '$PROJECT_JSON' > $PROJECT_DIR/project.json"
        )
        device.executeShellCommand(
            "printf '%s' '<h1>Baseline Profile</h1>' > $PROJECT_DIR/index.html"
        )
        device.executeShellCommand("appops set $PACKAGE_NAME MANAGE_EXTERNAL_STORAGE allow")
        device.executeShellCommand("appops set $PACKAGE_NAME READ_EXTERNAL_STORAGE allow")
        device.executeShellCommand("appops set $PACKAGE_NAME WRITE_EXTERNAL_STORAGE allow")
        device.executeShellCommand("appops set $PACKAGE_NAME REQUEST_INSTALL_PACKAGES allow")
    }

    private companion object {
        const val PACKAGE_NAME = "com.zfsn.visiodroidstudio"
        const val PROJECT_NAME = "BaselineProfileProject"
        const val PROJECTS_ROOT = "/storage/emulated/0/VisioDroidStudio/Projects"
        const val PROJECT_DIR = "$PROJECTS_ROOT/$PROJECT_NAME"
        const val TIMEOUT = 15_000L
        const val SHORT_TIMEOUT = 3_000L
        const val MAX_CONSENT_SCROLLS = 16
        const val PROJECT_JSON = "{\"name\":\"$PROJECT_NAME\",\"projectType\":\"WEB\",\"packageName\":\"com.example.baselineprofile\"}"
    }
}
