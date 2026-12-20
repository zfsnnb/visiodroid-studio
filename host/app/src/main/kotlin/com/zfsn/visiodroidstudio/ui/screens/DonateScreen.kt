@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.zfsn.visiodroidstudio.ui.screens

import com.zfsn.visiodroidstudio.OpenSourceConfig
import android.content.Intent
import android.net.Uri
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.zfsn.visiodroidstudio.R
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import java.math.BigDecimal

// ==========================================
// 数据模型
// ==========================================
data class DonorInfo(
    val name: String,
    val amount: String,
    val date: String,
    val msg: String,
    val qqUin: String = "",
    val id: String = "",
)

internal fun donorStableKey(donor: DonorInfo, index: Int): String =
    donor.id.ifBlank { donor.qqUin.ifBlank { "${donor.name}|${donor.date}|${donor.amount}" } }

internal fun formatDonateAmount(amount: String): String {
    val prefix = amount.takeWhile { !it.isDigit() && it != '.' }
    val number = amount.removePrefix(prefix).trim()
    return runCatching { prefix + BigDecimal(number).stripTrailingZeros().toPlainString() }
        .getOrDefault(amount)
}

private const val DonorCardBaseHeightDp = 128f
private const val DonorNameSlotBaseHeightDp = 20f
private const val DonorAmountSlotBaseHeightDp = 18f
private const val DonorGridSpacingDp = 12f

internal data class DonorGridLayout(
    val rowCount: Int,
    val cardHeightDp: Float,
    val nameSlotHeightDp: Float,
    val amountSlotHeightDp: Float,
    val gridHeightDp: Float
)

internal fun calculateDonorGridLayout(itemCount: Int, fontScale: Float): DonorGridLayout {
    val safeItemCount = itemCount.coerceAtLeast(0)
    val rowCount = safeItemCount / 3 + if (safeItemCount % 3 == 0) 0 else 1
    val scale = fontScale.coerceAtLeast(1f)
    val cardHeightDp = DonorCardBaseHeightDp * scale
    val gridHeightDp = if (rowCount == 0) 0f else {
        cardHeightDp * rowCount + DonorGridSpacingDp * (rowCount - 1)
    }
    return DonorGridLayout(
        rowCount = rowCount,
        cardHeightDp = cardHeightDp,
        nameSlotHeightDp = DonorNameSlotBaseHeightDp * scale,
        amountSlotHeightDp = DonorAmountSlotBaseHeightDp * scale,
        gridHeightDp = gridHeightDp
    )
}

// ==========================================
// 统一卡片 & 标题组件
// ==========================================
@Composable
private fun SectionCard(
    modifier: Modifier = Modifier,
    elevation: Dp = 2.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = elevation),
        content = { Column(modifier = Modifier.padding(16.dp), content = content) }
    )
}

@Composable
private fun SectionTitle(icon: ImageVector, tint: Color, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
    }
}

// ==========================================
// 赞赏页面主体
// ==========================================
@Composable
fun DonateScreen(onBack: () -> Unit, onOpenSourceLicenses: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    var selectedDonor by remember { mutableStateOf<DonorInfo?>(null) }
    var heroBgHidden by remember { mutableStateOf(false) }
    var donorsExpanded by remember { mutableStateOf(false) }
    var showDonorSubmissionDialog by remember { mutableStateOf(false) }

    // ── 赞赏名单 ──────────────────────────────────────────────────────────────
 val fallbackDonors = remember { listOf(
    DonorInfo(
        name = "晨启",
        amount = "¥1",
        date = "2026-07-22",
        msg = "代码编出少年梦，晨启带你闯编程",
        qqUin = "3031028793"
    ),
    DonorInfo(
        name = "愿",
        amount = "¥1",
        date = "2026-07-22",
        msg = "电量告急，将军救急！",
        qqUin = "2254826774"
    ),
    DonorInfo(
        name = "熙宁",
        amount = "¥10",
        date = "2026-07-22",
        msg = "🈚️",
        qqUin = "1348013605"
    ),
    DonorInfo(
        name = "震惊长安D1犬",
        amount = "¥7.00",
        date = "2026-05-19",
        msg = "支持一下，界面清爽，功能实用，使用体验挺好的。希望开发者继续维护更新，越做越好！",
        qqUin = "2110058696"
    ),
    DonorInfo(
        name = "迷茫时",
        amount = "¥10.4",
        date = "2026-05-10",
        msg = "感谢作者开发这款编辑器！之前多款软件都解决不了我的问题，您的工具完美攻克痛点，使用体验很好。感谢用心创作，祝您一切顺利！",
        qqUin = "3113521392"
    ),
    DonorInfo(
        name = "小土",
        amount = "¥15",
        date = "2026-05-23",
        msg = "一点心意，支持开发者！工具很好用，期待后续更多新功能，加油！",
        qqUin = "1826007119"
    ),
    DonorInfo(
        name = "臭企鹅",
        amount = "¥0.78",
        date = "2026-05-23",
        msg = "感谢做出这么好用的编辑器\n凑企鹅都会飞起来了\n太好用了又好看😋",
        qqUin = "1919854243"
    ),
    DonorInfo(
        name = "佩莉诺喵🍥🏳️‍⚧️",
        amount = "¥10",
        date = "2026-04-19",
        msg = "想要提高编程能力吗？想要参加各种比赛吗？那就来找我买雌二凝胶！！",
        qqUin = "2917473425"
    ),
     DonorInfo(
         name = "幻想",
        amount = "¥50",
        date = "2026-05-24",  
        msg = "广告位赞助",
         qqUin = "2974560682"
     ),
    DonorInfo(
        name = "灵风",
        amount = "¥4.00",
        date = "2026-07-15",
        msg = "支持一下",
        qqUin = "3925525187"
    ),
    DonorInfo(
        name = "房管吖",
        amount = "¥9.00",
        date = "2026-07-15",
        msg = "支持一下",
        qqUin = "3767661942"
    ),
    DonorInfo(
        name = "赤红",
        amount = "¥2.00",
        date = "2026-07-16",
        msg = "我要跟呆毛玩原神",
        qqUin = "1504364233"
    ),
    DonorInfo(
        name = "GET H₂O",
        amount = "¥18.8",
        date = "2026-07-16",
        msg = "扣一看腿",
        qqUin = "2687664698"
    ),
    DonorInfo(
        name = "天少",
        amount = "¥3",
        date = "2026-08-12",
        msg = "1+1等于几？",
        qqUin = "357250625"
    ),
    DonorInfo(
        name = "FrontWhite",
        amount = "¥3",
        date = "2026-08-12",
        msg = "追风520",
        qqUin = "3432410579"
    ),
) }
    var donors by remember { mutableStateOf(fallbackDonors) }
    LaunchedEffect(Unit) {
        UpdateRemoteClient.fetchDonors()?.let { donors = it }
    }


    fun launchQQ(uin: String, isGroup: Boolean) {
        val uriStr = if (isGroup)
            "mqqapi://group/join_troop?src_type=internal&version=1&troop_uin=$uin&subsource_id=1030&is_need_jump_aio=1"
        else
            "mqqapi://card/show_pslcard?src_type=internal&source=sharecard&version=1&uin=$uin"
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uriStr))
                .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        } catch (e: Exception) {
            Toast.makeText(context, "无法唤起QQ，请手动添加：$uin", Toast.LENGTH_SHORT).show()
        }
    }

    fun openUrl(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        } catch (e: Exception) {
            Toast.makeText(context, "无法打开链接", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("赞赏与致谢", fontWeight = FontWeight.Black) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
        ) {

            // ─────────────────────────────────────────────────────────────
            // ① 顶部英雄区
            // ─────────────────────────────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(220.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .shadow(8.dp, RoundedCornerShape(28.dp))
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = { heroBgHidden = true },
                            onTap = { if (heroBgHidden) heroBgHidden = false }
                        )
                    }
            ) {
                Image(
                    painter = painterResource(id = R.drawable.vds),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                val overlayAlpha by animateFloatAsState(
                    targetValue = if (heroBgHidden) 0f else 1f,
                    animationSpec = tween(200), label = "overlayAlpha"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = overlayAlpha }
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.05f),
                                    0.35f to Color.Black.copy(alpha = 0.38f),
                                    1.0f to Color.Black.copy(alpha = 0.82f)
                                )
                            )
                        )
                )
                val textAlpha by animateFloatAsState(
                    targetValue = if (heroBgHidden) 0f else 1f,
                    animationSpec = tween(180), label = "textAlpha"
                )
                val textOffsetY by animateFloatAsState(
                    targetValue = if (heroBgHidden) 20f else 0f,
                    animationSpec = tween(200), label = "textOffsetY"
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 28.dp, start = 16.dp, end = 16.dp)
                        .graphicsLayer { alpha = textAlpha; translationY = textOffsetY },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val heartScale by rememberInfiniteTransition(label = "heart").animateFloat(
                        initialValue = 1f, targetValue = 1.18f,
                        animationSpec = infiniteRepeatable(
                            tween(800, easing = EaseInOutSine),
                            RepeatMode.Reverse
                        ), label = "heartScale"
                    )
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = Color(0xFFFF6B6B),
                        modifier = Modifier
                            .size(36.dp)
                            .graphicsLayer { scaleX = heartScale; scaleY = heartScale }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "感谢每一份支持",
                        fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = Color.White,
                        style = LocalTextStyle.current.copy(
                            shadow = Shadow(Color.Black.copy(alpha = 0.7f), blurRadius = 8f)
                        )
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "你的赞赏是我持续更新的最大动力",
                        fontSize = 13.sp, color = Color.White.copy(alpha = 0.9f),
                        style = LocalTextStyle.current.copy(
                            shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f)
                        )
                    )
                }
                val hintAlpha by animateFloatAsState(
                    targetValue = if (heroBgHidden) 1f else 0f,
                    animationSpec = tween(150), label = "hintAlpha"
                )
                Text(
                    "点击恢复",
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp)
                        .graphicsLayer { alpha = hintAlpha },
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f),
                    style = LocalTextStyle.current.copy(
                        shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 4f)
                    )
                )
            }

            Spacer(Modifier.height(16.dp))

            // ─────────────────────────────────────────────────────────────
            // ② 赞赏入口卡片
            // ─────────────────────────────────────────────────────────────
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE91E63).copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Favorite, null,
                            tint = Color(0xFFE91E63), modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("赞赏开发者",
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.titleMedium)
                        Text("免费使用 · 持续维护 · 自愿支持",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE91E63).copy(alpha = 0.8f),
                            fontWeight = FontWeight.Medium)
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    "如果 VisioDroid Studio 帮到了你，一杯咖啡的心意将是我持续迭代的最大动力 ☕",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp
                )
                Spacer(Modifier.height(16.dp))
                
                // 去掉了原本的微信和支付宝按钮，直接使用 QQ 联系赞赏
                OutlinedButton(
                    onClick = { if (OpenSourceConfig.AUTHOR_QQ.isNotBlank()) launchQQ(OpenSourceConfig.AUTHOR_QQ, false) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(13.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Icon(Icons.Rounded.Chat, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("QQ 联系开发者赞助", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Favorite, null,
                        tint = Color(0xFFE91E63).copy(alpha = 0.6f),
                        modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "已有 ${donors.size} 位朋友赞赏了本项目，感谢每一份心意",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            // ─────────────────────────────────────────────────────────────
            // ③ 致谢说明
            // ─────────────────────────────────────────────────────────────
            SectionCard {
                SectionTitle(Icons.Rounded.EmojiEvents, MaterialTheme.colorScheme.primary, "致谢")
                Spacer(Modifier.height(12.dp))

                val thankItems = listOf(
                    Triple(Icons.Rounded.Group, "所有提交反馈、建议的用户", "你们的意见让 VDS 持续进步"),
                    Triple(Icons.Rounded.BugReport, "提交 Bug 报告的用户", "正是你们，让每次版本更加稳定"),
                    Triple(Icons.Rounded.Share, "帮助传播与推荐 VDS 的朋友", "口碑相传，让更多开发者受益"),
                    Triple(Icons.Rounded.Lightbulb, "开源社区的每一位贡献者", "站在巨人的肩膀上，才能走得更远"),
                    Triple(Icons.Rounded.School, "提供学习资料的技术博主", "无私分享的精神，是开发者成长的养分"),
                )

                thankItems.forEachIndexed { index, (icon, title, subDesc) ->
                    if (index > 0) Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f).offset(y = (-2).dp)) {
                            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(subDesc, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(
                        "\"每行代码皆怀执着，每次迭代皆守初心，感谢你们，让热爱皆有意义\"",
                        fontStyle = FontStyle.Italic,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // ─────────────────────────────────────────────────────────────
            // ⑤ 赞赏名单
            // ─────────────────────────────────────────────────────────────
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Stars, null,
                        tint = Color(0xFFFFB300), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("赞赏名单", fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFFFB300).copy(alpha = 0.15f)
                    ) {
                        Text(
                            "共 ${donors.size} 人",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE65100), fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))

                if (donors.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.FavoriteBorder, null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("暂无赞赏记录，成为第一个支持者吧！",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center)
                        }
                    }
                } else {
                    val visibleDonors = if (donorsExpanded) donors.take(30) else donors.take(6)
                    val donorGridLayout = calculateDonorGridLayout(visibleDonors.size, density.fontScale)
                    AnimatedVisibility(
                        visible = true,
                        enter = VdsMotion.fadeEnter + expandVertically(),
                        exit = VdsMotion.fadeExit + shrinkVertically()
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(donorGridLayout.gridHeightDp.dp),
                            verticalArrangement = Arrangement.spacedBy(DonorGridSpacingDp.dp),
                            horizontalArrangement = Arrangement.spacedBy(DonorGridSpacingDp.dp),
                            userScrollEnabled = false
                        ) {
                            itemsIndexed(visibleDonors, key = { index, donor -> donorStableKey(donor, index) }) { _, donor ->
                                DonorCard(
                                    donor = donor,
                                    onClick = { selectedDonor = donor },
                                    modifier = Modifier.fillMaxWidth(),
                                    cardHeight = donorGridLayout.cardHeightDp.dp,
                                    nameSlotHeight = donorGridLayout.nameSlotHeightDp.dp,
                                    amountSlotHeight = donorGridLayout.amountSlotHeightDp.dp
                                )
                            }
                        }
                    }
                    if (donors.size > 6) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = { donorsExpanded = !donorsExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                if (donorsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                null, modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (donorsExpanded) "收起" else "展开全部 ${donors.size} 位赞赏者",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(thickness = 0.5.dp)
                Spacer(Modifier.height(10.dp))
                Text(
                    "点击赞赏者查看留言 · 赞助后联系开发者上榜",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
                TextButton(
                    onClick = { showDonorSubmissionDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.EditNote, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("赞助名单补录")
                }
            }

            Spacer(Modifier.height(16.dp))

             Button(onClick = onOpenSourceLicenses, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                 Icon(Icons.Rounded.Code, null)
                 Spacer(Modifier.width(8.dp))
                  Text("开源许可证")
              }

            Spacer(Modifier.height(40.dp))
        }

        // ── 赞赏者详情弹窗 ───────────────────────────────────────────────────
        selectedDonor?.let { donor ->
            AlertDialog(
                onDismissRequest = { selectedDonor = null },
                icon = {
                    if (donor.qqUin.isNotEmpty()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data("https://q1.qlogo.cn/g?b=qq&nk=${donor.qqUin}&s=100")
                                .crossfade(true).build(),
                            contentDescription = donor.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(56.dp).clip(CircleShape)
                        )
                    } else {
                        Icon(Icons.Rounded.Favorite, null, tint = Color(0xFFE91E63))
                    }
                },
                title = { Text(donor.name, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("赞赏：${formatDonateAmount(donor.amount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold)
                                Text(donor.date, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text("留言：${donor.msg}",
                            style = MaterialTheme.typography.bodyMedium, lineHeight = 22.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { selectedDonor = null }) { Text("关闭") }
                }
            )
        }
        if (showDonorSubmissionDialog) {
            AlertDialog(
                onDismissRequest = { showDonorSubmissionDialog = false },
                icon = { Icon(Icons.Rounded.EditNote, null) },
                title = { Text("赞助名单补录") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "部分已赞助但尚未上榜的朋友，请将赞助截图和以下信息发给开发者。",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            SelectionContainer {
                                Text(
                                    "名称：\nQQ号：\n留言：\n金额：",
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showDonorSubmissionDialog = false }) { Text("知道了") }
                }
            )
        }
    }
}

// ==========================================
// 赞赏者头像卡片（仅金额）
// ==========================================
@Composable
fun DonorCard(
    donor: DonorInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardHeight: Dp,
    nameSlotHeight: Dp,
    amountSlotHeight: Dp
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .height(cardHeight)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            if (donor.qqUin.isNotEmpty()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data("https://q1.qlogo.cn/g?b=qq&nk=${donor.qqUin}&s=100")
                        .crossfade(true).build(),
                    contentDescription = donor.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .border(2.dp, Color(0xFFE91E63), CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(donor.name.take(1), fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            Surface(shape = CircleShape, color = Color(0xFFE91E63),
                modifier = Modifier.size(18.dp)) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(Icons.Rounded.Favorite, null,
                        tint = Color.White, modifier = Modifier.size(10.dp))
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(nameSlotHeight),
            contentAlignment = Alignment.Center
        ) {
            Text(donor.name, style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth())
        }
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = Color(0xFFE91E63).copy(alpha = 0.12f),
            modifier = Modifier.height(amountSlotHeight)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(formatDonateAmount(donor.amount),
                    modifier = Modifier.padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFE91E63), fontSize = 10.sp)
            }
        }
    }
}
