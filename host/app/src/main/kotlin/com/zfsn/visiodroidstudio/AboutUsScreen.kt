@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.zfsn.visiodroidstudio.ui.screens

import com.zfsn.visiodroidstudio.OpenSourceConfig
import android.content.Intent
import android.net.Uri
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.ui.res.painterResource
import com.zfsn.visiodroidstudio.BuildConfig
import com.zfsn.visiodroidstudio.R

// ==========================================
// 强化版数据模型
// ==========================================
data class TechFeature(val title: String, val desc: String, val icon: ImageVector, val color: Color)
data class PartnerProject(val name: String, val subTitle: String, val desc: String, val url: String)

// ==========================================
// 复用组件（必须放在 AboutUsScreen 函数外面！）
// ==========================================
@Composable
fun SectionCard(title: String, icon: ImageVector, content: @Composable () -> Unit) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(title, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
fun FeatureTile(tech: TechFeature, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(18.dp),
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tech.color.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(tech.icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = tech.color)
        }
        Text(
            tech.title,
            fontWeight = FontWeight.ExtraBold,
            style = MaterialTheme.typography.titleSmall,
            lineHeight = 19.sp,
        )
        Text(
            tech.desc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 17.sp,
        )
    }
}

@Composable
fun TechRow(tech: TechFeature) {
    Row(modifier = Modifier.padding(vertical = 4.dp)) {
        Icon(tech.icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = tech.color)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.offset(y = (-3).dp)) {
            Text(tech.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = tech.color)
            Text(
                tech.desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
fun ServiceChip(text: String, icon: ImageVector) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

// ==========================================
// 主屏幕组件
// ==========================================
@Composable
fun AboutUsScreen(
    onBack: () -> Unit,
    onOpenAdsDiagnostics: () -> Unit = {},
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // --- 交互状态 ---
    var showEgg by remember { mutableStateOf(false) }
    var showPartnerRule by remember { mutableStateOf(false) }
    var showDeveloperUnlock by remember { mutableStateOf(false) }

    var clickCount by remember { mutableIntStateOf(0) }
    var lastClickTime by remember { mutableLongStateOf(0L) }
    var eggClickCount by remember { mutableIntStateOf(0) }
    var lastEggClickTime by remember { mutableLongStateOf(0L) }

    // --- 随机彩蛋文案列表 ---
    val eggTexts = listOf(
        "在无人问津的时光里深耕，于代码行间藏下热忱。那些孤独的坚持、未说出口的遗憾，终会化作照亮前路的光，敬每一个执着的赶路人。",
        "山河辽阔，岁月漫长，我们都在各自的征途上跌撞前行。愿这份藏于软件中的彩蛋，能温暖你偶尔迷茫的时刻，也致敬你从未放弃的热爱与孤勇。",
        "每一行代码都承载着执着，每一次迭代都藏着不为人知的坚持。纵使前路有风雨、有孤独，也愿你以初心为帆，以热爱为桨，奔赴属于自己的远方。",
        "小众的热爱从不孤单，沉默的坚持终有回响。这个彩蛋，献给那些在深夜里调试代码、在迷茫中坚守方向的同路人——愿你历尽千帆，归来仍有热血。",
        "代码写尽世间百态，键盘敲碎岁月尘埃。那些不被理解的执着、独自扛下的压力，终会在某个瞬间绽放意义，敬所有默默坚守的创作者。",
        "山河依旧，热爱未凉。纵使前路漫漫、孤身一人，也愿你带着这份藏于细节的温暖，在追求极致的路上，不负时光，不负自己。",
        "于喧嚣世间寻一片净土，于代码深处守一份纯粹。那些孤独的深夜、反复的调试，都是通往理想的阶梯，愿你初心不改，终将璀璨。",
        "岁月无声，坚持有痕。每一次版本迭代，都是对热爱的致敬；每一个隐藏彩蛋，都是与同频者的约定——愿你披荆斩棘，终遇坦途。",
        "孤勇赴梦，不负韶华。软件如舟，载着初心与执着；彩蛋如星，照亮偶尔迷茫的航程，愿你乘风破浪，始终保持对世界的热忱。",
        "藏于代码的温柔，献给懂的人。那些不为人知的付出、默默承受的委屈，终将化作成长的勋章，愿你历经沧桑，依旧眼里有光。"
    )

    // 随机获取一条文案（每次触发彩蛋时重新随机）
    val randomEggText = remember(showEgg) { eggTexts.random() }

    // --- 极速跳转逻辑 ---
    val launchQQ = { uin: String, isGroup: Boolean ->
        val uriStr = if (isGroup) {
            "mqqapi://group/join_troop?src_type=internal&version=1&troop_uin=$uin&subsource_id=1030&is_need_jump_aio=1"
        } else {
            "mqqapi://card/show_pslcard?src_type=internal&source=sharecard&version=1&uin=$uin"
        }
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (e: Exception) {
            Toast.makeText(context, "无法唤起QQ，请手动添加：$uin", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("关于 VisioDroid", fontWeight = FontWeight.Black) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") } },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // -----------------------------------------------------------
            // 1. 顶部视觉区
            // -----------------------------------------------------------
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher),
                    contentDescription = "App Logo",
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            val now = System.currentTimeMillis()
                            if (now - lastClickTime < 500) clickCount++ else clickCount = 1
                            lastClickTime = now
                            if (clickCount >= 7) {
                                showDeveloperUnlock = true
                                clickCount = 0
                            }
                        },
                    contentScale = ContentScale.Crop
                )


                Spacer(modifier = Modifier.height(16.dp))
                Text("VisioDroid Studio", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)

                // 版本号彩蛋与开发者入口分开计数，避免相互打断。
                Surface(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clip(CircleShape)
                        .clickable {
                            val now = System.currentTimeMillis()
                            if (now - lastEggClickTime < 500) eggClickCount++ else eggClickCount = 1
                            lastEggClickTime = now
                            if (eggClickCount >= 5) {
                                showEgg = true
                                eggClickCount = 0
                            }
                        },
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        "Version ${BuildConfig.VERSION_NAME}",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    "为前端开发者量身打造的高效集成编辑器",
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // -----------------------------------------------------------
            // 2. 作者简介
            // -----------------------------------------------------------
            SectionCard(title = "作者简介", icon = Icons.Rounded.Face) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = "https://q1.qlogo.cn/g?b=qq&nk=&s=100",
                        contentDescription = "Avatar",
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "追风少年",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "独立开发者 · VisioDroid Creator",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = "\"信仰如山，阔步向前\"",
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // -----------------------------------------------------------
            // 3. 功能全景
            // -----------------------------------------------------------
            SectionCard(title = "功能全景", icon = Icons.Rounded.AutoAwesome) {
                val techs = listOf(
                    TechFeature(
                        "MCP 智能工具链",
                        "一键启动本机 MCP 服务，让 AI 客户端在授权项目内完成读写、检索与自动化操作。",
                        Icons.Rounded.SmartToy,
                        Color(0xFF6C4DFF)
                    ),
                    TechFeature(
                        "多 Runtime 真机构建",
                        "Node、PHP、JDK 与 Gradle 运行时协同，支持预览、调试、签名打包与 APK 产物导出。",
                        Icons.Rounded.Terminal,
                        Color(0xFF00796B)
                    ),
                    TechFeature(
                        "全栈项目工作区",
                        "Web、APK、PHP、Node 多类型项目统一管理，多标签编辑并持续保存草稿与视口状态。",
                        Icons.Rounded.Dashboard,
                        Color(0xFF1976D2)
                    ),
                    TechFeature(
                        "云端备份与多端同步",
                        "支持 WebDAV、FTP/FTPS 等云端备份，项目、配置与账号资料可随账号安全同步。",
                        Icons.Rounded.CloudSync,
                        Color(0xFF0288D1)
                    ),
                    TechFeature(
                        "插件与 28 项工具箱",
                        "插件扩展、VDS 调试控制台与 28 项开发者工具，覆盖编码、转换、诊断与安全处理。",
                        Icons.Rounded.Extension,
                        Color(0xFF7B1FA2)
                    ),
                    TechFeature(
                        "隐私与安全防护",
                        "本地沙箱、加密通信与细粒度项目授权，敏感数据留在设备，关键操作可追踪。",
                        Icons.Rounded.Security,
                        Color(0xFFC62828)
                    )
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    techs.forEach { TechRow(it) }
                }
            }

            // -----------------------------------------------------------
            // 4. 商业合作 (带点击逻辑)
            // -----------------------------------------------------------
            SectionCard(title = "商业合作", icon = Icons.Rounded.Business) {
                Column {
                    Text(
                        "专业提供 Android 应用定制、网页转 APK、APK 深度定制、应用加固保护及复杂功能插件开发等服务，如需合作可直接联系开发者。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { launchQQ("", false) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("点击联系开发者")
                    }
                }
            }

            // -----------------------------------------------------------
            // 5. 友情软件 (带申请入驻功能)
            // -----------------------------------------------------------
            SectionCard(title = "友情软件", icon = Icons.Rounded.Share) {
                val friends = listOf(
                    PartnerProject("Webx", "Web编辑器", "团队另款自研Web前端编辑器", "https://toolx.top"),
                )
                Column {
                    friends.forEachIndexed { index, app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    app.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = if (index == 0) Color.Red else Color.Unspecified
                                )
                                Text(
                                    app.desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (index == 0) {
                                        Color(0xFFE65100)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.url))) }) {
                                Text("查看")
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    // 申请入驻按钮
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .clickable { launchQQ("", false) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "申请入驻 / 友情链接",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { showPartnerRule = true }, modifier = Modifier.size(24.dp)) {
                            Icon(
                                Icons.AutoMirrored.Rounded.HelpOutline,
                                contentDescription = "查看申请规则",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            

            // -----------------------------------------------------------
            // 6. 软件官网（圆角可点击卡片）
            // -----------------------------------------------------------
            Surface(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(OpenSourceConfig.HOMEPAGE))
                                .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        )
                    }.onFailure {
                        Toast.makeText(context, "无法打开软件官网", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "软件官网",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "开源仓库 · 查看最新版本与文档",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "打开软件官网",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 加群
            Box(Modifier.padding(16.dp)) {
                Button(
                    onClick = { launchQQ("703978436", true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Groups, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("加入官方交流群", fontWeight = FontWeight.Bold)
                }
            }

            // -----------------------------------------------------------
            // 8. 版权信息
            // -----------------------------------------------------------
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Copyright © 2026 VisioDroid Studio",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Powered by 追风少年",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }

            // --- 弹窗逻辑 ---
            if (showPartnerRule) {
                AlertDialog(
                    onDismissRequest = { showPartnerRule = false },
                    title = { Text("申请规则") },
                    text = {
                        Text(
                            "1. 申请方需拥有软件或项目的合法权属，并提供真实描述、准确且可核验的介绍。\n2. 服务需尊重用户隐私，保持稳定访问，并提供有效联系人。\n3. 申请方需接受与本站互链，提交后由作者审核。\n4. 发现侵权、虚假描述、隐私风险、恶意行为或违规内容时，将执行违规移除并保留追责权利。"
                        )
                    },
                    confirmButton = { Button(onClick = { showPartnerRule = false }) { Text("知道了") } }
                )
            }
            // --- 随机彩蛋弹窗 ---
            if (showEgg) {
                AlertDialog(
                    onDismissRequest = { showEgg = false },
                    title = { Text("恭喜发现彩蛋") },
                    text = { Text(randomEggText) },
                    confirmButton = { TextButton(onClick = { showEgg = false }) { Text("继续前进") } }
                )
            }
            if (showDeveloperUnlock) {
                AlertDialog(
                    onDismissRequest = { showDeveloperUnlock = false },
                    title = { Text("开发者诊断入口") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("广告诊断默认隐藏，仅供开发和排障使用。")
                            Text("方式一：在此版本的关于页面快速连续点击顶部应用图标 7 次。")
                            Text("方式二：开发测试时将设置路由设为 all_ads_diagnostics。")
                            Text("方式三：使用 adb shell am start -a vds.action.OPEN_ADS_DIAGNOSTICS 打开。")
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showDeveloperUnlock = false
                            onOpenAdsDiagnostics()
                        }) { Text("打开广告诊断") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDeveloperUnlock = false }) { Text("取消") }
                    },
                )
            }
        }
    }
}
