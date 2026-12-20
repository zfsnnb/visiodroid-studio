package com.zfsn.visiodroidstudio.ui.screens

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSourceLicensesSourceTest {
    private val root = File(System.getProperty("user.dir"))
    private fun source(path: String) = root.resolve("src/main/kotlin/$path").readText()

    @Test
    fun dedicatedScreenUsesChineseCopyWithoutSearch() {
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")

        assertTrue(screen.contains("fun OpenSourceLicensesScreen(onBack: () -> Unit)"))
        listOf("开源许可证", "返回", "项目主页", "源代码", "官方许可证", "说明").forEach {
            assertTrue("缺少中文文案：$it", screen.contains(it))
        }
        assertTrue(screen.contains("暂未收录中文译文"))
        assertFalse(screen.contains("OutlinedTextField"))
        assertFalse(screen.contains("var query"))
        assertFalse(screen.contains("val filtered"))
        assertFalse(screen.contains("Search licenses"))
        assertTrue(screen.contains("Libs.Builder()"))
        assertTrue(screen.contains("withJson"))
        assertTrue(screen.contains("R.raw.aboutlibraries"))
        assertTrue(screen.contains("mergeLicenseEntries"))
        assertTrue(screen.contains("uniqueId"))
        assertTrue(screen.contains("officialLicenseUrl"))
        assertTrue(screen.contains("licenseText"))
    }

    @Test
    fun detailPlacesProjectAndSourceLinksInOneWeightedRow() {
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")
        val links = screen.substringAfter("private fun LicenseLinks(").substringBefore("private fun LicenseDetail(")

        assertTrue(links.contains("Row("))
        assertTrue(links.contains("Modifier.weight(1f)"))
        assertTrue(links.contains("listOfNotNull"))
        assertTrue(links.contains("项目主页"))
        assertTrue(links.contains("源代码"))
        assertTrue(links.contains("官方许可证"))
    }

    @Test
    fun mariaDbAttributionLinksOfficialSourceAndBundledGplText() {
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")
        val notice = root.resolve("src/main/assets/licenses/MariaDB-10.11.4-NOTICE.txt").readText()
        val gradle = root.resolve("build.gradle.kts").readText()

        assertTrue(screen.contains("MariaDB Server"))
        assertTrue(screen.contains("10.11.4"))
        assertTrue(screen.contains("GPL-2.0-only"))
        assertTrue(screen.contains("https://mariadb.org/"))
        assertTrue(screen.contains("https://github.com/MariaDB/server/tree/mariadb-10.11.4"))
        assertTrue(screen.contains("mariadb-GPL-2.0-only-zh.txt"))
        assertTrue(notice.contains("MariaDB Server 10.11.4"))
        assertTrue(notice.contains("单独进程"))
        assertTrue(notice.contains("GNU 通用公共许可证第 2 版（GPL-2.0-only）"))
        assertTrue(notice.contains("中文译文，仅供阅读；法律效力以对应许可证原文为准"))
        assertTrue(gradle.contains("mariadb-GPL-2.0-only-zh.txt"))
        assertTrue(gradle.contains("GPL-2.0.txt"))
        assertTrue(gradle.contains("GPL-3.0.txt"))
        assertTrue(gradle.contains("LGPL-3.0.txt"))
    }

    @Test
    fun donationScreenProvidesDedicatedLicensesEntryWithoutExpandedLibraryList() {
        val donate = source("com/zfsn/visiodroidstudio/ui/screens/DonateScreen.kt")

        assertTrue(donate.contains("onOpenSourceLicenses: () -> Unit"))
        assertTrue(donate.contains("开源许可证"))
        assertFalse(donate.contains("加入官方交流群"))
        assertFalse(donate.contains("703978436"))
        assertTrue(donate.contains("QQ 联系开发者赞助"))
        assertFalse(donate.contains("libsExpanded"))
        assertFalse(donate.contains("LibRow("))
        assertFalse(donate.contains("val libs ="))
    }

    @Test
    fun mainActivityNavigatesBackFromLicensesToDonationScreen() {
        val activity = source("com/zfsn/visiodroidstudio/MainActivity.kt")

        assertTrue(activity.contains("OPEN_SOURCE_LICENSES"))
        assertTrue(activity.contains("OpenSourceLicensesScreen"))
        assertTrue(activity.contains("onOpenSourceLicenses = { currentScreen = AppScreen.OPEN_SOURCE_LICENSES }"))
        assertTrue(activity.contains("AppScreen.OPEN_SOURCE_LICENSES -> currentScreen = AppScreen.DONATE"))
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")
        assertTrue(screen.contains("BackHandler(enabled = selected != null) { selected = null }"))
    }

    @Test
    fun automaticAboutLibrariesEntriesHaveOfflineTextOrOfficialUrl() {
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")
        assertTrue(screen.contains("licenseTextFor(licenseId)"))
        assertTrue(screen.contains("spdxLicenseUrls"))
        assertFalse(screen.contains("license?.licenseContent"))
        val translations = root.parentFile.resolve("LICENSES_ZH").listFiles().orEmpty()
        assertTrue(translations.isNotEmpty())
        translations.forEach { translation ->
            assertTrue("译文缺少免责声明：${translation.name}", translation.readText().startsWith("中文译文免责声明"))
        }
    }

    @Test
    fun manualFieldsWinWhileAutomaticFieldsAreRetained() {
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")
        assertTrue(screen.contains("website = manualEntry.website ?: automaticEntry.website"))
        assertTrue(screen.contains("licenseText = manualEntry.licenseText.ifBlank { automaticEntry.licenseText }"))
        assertTrue(screen.contains("org.thymeleaf:thymeleaf"))
        assertTrue(screen.contains("org.freemarker:freemarker-gae"))
    }

    @Test
    fun bundledWebAssetsHaveManualAttributionsWithoutSearch() {
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")
        assertTrue(screen.contains("frontend:uplot-js"))
        assertTrue(screen.contains("uPlot"))
        assertTrue(screen.contains("com.github.yalantis:ucrop"))
        assertTrue(screen.contains("uCrop"))
        assertFalse(screen.contains("contains(query, ignoreCase = true)"))
        assertTrue(screen.contains("Toast.makeText"))
    }

    @Test
    fun commonAndManualLicensesUseBundledChineseTranslations() {
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")
        val gradle = root.resolve("build.gradle.kts").readText()
        listOf("Apache-2.0-zh.txt", "MIT-zh.txt", "GPL-2.0-zh.txt", "GPL-3.0-zh.txt", "LGPL-2.1-zh.txt", "PHP-3.01-zh.txt", "EPL-1.0-zh.txt").forEach {
            assertTrue("缺少中文许可证映射：$it", screen.contains(it))
            assertTrue("缺少中文许可证资源复制：$it", gradle.contains(it))
        }
    }

    @Test
    fun copyleftTranslationsContainCompleteSectionStructure() {
        val translations = root.parentFile.resolve("LICENSES_ZH")
        val expectations = mapOf(
            "GPL-2.0-zh.txt" to Pair(12_000L, listOf("序言", "0.", "12.", "如何将这些条款应用于您的新程序")),
            "GPL-3.0-zh.txt" to Pair(24_000L, listOf("序言", "0. 定义", "17. 对第 15 条和第 16 条的解释", "如何将这些条款应用于您的新程序")),
            "LGPL-2.1-zh.txt" to Pair(14_000L, listOf("序言", "0.", "16.", "如何将这些条款应用于您的新库")),
            "LGPL-3.0-zh.txt" to Pair(5_000L, listOf("0. 补充定义", "1. GNU GPL 第 3 条的例外", "6. GNU 较宽松通用公共许可证修订版")),
            "EPL-1.0-zh.txt" to Pair(9_000L, listOf("1. 定义", "2. 权利授予", "7. 一般条款", "任何保证或条件")),
        )

        expectations.forEach { (name, expectation) ->
            val text = translations.resolve(name).readText()
            assertTrue("$name 长度不足，疑似摘要", text.toByteArray().size >= expectation.first)
            assertTrue("$name 缺少中文译文免责声明", text.startsWith("中文译文免责声明"))
            expectation.second.forEach { marker ->
                assertTrue("$name 缺少章节标记：$marker", text.contains(marker))
            }
        }
    }

    @Test
    fun permissiveTranslationsRetainEveryClauseAndDisclaimer() {
        val translations = root.parentFile.resolve("LICENSES_ZH")
        val expectations = mapOf(
            "Apache-2.0-zh.txt" to Pair(7_000L, listOf("1. 定义", "9. 接受保证或额外责任", "附录：如何将 Apache 许可证应用于您的作品")),
            "MIT-zh.txt" to Pair(700L, listOf("特此免费授予", "上述版权声明", "按“原样”提供")),
            "BSD-2-Clause-zh.txt" to Pair(650L, listOf("1.", "2.", "按“原样”提供")),
            "BSD-3-Clause-zh.txt" to Pair(800L, listOf("1.", "2.", "3.", "按“原样”提供")),
            "PHP-3.01-zh.txt" to Pair(1_600L, listOf("1.", "6.", "本产品包含可从 http://www.php.net/software/ 免费获得的 PHP 软件")),
        )

        expectations.forEach { (name, expectation) ->
            val text = translations.resolve(name).readText()
            assertTrue("$name 长度不足，疑似摘要", text.toByteArray().size >= expectation.first)
            assertTrue("$name 缺少中文译文免责声明", text.startsWith("中文译文免责声明"))
            expectation.second.forEach { marker ->
                assertTrue("$name 缺少条款标记：$marker", text.contains(marker))
            }
        }
    }

    @Test
    fun soraUsesLgplOrLaterAndExactReleaseTagSources() {
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")

        assertTrue(screen.contains("LGPL-2.1-or-later"))
        assertTrue(screen.contains("\"LGPL-2.1-or-later\" to \"LGPL-2.1-zh.txt\""))
        assertTrue(screen.contains("https://github.com/Rosemoe/sora-editor/tree/0.24.5"))
        assertTrue(screen.contains("https://github.com/Rosemoe/sora-editor/tree/0.24.5/language-textmate"))
        assertFalse(screen.contains("tree/v0.24.5"))
    }

    @Test
    fun unknownLicenseUsesNonBlankIdentityUrlAndExitFallbacks() {
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")

        assertTrue(screen.contains("license?.spdxId?.takeIf { it.isNotBlank() }"))
        assertTrue(screen.contains("license?.name?.takeIf { it.isNotBlank() }"))
        assertTrue(screen.contains("license?.url?.takeIf { it.isNotBlank() }"))
        assertTrue(screen.contains("library.website?.takeIf { it.isNotBlank() }"))
        assertTrue(screen.contains("library.scm?.url?.takeIf { it.isNotBlank() }"))
        assertTrue(screen.contains("暂未收录中文译文"))
    }

    @Test
    fun realAboutLibrariesJsonLicenseIdsHaveOfflineOrOfficialFallback() {
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")
        val json = root.resolve("src/main/res/raw/aboutlibraries.json").readText()
        val ids = Regex("\\\"licenses\\\":\\[\\\"([^\\\"]+)\\\"\\]").findAll(json).map { it.groupValues[1] }.toSet()
        assertTrue(ids.isNotEmpty())
        ids.forEach { id ->
            assertTrue("missing fallback for $id", screen.contains("\"$id\" to "))
        }
    }

    @Test
    fun mergeKeepsManualTemplateLicenseTextAndAutomaticMissingFields() {
        val automatic = listOf(
            LicenseEntry(
                uniqueId = "org.thymeleaf:thymeleaf",
                component = "Thymeleaf",
                version = "3.1.3.RELEASE",
                license = "Apache-2.0",
                copyright = "",
                website = null,
                sourceCode = "https://automatic.example/source",
                licenseText = "",
                officialLicenseUrl = "https://automatic.example/license",
            ),
            LicenseEntry(
                uniqueId = "org.freemarker:freemarker-gae",
                component = "FreeMarker",
                version = "2.3.34",
                license = "Apache-2.0",
                copyright = "",
                website = "https://automatic.example/project",
                sourceCode = null,
                licenseText = "",
                officialLicenseUrl = null,
            ),
        )
        val manual = automatic.mapIndexed { index, entry ->
            entry.copy(
                copyright = "Manual copyright $index",
                website = if (index == 0) "https://manual.example/project" else null,
                sourceCode = if (index == 1) "https://manual.example/source" else null,
                licenseText = "Apache License full text $index",
                officialLicenseUrl = "https://manual.example/license",
            )
        }

        val merged = mergeLicenseEntries(automatic, manual).associateBy { it.uniqueId }

        assertEquals("Apache License full text 0", merged.getValue("org.thymeleaf:thymeleaf").licenseText)
        assertEquals("https://manual.example/project", merged.getValue("org.thymeleaf:thymeleaf").website)
        assertEquals("https://automatic.example/source", merged.getValue("org.thymeleaf:thymeleaf").sourceCode)
        assertEquals("Apache License full text 1", merged.getValue("org.freemarker:freemarker-gae").licenseText)
        assertEquals("https://automatic.example/project", merged.getValue("org.freemarker:freemarker-gae").website)
        assertEquals("https://manual.example/source", merged.getValue("org.freemarker:freemarker-gae").sourceCode)
    }

    @Test
    fun detailNavigationUsesAnimatedContentAndPreservesListScrollPosition() {
        val screen = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")
        val body = screen.substringAfter("fun OpenSourceLicensesScreen(onBack: () -> Unit)")
            .substringBefore("private fun LicenseRow")

        assertTrue(body.contains("AnimatedContent("))
        assertTrue(body.contains("rememberLazyListState()"))
        assertTrue(body.contains("VdsMotion.fadeContent"))
        assertTrue(body.contains("state = listState"))
        assertFalse(body.contains("if (selected != null) {"))
    }
}
