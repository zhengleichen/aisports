package com.example.aisports.ui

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.aisports.R
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.data.SelectedStudent
import com.example.aisports.model.LeaderboardDurations
import com.example.aisports.model.LeaderboardPeriod
import com.example.aisports.model.PresetDurations
import com.example.aisports.model.SportCatalog
import com.example.aisports.model.SportCategory
import com.example.aisports.model.SportDefinition
import com.example.aisports.model.SportType
import com.example.aisports.model.TrainingMode
import com.example.aisports.model.formatDuration

private val AppBackground = Color(0xFFF3F7FC)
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = BrandBlue,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(AppBackground)
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 14.dp,
                vertical = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                HomeHeroHeader(
                    selectedStudent = selectedStudent,
                    onSelectStudent = onSelectStudent,
                    onTitleTap = ::handleTitleTap,
                )
            }


            SportCategory.entries.forEach { category ->
                item(key = "category-${category.name}") {
                    SportCategorySection(
                        category = category,
                        sports = SportCatalog.byCategory(category),
                        onSportClick = onSportClick,
                    )
                }
            }
        }
    }
}
@Composable
private fun HomeHeroHeader(
    selectedStudent: SelectedStudent?,
    onSelectStudent: () -> Unit,
    onTitleTap: () -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.65f)
            .clip(shape)
            .border(1.dp, Color.White.copy(alpha = 0.40f), shape),
    ) {
        Image(
            painter = painterResource(R.drawable.home_hero_students),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.Center,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xC90A5AAE),
                            Color(0x7D087DD5),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0x99062A52)),
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "AI SPORTS",
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.3.sp,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onTitleTap),
            )
            Button(
                onClick = onSelectStudent,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White.copy(alpha = 0.94f),
                    contentColor = BrandBlue,
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 11.dp,
                    vertical = 7.dp,
                ),
            ) {
                Box(
                    modifier = Modifier
                        .size(25.dp)
                        .background(BrandBlue.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = selectedStudent?.studentName?.take(1) ?: "+",
                        color = BrandBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
                Text(
                    text = selectedStudent?.studentName ?: "选学生",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }

        Text(
            text = selectedStudent?.let { "${it.studentName}，开练！" } ?: "开练！",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp),
        )
    }
}

@Composable
private fun SportCategorySection(
    category: SportCategory,
    sports: List<SportDefinition>,
    onSportClick: (SportDefinition) -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val cardClickModifier = if (sports.size == 1) {
        Modifier.clickable { onSportClick(sports.first()) }
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(categoryImageRatio(category))
            .clip(shape)
            .then(cardClickModifier),
    ) {
        Image(
            painter = painterResource(categoryImageRes(category)),
            contentDescription = category.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x22000000),
                            Color.Transparent,
                            Color(0xC50A2038),
                        ),
                    ),
                ),
        )

        Text(
            text = categoryShortTitle(category),
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
                .background(Color(0x7A0A2945), RoundedCornerShape(13.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp),
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            sports.forEach { sport ->
                SportImageAction(
                    sport = sport,
                    accent = categoryActionColor(category),
                    onClick = { onSportClick(sport) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SportImageAction(
    sport: SportDefinition,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(49.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.94f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = sport.name,
            color = DarkText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!sport.implemented) {
            Text(
                text = "预览",
                color = accent,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 7.dp),
            )
        }
        PlayGlyph(color = accent)
    }
}

@Composable
private fun PlayGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(25.dp)) {
        drawCircle(color = color, radius = size.minDimension / 2f)
        val triangle = Path().apply {
            moveTo(size.width * 0.41f, size.height * 0.31f)
            lineTo(size.width * 0.72f, size.height * 0.50f)
            lineTo(size.width * 0.41f, size.height * 0.69f)
            close()
        }
        drawPath(triangle, Color.White)
    }
}

private fun categoryImageRes(category: SportCategory): Int = when (category) {
    SportCategory.BASIC -> R.drawable.home_category_basic
    SportCategory.GAME -> R.drawable.home_category_games
    SportCategory.BROADCAST -> R.drawable.home_category_broadcast
}

private fun categoryImageRatio(category: SportCategory): Float = when (category) {
    SportCategory.BASIC -> 1.87f
    SportCategory.GAME -> 1.56f
    SportCategory.BROADCAST -> 1.75f
}

private fun categoryShortTitle(category: SportCategory): String = when (category) {
    SportCategory.BASIC -> "基本动作"
    SportCategory.GAME -> "运动游戏"
    SportCategory.BROADCAST -> "广播操"
}

private fun categoryActionColor(category: SportCategory): Color = when (category) {
    SportCategory.BASIC -> BrandBlue
    SportCategory.GAME -> ActiveOrange
    SportCategory.BROADCAST -> GrassGreen
}
@Composable
fun SportIntroScreen(
    sport: SportDefinition,
    onBack: () -> Unit,
    onStart: (TrainingMode) -> Unit,
    onLeaderboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var mode by remember(sport.code) { mutableStateOf<TrainingMode>(TrainingMode.Timed(60)) }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = AppBackground,
        topBar = {
            SimpleTopBar(title = sport.name, onBack = onBack)
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = BrandBlue),
                shape = RoundedCornerShape(24.dp),
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = sport.category.title,
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp,
                    )
                    Text(
                        text = sport.name,
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Text(
                        text = sport.summary,
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }

            Text(
                text = "运动介绍",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = DarkText,
                modifier = Modifier.padding(top = 24.dp, bottom = 10.dp),
            )
            Text(
                text = sport.introduction,
                color = MutedText,
                lineHeight = 24.sp,
            )

            if (sport.type == SportType.BASIC_ACTION) {
                Text(
                    text = "选择运动时长",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = DarkText,
                    modifier = Modifier.padding(top = 26.dp, bottom = 8.dp),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PresetDurations) { minutes ->
                        FilterChip(
                            selected = mode == TrainingMode.Timed(minutes * 60),
                            onClick = { mode = TrainingMode.Timed(minutes * 60) },
                            label = { Text("${minutes}分钟") },
                        )
                    }
                    item {
                        FilterChip(
                            selected = mode == TrainingMode.Free,
                            onClick = { mode = TrainingMode.Free },
                            label = { Text("自由运动") },
                        )
                    }
                }
            } else if (!sport.implemented) {
                Text(
                    text = "当前版本仅开放页面预览，暂不进行识别、计分或成绩上传。",
                    color = Color(0xFF92400E),
                    modifier = Modifier
                        .padding(top = 24.dp)
                        .fillMaxWidth()
                        .background(Color(0xFFFFF7D6), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                )
            } else if (sport.type == SportType.FRUIT_CUT) {
                Text(
                    text = "固定 1 分钟挑战，切中水果得分，避开炸弹并保持连击。",
                    color = MutedText,
                    modifier = Modifier.padding(top = 24.dp),
                )
            } else if (sport.type == SportType.RHYTHM_DANCE) {
                Text(
                    text = "固定 1 分钟挑战，音符出现后按顺序完成脚步、抬膝或跳跃动作。",
                    color = MutedText,
                    modifier = Modifier.padding(top = 24.dp),
                )
            }

            Spacer(modifier = Modifier.height(30.dp))
            Button(
                onClick = { onStart(mode) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (sport.implemented) "开始运动" else "查看运动页面")
            }
            OutlinedButton(
                onClick = onLeaderboard,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("查看排行榜")
            }
        }
    }
}

@Composable
fun LeaderboardScreen(
    sport: SportDefinition,
    repository: MobileSportsRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: LeaderboardViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "leaderboard-${sport.code}",
        factory = LeaderboardViewModel.Factory(sport.code, repository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = AppBackground,
        topBar = { SimpleTopBar(title = "${sport.name}排行榜", onBack = onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Text(
                text = "时间范围",
                fontWeight = FontWeight.Bold,
                color = DarkText,
                modifier = Modifier.padding(start = 18.dp, top = 12.dp, bottom = 4.dp),
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
            ) {
                items(LeaderboardPeriod.entries) { period ->
                    FilterChip(
                        selected = state.period == period,
                        onClick = { viewModel.selectPeriod(period) },
                        label = { Text(period.label) },
                    )
                }
            }

            Text(
                text = "运动时长",
                fontWeight = FontWeight.Bold,
                color = DarkText,
                modifier = Modifier.padding(start = 18.dp, top = 10.dp, bottom = 4.dp),
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
            ) {
                items(LeaderboardDurations) { duration ->
                    FilterChip(
                        selected = state.durationSeconds == duration.seconds,
                        onClick = { viewModel.selectDuration(duration.seconds) },
                        label = { Text(duration.label) },
                    )
                }
            }

            when {
                state.loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

                state.errorMessage != null -> StatusPanel(
                    title = "排行榜加载失败",
                    message = state.errorMessage.orEmpty(),
                    buttonText = "重新加载",
                    onButtonClick = viewModel::refresh,
                )

                state.items.isEmpty() -> StatusPanel(
                    title = "暂无成绩",
                    message = "当前筛选条件下还没有排行榜记录",
                    buttonText = "刷新",
                    onButtonClick = viewModel::refresh,
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.items, key = { it.recordId }) { item ->
                        LeaderboardRow(
                            rank = item.rankNo,
                            studentName = item.studentName,
                            score = if (item.scoreValue % 1.0 == 0.0) {
                                item.scoreValue.toInt().toString()
                            } else {
                                item.scoreValue.toString()
                            },
                            scoreUnit = item.scoreUnit,
                            durationSeconds = item.durationSeconds,
                            submittedAt = item.submittedAt,
                            isFreeMode = item.isFreeMode,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRow(
    rank: Int,
    studentName: String,
    score: String,
    scoreUnit: String,
    durationSeconds: Int,
    submittedAt: String,
    isFreeMode: Boolean,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(
                        if (rank <= 3) Color(0xFFFFE7A3) else Color(0xFFE9EEF6),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = rank.toString(),
                    fontWeight = FontWeight.Bold,
                    color = DarkText,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(studentName, fontWeight = FontWeight.Bold, color = DarkText)
                Text(
                    text = buildString {
                        append(if (isFreeMode) "自由运动" else formatDuration(durationSeconds))
                        append(" · ")
                        append(submittedAt.replace("T", " ").replace("Z", "").take(16))
                    },
                    color = MutedText,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Text(
                text = "$score $scoreUnit",
                color = BrandBlue,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun StatusPanel(
    title: String,
    message: String,
    buttonText: String,
    onButtonClick: () -> Unit,
) {
    Column(
        modifier = Modifier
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
