@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.zfsn.visiodroidstudio.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mikepenz.aboutlibraries.Libs
import com.zfsn.visiodroidstudio.R
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion

internal data class LicenseEntry(
    val uniqueId: String,
    val component: String,
    val version: String,
    val license: String,
    val copyright: String,
    val website: String?,
    val sourceCode: String?,
    val licenseText: String,
    val officialLicenseUrl: String?,
)

private data class ManualLicenseEntry(
    val uniqueId: String,
    val component: String,
    val version: String,
    val license: String,
    val copyright: String,
    val website: String,
    val sourceCode: String,
    val assetName: String,
    val officialLicenseUrl: String,
)

private val manualBundledRuntimeAttributions = listOf(
    ManualLicenseEntry("runtime:mariadb-server", "MariaDB Server", "10.11.4", "GPL-2.0-only", "MariaDB Foundation and contributors", "https://mariadb.org/", "https://github.com/MariaDB/server/tree/mariadb-10.11.4", "mariadb-GPL-2.0-only-zh.txt", "https://www.gnu.org/licenses/old-licenses/gpl-2.0.html"),
    ManualLicenseEntry("xed-terminal", "Xed", "3.4.4 / 03d549b2", "GPL-3.0-only", "Xed contributors", "https://github.com/Xed-Editor/Xed-Editor", "https://github.com/Xed-Editor/Xed-Editor", "GPL-3.0-zh.txt", "https://www.gnu.org/licenses/gpl-3.0.html"),
    ManualLicenseEntry("proot", "PRoot", "Xed revision 03d549b2", "GPL-2.0-or-later", "PRoot contributors", "https://proot-me.github.io/", "https://github.com/proot-me/proot", "GPL-2.0-zh.txt", "https://www.gnu.org/licenses/old-licenses/gpl-2.0.html"),
    ManualLicenseEntry("termux-modules", "Termux modules", "0.118.3", "GPL-3.0-only", "Termux contributors", "https://termux.com/", "https://github.com/termux/termux-app", "GPL-3.0-zh.txt", "https://www.gnu.org/licenses/gpl-3.0.html"),
    ManualLicenseEntry("frontend:xterm-js", "xterm.js", "4.19.0", "MIT", "xterm.js contributors", "https://xtermjs.org/", "https://github.com/xtermjs/xterm.js", "MIT-zh.txt", "https://opensource.org/license/mit/"),
    ManualLicenseEntry("frontend:uplot-js", "uPlot", "1.6.32", "MIT", "uPlot contributors", "https://leeoniya.github.io/uPlot/", "https://github.com/leeoniya/uPlot", "MIT-zh.txt", "https://opensource.org/license/mit/"),
    ManualLicenseEntry("runtime:php", "PHP Runtime", "8.2.8", "PHP License 3.01", "The PHP Group", "https://www.php.net/", "https://github.com/php/php-src/tree/php-8.2.8", "PHP-3.01-zh.txt", "https://www.php.net/license/3_01.txt"),
    ManualLicenseEntry("org.thymeleaf:thymeleaf", "Thymeleaf", "3.1.3.RELEASE", "Apache-2.0", "The Thymeleaf Project", "https://www.thymeleaf.org/", "https://github.com/thymeleaf/thymeleaf", "Apache-2.0-zh.txt", "https://www.apache.org/licenses/LICENSE-2.0"),
    ManualLicenseEntry("org.freemarker:freemarker-gae", "FreeMarker", "2.3.34 GAE", "Apache-2.0", "Apache Software Foundation", "https://freemarker.apache.org/", "https://github.com/apache/freemarker", "Apache-2.0-zh.txt", "https://www.apache.org/licenses/LICENSE-2.0"),
    ManualLicenseEntry("io.github.rosemoe:editor", "Sora Editor", "0.24.5", "LGPL-2.1-or-later", "Rosemoe and contributors", "https://github.com/Rosemoe/sora-editor", "https://github.com/Rosemoe/sora-editor/tree/0.24.5", "LGPL-2.1-zh.txt", "https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html"),
    ManualLicenseEntry("io.github.rosemoe:language-textmate", "Sora TextMate Language", "0.24.5", "LGPL-2.1-or-later", "Rosemoe and contributors", "https://github.com/Rosemoe/sora-editor", "https://github.com/Rosemoe/sora-editor/tree/0.24.5/language-textmate", "LGPL-2.1-zh.txt", "https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html"),
    ManualLicenseEntry("com.github.qawaz:compose-code-editor", "Compose Code Editor", "2.0.3", "MIT", "Kirill Biakov and contributors", "https://github.com/Qawaz/compose-code-editor", "https://github.com/Qawaz/compose-code-editor/tree/2.0.3", "MIT-zh.txt", "https://opensource.org/license/mit/"),
    ManualLicenseEntry("com.github.yalantis:ucrop", "uCrop", "2.2.10", "Apache-2.0", "Yalantis", "https://github.com/Yalantis/uCrop", "https://github.com/Yalantis/uCrop/tree/2.2.10", "Apache-2.0-zh.txt", "https://www.apache.org/licenses/LICENSE-2.0"),
)

private val spdxLicenseAssets = mapOf(
    "Apache-2.0" to "Apache-2.0-zh.txt",
    "MIT" to "MIT-zh.txt",
    "BSD-2-Clause" to "BSD-2-Clause-zh.txt",
    "BSD-3-Clause" to "BSD-3-Clause-zh.txt",
    "GPL-2.0-only" to "GPL-2.0-zh.txt",
    "GPL-2.0-or-later" to "GPL-2.0-zh.txt",
    "GPL-3.0-only" to "GPL-3.0-zh.txt",
    "GPL-3.0-or-later" to "GPL-3.0-zh.txt",
    "LGPL-2.1-only" to "LGPL-2.1-zh.txt",
    "LGPL-2.1-or-later" to "LGPL-2.1-zh.txt",
    "LGPL-3.0-only" to "LGPL-3.0-zh.txt",
    "LGPL-3.0-or-later" to "LGPL-3.0-zh.txt",
    "EPL-1.0" to "EPL-1.0-zh.txt",
)

private val spdxLicenseUrls = mapOf(
    "Apache-2.0" to "https://www.apache.org/licenses/LICENSE-2.0",
    "MIT" to "https://opensource.org/license/mit/",
    "BSD-2-Clause" to "https://opensource.org/license/bsd-2-clause/",
    "BSD-3-Clause" to "https://opensource.org/license/bsd-3-clause/",
    "EPL-1.0" to "https://www.eclipse.org/legal/epl-v10.html",
    "GPL-2.0-only" to "https://www.gnu.org/licenses/old-licenses/gpl-2.0.html",
    "GPL-2.0-or-later" to "https://www.gnu.org/licenses/old-licenses/gpl-2.0.html",
    "GPL-3.0-only" to "https://www.gnu.org/licenses/gpl-3.0.html",
    "GPL-3.0-or-later" to "https://www.gnu.org/licenses/gpl-3.0.html",
    "LGPL-2.1-only" to "https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html",
    "LGPL-2.1-or-later" to "https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html",
    "LGPL-3.0-only" to "https://www.gnu.org/licenses/lgpl-3.0.html",
    "LGPL-3.0-or-later" to "https://www.gnu.org/licenses/lgpl-3.0.html",
)

private fun Context.readLicenseAsset(assetName: String): String =
    runCatching { assets.open("licenses/$assetName").bufferedReader().use { it.readText() } }.getOrDefault("")

private fun Context.licenseTextFor(spdxId: String): Pair<String, String?> {
    val assetName = spdxLicenseAssets[spdxId]
    val offline = assetName?.let(::readLicenseAsset).orEmpty()
    return offline to spdxLicenseUrls[spdxId]
}

private fun Context.readAboutLibrariesEntries(): List<LicenseEntry> {
    val json = resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
    val libs = Libs.Builder().withJson(json).build()
    return libs.libraries.map { library ->
        val license = library.licenses.firstOrNull()
        val licenseId = license?.spdxId?.takeIf { it.isNotBlank() }
            ?: license?.name?.takeIf { it.isNotBlank() }
            .orEmpty()
        val (licenseText, fallbackUrl) = licenseTextFor(licenseId)
        val website = library.website?.takeIf { it.isNotBlank() }
        val sourceCode = library.scm?.url?.takeIf { it.isNotBlank() }
        LicenseEntry(
            uniqueId = library.uniqueId,
            component = library.name ?: library.uniqueId,
            version = library.artifactVersion.orEmpty(),
            license = licenseId,
            copyright = library.organization?.name ?: library.developers.firstOrNull()?.name.orEmpty(),
            website = website,
            sourceCode = sourceCode,
            licenseText = licenseText,
            officialLicenseUrl = license?.url?.takeIf { it.isNotBlank() } ?: fallbackUrl ?: website ?: sourceCode,
        )
    }
}

internal fun loadLicenseEntries(context: Context): List<LicenseEntry> {
    val automatic = runCatching { context.readAboutLibrariesEntries() }.getOrDefault(emptyList())
    val manual = manualBundledRuntimeAttributions.map { entry ->
        LicenseEntry(entry.uniqueId, entry.component, entry.version, entry.license, entry.copyright, entry.website, entry.sourceCode,
            entry.assetName.takeIf { it.isNotBlank() }?.let(context::readLicenseAsset).orEmpty(), entry.officialLicenseUrl)
    }
    return mergeLicenseEntries(automatic, manual).sortedBy { it.component.lowercase() }
}

internal fun mergeLicenseEntries(automatic: List<LicenseEntry>, manual: List<LicenseEntry>): List<LicenseEntry> {
    val manualById = manual.associateBy { it.uniqueId }
    val automaticById = automatic.associateBy { it.uniqueId }
    return (automaticById.keys + manualById.keys).distinct().map { id ->
        val automaticEntry = automaticById[id]
        val manualEntry = manualById[id]
        when {
            automaticEntry == null -> manualEntry!!
            manualEntry == null -> automaticEntry
            else -> LicenseEntry(
                uniqueId = id,
                component = manualEntry.component.ifBlank { automaticEntry.component },
                version = manualEntry.version.ifBlank { automaticEntry.version },
                license = manualEntry.license.ifBlank { automaticEntry.license },
                copyright = manualEntry.copyright.ifBlank { automaticEntry.copyright },
                website = manualEntry.website ?: automaticEntry.website,
                sourceCode = manualEntry.sourceCode ?: automaticEntry.sourceCode,
                licenseText = manualEntry.licenseText.ifBlank { automaticEntry.licenseText },
                officialLicenseUrl = manualEntry.officialLicenseUrl ?: automaticEntry.officialLicenseUrl,
            )
        }
    }
}

@Composable
fun OpenSourceLicensesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val entries = remember(context) { loadLicenseEntries(context) }
    var selected by remember { mutableStateOf<LicenseEntry?>(null) }
    val listState = rememberLazyListState()
    BackHandler(enabled = selected != null) { selected = null }
    AnimatedContent(
        targetState = selected,
        transitionSpec = { VdsMotion.fadeContent },
        label = "licenseNavigation",
    ) { entry ->
        if (entry != null) {
            LicenseDetail(entry = entry, onBack = { selected = null })
        } else {
            LicenseList(entries = entries, listState = listState, onBack = onBack, onSelect = { selected = it })
        }
    }
}

@Composable
private fun LicenseList(
    entries: List<LicenseEntry>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onBack: () -> Unit,
    onSelect: (LicenseEntry) -> Unit,
) {
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("开源许可证", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), state = listState) {
            items(entries, key = { it.uniqueId }) { entry ->
                LicenseRow(entry, onClick = { onSelect(entry) })
            }
        }
    }
}

@Composable
private fun LicenseRow(entry: LicenseEntry, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(entry.component, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text("${entry.version} · ${entry.license}", style = MaterialTheme.typography.bodySmall)
        Text(entry.copyright, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider()
}

@Composable
private fun LicenseLinks(entry: LicenseEntry, onOpen: (String) -> Unit) {
    val projectLinks = listOfNotNull(
        entry.website?.let { "项目主页" to it },
        entry.sourceCode?.let { "源代码" to it },
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (projectLinks.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                projectLinks.forEach { (label, url) ->
                    Button(onClick = { onOpen(url) }, modifier = Modifier.weight(1f)) { Text(label) }
                }
            }
        }
        entry.officialLicenseUrl?.let { url ->
            TextButton(onClick = { onOpen(url) }) {
                Icon(Icons.Filled.OpenInNew, null)
                Spacer(Modifier.width(4.dp))
                Text("官方许可证")
            }
        }
    }
}

@Composable
private fun LicenseDetail(entry: LicenseEntry, onBack: () -> Unit) {
    val context = LocalContext.current
    var linkError by remember { mutableStateOf<String?>(null) }
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(entry.component, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("${entry.version} · ${entry.license}", style = MaterialTheme.typography.titleSmall)
                Text(entry.copyright, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LicenseLinks(entry) { url -> linkError = context.openLicenseUrl(url) }
                    linkError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
            item {
                if (entry.component == "MariaDB Server") {
                    Text("说明：本应用内置 MariaDB Server 10.11.4 运行时，并以单独进程方式运行。", style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                Text(entry.licenseText.ifBlank { "暂未收录中文译文" }, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

private fun Context.openLicenseUrl(url: String): String? = runCatching {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    null
}.getOrElse {
    Toast.makeText(this, "无法打开链接，请检查浏览器或网络设置", Toast.LENGTH_SHORT).show()
    "链接打开失败"
}
