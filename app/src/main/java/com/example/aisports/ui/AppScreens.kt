package com.example.aisports.ui

import android.app.Activity
import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.aisports.R
import com.example.aisports.data.SelectedStudent
import com.example.aisports.model.PresetDurations
import com.example.aisports.model.SportCatalog
import com.example.aisports.model.SportDefinition
import com.example.aisports.model.SportType
import com.example.aisports.model.TrainingMode

private val BrandBlue = Color(0xFF087FF5)
private val ActiveOrange = Color(0xFFFF8B32)
private val GrassGreen = Color(0xFF2BC47D)
private val DarkText = Color(0xFF102C49)
private val MutedText = Color(0xFF668097)

@Composable
fun HomeScreen(
    onSportClick: (SportDefinition) -> Unit,
    selectedStudent: SelectedStudent?,
    onSelectStudent: () -> Unit,
    onOpenWeeklyStars: () -> Unit,
    onOpenSystemConfig: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var titleTapCount by remember { mutableIntStateOf(0) }
    var lastTitleTapAtMs by remember { mutableLongStateOf(0L) }
    fun handleTitleTap() {
        val now = SystemClock.elapsedRealtime()
        titleTapCount = if (now - lastTitleTapAtMs <= 1_500L) titleTapCount + 1 else 1
        lastTitleTapAtMs = now
        if (titleTapCount >= 5) {
            titleTapCount = 0
            lastTitleTapAtMs = 0L
            onOpenSystemConfig()
        }
    }

    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as Activity).window
        val insetsController = WindowCompat.getInsetsController(window, view)
        val previousLightStatusBars = insetsController.isAppearanceLightStatusBars
        insetsController.isAppearanceLightStatusBars = true
        onDispose {
            insetsController.isAppearanceLightStatusBars = previousLightStatusBars
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFFD9EFFF),
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFFD9EFFF),
                            Color(0xFFF7FAFC),
                            Color(0xFFE8FBF4),
                        ),
                    ),
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                PixelPerfectHome(
                    selectedStudent = selectedStudent,
                    onSelectStudent = onSelectStudent,
                    onOpenWeeklyStars = onOpenWeeklyStars,
                    onTitleTap = ::handleTitleTap,
                    onSportClick = onSportClick,
                )
                Spacer(modifier = Modifier.height(160.dp))
                ReferenceBroadcastSection(onSportClick = onSportClick)
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun PixelPerfectHome(
    selectedStudent: SelectedStudent?,
    onSelectStudent: () -> Unit,
    onOpenWeeklyStars: () -> Unit,
    onTitleTap: () -> Unit,
    onSportClick: (SportDefinition) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1086f / 1449f),
    ) {
        Image(
            painter = painterResource(R.drawable.home_reference_v2),
            contentDescription = selectedStudent?.let { student ->
                "\u4F53\u611F\u8FD0\u52A8\uFF0C" + student.studentName
            } ?: "\u4F53\u611F\u8FD0\u52A8",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize(),
        )
        val unit = maxWidth / 1086f
        val studentName = selectedStudent?.studentName ?: "\u8BF7\u9009\u62E9"
        val studentClass = selectedStudent?.let { student ->
            listOf(student.gradeName, student.className)
                .filter(String::isNotBlank)
                .joinToString(" ")
                .ifBlank { student.studentNo }
        } ?: "\u70B9\u51FB\u9009\u62E9\u5B66\u751F"
        Box(
            modifier = Modifier
                .offset(x = unit * 671f, y = unit * 67f)
                .size(width = unit * 168f, height = unit * 99f)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFFFAFAFA), Color(0xFFF7F8F8)),
                    ),
                ),
        ) {
            Column(
                modifier = Modifier.padding(start = unit * 15f, top = unit * 7f),
            ) {
                Text(
                    text = studentName,
                    color = Color(0xFF0A1F36),
                    fontSize = (unit.value * 25f).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(unit * 145f),
                )
                Text(
                    text = studentClass,
                    color = Color(0xFF596274),
                    fontSize = (unit.value * 17f).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(top = unit * 4f)
                        .width(unit * 145f),
                )
            }
        }
        ReferenceHotspot(
            modifier = Modifier
                .offset(x = unit * 137f, y = unit * 54f)
                .size(width = unit * 304f, height = unit * 104f),
            onClick = onTitleTap,
        )
        ReferenceHotspot(
            modifier = Modifier
                .offset(x = unit * 530f, y = unit * 53f)
                .size(width = unit * 313f, height = unit * 127f),
            onClick = onSelectStudent,
        )
        ReferenceHotspot(
            modifier = Modifier
                .offset(x = unit * 843f, y = unit * 53f)
                .size(width = unit * 194f, height = unit * 127f),
            onClick = onOpenWeeklyStars,
        )
        SportCatalog.find("squat")?.let { sport ->
            ReferenceHotspot(
                modifier = Modifier
                    .offset(x = unit * 62f, y = unit * 288f)
                    .size(width = unit * 305f, height = unit * 394f),
                onClick = { onSportClick(sport) },
            )
        }
        SportCatalog.find("jump_rope")?.let { sport ->
            ReferenceHotspot(
                modifier = Modifier
                    .offset(x = unit * 393f, y = unit * 288f)
                    .size(width = unit * 302f, height = unit * 394f),
                onClick = { onSportClick(sport) },
            )
        }
        SportCatalog.find("jumping_jack")?.let { sport ->
            ReferenceHotspot(
                modifier = Modifier
                    .offset(x = unit * 716f, y = unit * 288f)
                    .size(width = unit * 305f, height = unit * 394f),
                onClick = { onSportClick(sport) },
            )
        }
        SportCatalog.find("fruit_cut")?.let { sport ->
            ReferenceHotspot(
                modifier = Modifier
                    .offset(x = unit * 62f, y = unit * 792f)
                    .size(width = unit * 472f, height = unit * 302f),
                onClick = { onSportClick(sport) },
            )
        }
        SportCatalog.find("rhythm_dance")?.let { sport ->
            ReferenceHotspot(
                modifier = Modifier
                    .offset(x = unit * 552f, y = unit * 792f)
                    .size(width = unit * 468f, height = unit * 302f),
                onClick = { onSportClick(sport) },
            )
        }
        SportCatalog.find("boxing")?.let { sport ->
            ReferenceHotspot(
                modifier = Modifier
                    .offset(x = unit * 62f, y = unit * 1107f)
                    .size(width = unit * 472f, height = unit * 287f),
                onClick = { onSportClick(sport) },
            )
        }
        SportCatalog.find("space_dodge")?.let { sport ->
            ReferenceHotspot(
                modifier = Modifier
                    .offset(x = unit * 552f, y = unit * 1107f)
                    .size(width = unit * 468f, height = unit * 287f),
                onClick = { onSportClick(sport) },
            )
        }
    }
}

@Composable
private fun ReferenceBroadcastSection(
    onSportClick: (SportDefinition) -> Unit,
) {
    val sport = SportCatalog.find("broadcast_exercise_8")
    ReferenceSection(
        imageRes = R.drawable.home_reference_broadcast,
        imageWidth = 934f,
        imageHeight = 281f,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 34.dp),
    ) { unit ->
        if (sport != null) {
            ReferenceHotspot(
                modifier = Modifier
                    .offset(x = unit * 20f, y = unit * 75f)
                    .size(width = unit * 894f, height = unit * 206f),
                onClick = { onSportClick(sport) },
            )
        }
    }
}

@Composable
private fun ReferenceSection(
    imageRes: Int,
    imageWidth: Float,
    imageHeight: Float,
    modifier: Modifier = Modifier,
    hotspots: @Composable (unit: androidx.compose.ui.unit.Dp) -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier.aspectRatio(imageWidth / imageHeight),
    ) {
        Image(
            painter = painterResource(imageRes),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.matchParentSize(),
        )
        hotspots(maxWidth / imageWidth)
    }
}

@Composable
private fun ReferenceHotspot(
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(modifier = modifier.clickable(onClick = onClick))
}
@Composable
fun SportIntroScreen(
    sport: SportDefinition,
    onBack: () -> Unit,
    onStart: (TrainingMode) -> Unit,
    onLeaderboard: () -> Unit,
    onRecords: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var mode by remember(sport.code) { mutableStateOf<TrainingMode>(TrainingMode.Timed(60)) }
    val palette = remember(sport.code) { sportIntroPalette(sport) }
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as Activity).window
        val insetsController = WindowCompat.getInsetsController(window, view)
        val previousLightStatusBars = insetsController.isAppearanceLightStatusBars
        insetsController.isAppearanceLightStatusBars = true
        onDispose {
            insetsController.isAppearanceLightStatusBars = previousLightStatusBars
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFD9EFFF),
                        Color(0xFFF7FAFC),
                        Color(0xFFE8FBF4),
                    ),
                ),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = size.minDimension * 0.28f,
                center = Offset(size.width * 0.94f, size.height * 0.14f),
            )
            drawCircle(
                color = Color(0xFFFFD878).copy(alpha = 0.16f),
                radius = size.minDimension * 0.20f,
                center = Offset(size.width * 0.02f, size.height * 0.62f),
            )
            drawCircle(
                color = GrassGreen.copy(alpha = 0.08f),
                radius = size.minDimension * 0.30f,
                center = Offset(size.width * 0.88f, size.height * 0.92f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            SportIntroTopBar(
                sport = sport,
                onBack = onBack,
            )

            SportIntroHero(
                sport = sport,
                palette = palette,
                modifier = Modifier.padding(horizontal = 18.dp),
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.94f)),
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, top = 16.dp, end = 18.dp),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    SportIntroSectionTitle(
                        title = "运动介绍",
                        accent = palette.accent,
                    )
                    Text(
                        text = sport.introduction,
                        color = MutedText,
                        fontSize = 15.sp,
                        lineHeight = 25.sp,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                }
            }

            if (sport.type == SportType.BASIC_ACTION) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.94f)),
                    shape = RoundedCornerShape(24.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, top = 14.dp, end = 18.dp),
                ) {
                    Column(modifier = Modifier.padding(vertical = 20.dp)) {
                        SportIntroSectionTitle(
                            title = "选择运动时长",
                            accent = ActiveOrange,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                start = 20.dp,
                                top = 16.dp,
                                end = 20.dp,
                            ),
                        ) {
                            items(PresetDurations) { minutes ->
                                SportModeChip(
                                    label = "${minutes}分钟",
                                    selected = mode == TrainingMode.Timed(minutes * 60),
                                    onClick = { mode = TrainingMode.Timed(minutes * 60) },
                                )
                            }
                            item {
                                SportModeChip(
                                    label = "自由运动",
                                    selected = mode == TrainingMode.Free,
                                    onClick = { mode = TrainingMode.Free },
                                )
                            }
                        }
                    }
                }
            } else {
                SportChallengeTip(
                    sport = sport,
                    palette = palette,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, top = 14.dp, end = 18.dp),
                )
            }

            Button(
                onClick = { onStart(mode) },
                modifier = Modifier
                    .padding(start = 18.dp, top = 22.dp, end = 18.dp)
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ActiveOrange,
                    contentColor = Color.White,
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
            ) {
                Text(
                    text = if (sport.implemented) "开始运动  ›" else "查看运动页面  ›",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SportSecondaryAction(
                    text = "查看排行榜",
                    accent = BrandBlue,
                    onClick = onLeaderboard,
                    modifier = Modifier.weight(1f),
                )
                SportSecondaryAction(
                    text = "运动记录",
                    accent = GrassGreen,
                    onClick = onRecords,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private data class SportIntroPalette(
    val start: Color,
    val end: Color,
    val accent: Color,
    val symbol: String,
)

private fun sportIntroPalette(sport: SportDefinition): SportIntroPalette = when (sport.type) {
    SportType.BASIC_ACTION -> SportIntroPalette(
        start = Color(0xFF188DF2),
        end = Color(0xFF56C7F4),
        accent = BrandBlue,
        symbol = when (sport.code) {
            "squat" -> "蹲"
            "jump_rope" -> "跃"
            else -> "跳"
        },
    )
    SportType.FRUIT_CUT -> SportIntroPalette(
        start = Color(0xFF16A873),
        end = Color(0xFF73D878),
        accent = GrassGreen,
        symbol = "果",
    )
    SportType.RHYTHM_DANCE -> SportIntroPalette(
        start = Color(0xFF7157E8),
        end = Color(0xFFB879F1),
        accent = Color(0xFF7C5CE5),
        symbol = "舞",
    )
    SportType.BOXING -> SportIntroPalette(
        start = Color(0xFFFF7A3D),
        end = Color(0xFFFFB34C),
        accent = ActiveOrange,
        symbol = "拳",
    )
    SportType.SPACE_DODGE -> SportIntroPalette(
        start = Color(0xFF315EC8),
        end = Color(0xFF6C8EF4),
        accent = Color(0xFF4269D0),
        symbol = "星",
    )
    SportType.BROADCAST_EXERCISE -> SportIntroPalette(
        start = Color(0xFF19A997),
        end = Color(0xFF55C9A7),
        accent = Color(0xFF1AA58D),
        symbol = "操",
    )
}

@Composable
private fun SportIntroTopBar(
    sport: SportDefinition,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.size(44.dp),
            shape = CircleShape,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.White.copy(alpha = 0.92f),
                contentColor = DarkText,
            ),
            border = BorderStroke(1.dp, Color.White),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        ) {
            Text("‹", fontSize = 30.sp, lineHeight = 30.sp)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 13.dp),
        ) {
            Text(
                text = "运动介绍",
                color = DarkText,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = sport.name,
                color = MutedText,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        Text(
            text = sport.category.title,
            color = BrandBlue,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .background(Color.White.copy(alpha = 0.78f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun SportIntroHero(
    sport: SportDefinition,
    palette: SportIntroPalette,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(palette.start, palette.end)))
            .padding(22.dp),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.10f),
                radius = size.minDimension * 0.48f,
                center = Offset(size.width * 0.96f, size.height * 0.14f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = size.minDimension * 0.24f,
                center = Offset(size.width * 0.70f, size.height * 1.02f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sport.category.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                )
                Text(
                    text = sport.name,
                    color = Color.White,
                    fontSize = 29.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    text = sport.summary,
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 8.dp, end = 8.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(94.dp)
                    .background(Color.White.copy(alpha = 0.18f), CircleShape)
                    .border(2.dp, Color.White.copy(alpha = 0.32f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .background(Color.White.copy(alpha = 0.92f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = palette.symbol,
                        color = palette.accent,
                        fontSize = 31.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
            }
        }
    }
}

@Composable
private fun SportIntroSectionTitle(
    title: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 5.dp, height = 20.dp)
                .background(accent, RoundedCornerShape(50)),
        )
        Text(
            text = title,
            color = DarkText,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@Composable
private fun SportModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) ActiveOrange else Color(0xFFF3F7FC))
            .border(
                width = 1.dp,
                color = if (selected) ActiveOrange else Color(0xFFDCE7F1),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 17.dp, vertical = 10.dp),
    ) {
        Text(
            text = if (selected) "✓ $label" else label,
            color = if (selected) Color.White else MutedText,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun SportChallengeTip(
    sport: SportDefinition,
    palette: SportIntroPalette,
    modifier: Modifier = Modifier,
) {
    val tip = when {
        !sport.implemented -> "当前版本开放页面预览，识别、计分与成绩上传功能即将上线。"
        sport.type == SportType.FRUIT_CUT -> "固定 1 分钟挑战 · 切中水果得分，避开炸弹并保持连击。"
        sport.type == SportType.RHYTHM_DANCE -> "固定 1 分钟挑战 · 跟随音符完成脚步、抬膝和跳跃动作。"
        sport.type == SportType.BOXING -> "固定 1 分钟挑战 · 根据提示完成出拳、格挡和下蹲动作。"
        sport.type == SportType.SPACE_DODGE -> "固定 1 分钟挑战 · 左右闪避、下蹲或跳跃躲开障碍。"
        else -> "跟随标准示范完成动作，保持全身位于摄像头画面内。"
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(palette.accent.copy(alpha = 0.10f))
            .border(1.dp, palette.accent.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(palette.accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (sport.implemented) "!" else "i",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
            )
        }
        Text(
            text = tip,
            color = DarkText,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        )
    }
}

@Composable
private fun SportSecondaryAction(
    text: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.White.copy(alpha = 0.88f),
            contentColor = accent,
        ),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.40f)),
    ) {
        Text(
            text = text,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
@Composable
private fun StatusPanel(
    title: String,
    message: String,
    buttonText: String,
    onButtonClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, fontWeight = FontWeight.Bold, color = DarkText)
        Text(
            text = message,
            color = MutedText,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
        )
        OutlinedButton(onClick = onButtonClick) {
            Text(buttonText)
        }
    }
}

@Composable
fun PlaceholderTrainingScreen(
    sport: SportDefinition,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (sport.type) {
        SportType.FRUIT_CUT -> FruitCutPrototype(onBack = onBack, modifier = modifier)
        SportType.RHYTHM_DANCE -> Unit
        SportType.BOXING -> Unit
        SportType.SPACE_DODGE -> Unit
        SportType.BROADCAST_EXERCISE ->
            BroadcastPrototype(onBack = onBack, modifier = modifier)
        SportType.BASIC_ACTION -> Unit
    }
}

@Composable
private fun FruitCutPrototype(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF092B2A)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(Color(0xFFFF7043), radius = size.minDimension * 0.075f, center = Offset(size.width * 0.22f, size.height * 0.34f))
            drawCircle(Color(0xFFFFCA28), radius = size.minDimension * 0.065f, center = Offset(size.width * 0.70f, size.height * 0.25f))
            drawCircle(Color(0xFF66BB6A), radius = size.minDimension * 0.07f, center = Offset(size.width * 0.78f, size.height * 0.68f))
            drawCircle(Color(0xFFAB47BC), radius = size.minDimension * 0.06f, center = Offset(size.width * 0.30f, size.height * 0.72f))
            drawLine(Color.White.copy(alpha = 0.75f), Offset(size.width * 0.12f, size.height * 0.78f), Offset(size.width * 0.82f, size.height * 0.22f), strokeWidth = 8f)
        }
        PrototypeTopOverlay(
            title = "体感切水果",
            time = "01:00",
            score = "0 分",
            onBack = onBack,
        )
        DevelopmentBadge(modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun BroadcastPrototype(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF071426)),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.86f)
                .height(260.dp)
                .border(2.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                .background(Color(0xFF132641), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(modifier = Modifier.size(62.dp)) {
                    drawCircle(Color.White.copy(alpha = 0.15f))
                    val triangle = androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width * 0.42f, size.height * 0.30f)
                        lineTo(size.width * 0.72f, size.height * 0.50f)
                        lineTo(size.width * 0.42f, size.height * 0.70f)
                        close()
                    }
                    drawPath(triangle, Color.White)
                }
                Text(
                    text = "第八套广播体操视频区域",
                    color = Color.White,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(24.dp)
                .size(width = 140.dp, height = 190.dp)
                .border(2.dp, Color.White, RoundedCornerShape(16.dp))
                .background(Color(0xFF20354E), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(modifier = Modifier.size(54.dp)) {
                    drawCircle(Color.White.copy(alpha = 0.65f), radius = size.minDimension * 0.18f, center = Offset(size.width / 2, size.height * 0.28f))
                    drawOval(Color.White.copy(alpha = 0.65f), topLeft = Offset(size.width * 0.20f, size.height * 0.50f), size = Size(size.width * 0.60f, size.height * 0.42f))
                }
                Text("摄像头画面", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
            }
        }
        PrototypeTopOverlay(
            title = "第八套广播体操",
            time = "06:00",
            score = "0 分",
            onBack = onBack,
        )
        DevelopmentBadge(modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun PrototypeTopOverlay(
    title: String,
    time: String,
    score: String,
    onBack: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            MetricPill(label = "倒计时", value = time)
            MetricPill(label = "分数", value = score)
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Text("‹ 返回", color = Color.White)
            }
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Column(
        modifier = Modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.82f),
            fontSize = 35.sp,
            lineHeight = 38.sp,
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 56.sp,
            lineHeight = 60.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun DevelopmentBadge(modifier: Modifier = Modifier) {
    Text(
        text = "功能开发中 · 当前为页面预览",
        color = Color(0xFF713F12),
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .background(Color(0xFFFFE59A), RoundedCornerShape(16.dp))
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

@Composable
fun SimpleTopBar(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack) {
            Text("‹ 返回")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = DarkText,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}
