package com.example.aisports.ui

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.aisports.data.LeaderboardItemDto
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.data.SelectedStudent
import com.example.aisports.model.LeaderboardMetric
import com.example.aisports.model.LeaderboardPeriod
import com.example.aisports.model.LeaderboardScope
import com.example.aisports.model.SportCatalog
import com.example.aisports.model.SportDefinition
import com.example.aisports.model.VisibleLeaderboardPeriods

internal const val FlatLeaderboardWidth = 1086f
internal const val FlatLeaderboardHeight = 1448f

internal val FlatInk = Color(0xFF172A46)
internal val FlatBlue = Color(0xFF2764E7)
internal val FlatBlueSoft = Color(0xFFEAF2FF)
internal val FlatMint = Color(0xFF20B486)
internal val FlatCoral = Color(0xFFFF6B52)
internal val FlatYellow = Color(0xFFFFC83D)
internal val FlatLine = Color(0xFFD7E3F3)
internal val FlatCanvas = Color(0xFFF7FAFE)

@Composable
fun LeaderboardScreen(
    sport: SportDefinition,
    repository: MobileSportsRepository,
    schoolCode: String,
    selectedStudent: SelectedStudent?,
    onBack: () -> Unit,
    onOpenSystemConfig: () -> Unit,
    onSelectStudent: () -> Unit,
    onSportChange: (SportDefinition) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: LeaderboardViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "leaderboard-${sport.code}-${schoolCode}-${selectedStudent?.classId ?: "none"}",
        factory = LeaderboardViewModel.Factory(
            sportCode = sport.code,
            schoolCode = schoolCode,
            classId = selectedStudent?.classId,
            repository = repository,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sports = remember(sport.category) {
        SportCatalog.items.filter { it.implemented && it.category == sport.category }
    }
    val leaderboardItems = state.response?.items.orEmpty()
    val view = LocalView.current

    DisposableEffect(view) {
        val window = (view.context as Activity).window
        val controller = WindowCompat.getInsetsController(window, view)
        val oldStatusMode = controller.isAppearanceLightStatusBars
        val oldNavigationMode = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true
        onDispose {
            controller.isAppearanceLightStatusBars = oldStatusMode
            controller.isAppearanceLightNavigationBars = oldNavigationMode
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(FlatCanvas),
        contentAlignment = Alignment.TopCenter,
    ) {
        val widthUnit = maxWidth / FlatLeaderboardWidth
        val heightUnit = maxHeight / FlatLeaderboardHeight
        val unit = if (widthUnit < heightUnit) widthUnit else heightUnit

        Box(
            modifier = Modifier.size(
                width = unit * FlatLeaderboardWidth,
                height = unit * FlatLeaderboardHeight,
            ),
        ) {
            FlatLeaderboardBackdrop()
            FlatHeaderArtwork(unit)
            FlatBackButton(
                unit = unit,
                onClick = onBack,
                modifier = Modifier.offset(x = unit * 31f, y = unit * 60f),
            )
            FlatSportTabs(
                sports = sports,
                selectedSport = sport,
                unit = unit,
                onSportChange = onSportChange,
                modifier = Modifier
                    .offset(x = unit * 80f, y = unit * 319f)
                    .size(width = unit * 925f, height = unit * 108f),
            )
            FlatLeaderboardFilters(
                state = state,
                selectedStudent = selectedStudent,
                unit = unit,
                onSelectPeriod = viewModel::selectPeriod,
                onSelectMetric = viewModel::selectMetric,
                onSelectScope = viewModel::selectScope,
                modifier = Modifier
                    .offset(x = unit * 74f, y = unit * 438f)
                    .size(width = unit * 932f, height = unit * 79f),
            )
            FlatLeaderboardTable(
                sport = sport,
                state = state,
                items = leaderboardItems,
                schoolCode = schoolCode,
                unit = unit,
                onOpenSystemConfig = onOpenSystemConfig,
                onRefresh = viewModel::refresh,
                modifier = Modifier
                    .offset(x = unit * 62f, y = unit * 536f)
                    .size(width = unit * 962f, height = unit * 766f),
            )
        }
    }
}

@Composable
private fun FlatBackButton(
    unit: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(unit * 59f)
            .clip(CircleShape)
            .background(Color.White)
            .border(unit * 2f, Color(0xFFBFD5EE), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(width = unit * 20f, height = unit * 28f)) {
            drawLine(
                FlatInk,
                Offset(size.width * 0.72f, size.height * 0.08f),
                Offset(size.width * 0.24f, size.height * 0.50f),
                size.width * 0.14f,
                StrokeCap.Round,
            )
            drawLine(
                FlatInk,
                Offset(size.width * 0.24f, size.height * 0.50f),
                Offset(size.width * 0.72f, size.height * 0.92f),
                size.width * 0.14f,
                StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun FlatSportTabs(
    sports: List<SportDefinition>,
    selectedSport: SportDefinition,
    unit: Dp,
    onSportChange: (SportDefinition) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(unit * 18f),
    ) {
        sports.forEach { candidate ->
            FlatSportTab(
                sport = candidate,
                selected = candidate.code == selectedSport.code,
                unit = unit,
                onClick = { onSportChange(candidate) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FlatSportTab(
    sport: SportDefinition,
    selected: Boolean,
    unit: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(unit * 18f)
    Box(modifier = modifier.fillMaxHeight()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(unit * 89f)
                .clip(shape)
                .background(if (selected) FlatBlue else Color(0xFFF6F9FE))
                .border(unit * 2f, if (selected) FlatBlue else FlatLine, shape)
                .clickable(onClick = onClick)
                .padding(horizontal = unit * 24f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(unit * 54f)
                    .clip(CircleShape)
                    .background(if (selected) Color.White.copy(alpha = 0.18f) else FlatBlueSoft),
                contentAlignment = Alignment.Center,
            ) {
                FlatSportIcon(
                    sportCode = sport.code,
                    color = if (selected) Color.White else FlatBlue,
                    modifier = Modifier.size(unit * 38f),
                )
            }
            Spacer(modifier = Modifier.width(unit * 15f))
            Text(
                text = sport.name,
                color = if (selected) Color.White else FlatInk,
                fontSize = (unit.value * 28f).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .size(width = unit * 47f, height = unit * 6f)
                    .background(FlatCoral, RoundedCornerShape(unit * 6f)),
            )
        }
    }
}

@Composable
private fun FlatLeaderboardFilters(
    state: LeaderboardUiState,
    selectedStudent: SelectedStudent?,
    unit: Dp,
    onSelectPeriod: (LeaderboardPeriod) -> Unit,
    onSelectMetric: (LeaderboardMetric) -> Unit,
    onSelectScope: (LeaderboardScope) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(unit * 49f),
    ) {
        FlatFilterDropdown(
            selectedLabel = state.period.label,
            options = VisibleLeaderboardPeriods.map { period ->
                DropdownOption(period.label) { onSelectPeriod(period) }
            },
            unit = unit,
            modifier = Modifier.weight(1f),
        )
        FlatFilterDropdown(
            selectedLabel = state.metric.label,
            options = LeaderboardMetric.entries.map { metric ->
                DropdownOption(metric.label) { onSelectMetric(metric) }
            },
            unit = unit,
            modifier = Modifier.weight(1f),
        )
        FlatFilterDropdown(
            selectedLabel = state.scope.label,
            options = LeaderboardScope.entries.map { scope ->
                DropdownOption(
                    label = scope.label,
                    enabled = scope != LeaderboardScope.CLASS || selectedStudent?.classId != null,
                    onSelected = { onSelectScope(scope) },
                )
            },
            unit = unit,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun FlatFilterDropdown(
    selectedLabel: String,
    options: List<DropdownOption>,
    unit: Dp,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(unit * 16f)
    Box(modifier = modifier.fillMaxHeight()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(Color(0xFFF7FAFE))
                .border(unit * 2f, FlatLine, shape)
                .clickable { expanded = !expanded },
        ) {
            Text(
                text = selectedLabel,
                color = FlatInk,
                fontSize = (unit.value * 28f).sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center),
            )
            Canvas(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = unit * 27f)
                    .size(width = unit * 21f, height = unit * 13f),
            ) {
                drawLine(FlatBlue, Offset.Zero, Offset(size.width * 0.5f, size.height), size.width * 0.13f, StrokeCap.Round)
                drawLine(FlatBlue, Offset(size.width * 0.5f, size.height), Offset(size.width, 0f), size.width * 0.13f, StrokeCap.Round)
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(Color.White)
                .border(unit * 1f, FlatLine, RoundedCornerShape(unit * 10f)),
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.label,
                            color = FlatInk,
                            fontWeight = if (option.label == selectedLabel) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        expanded = false
                        option.onSelected()
                    },
                    enabled = option.enabled,
                )
            }
        }
    }
}

@Composable
private fun FlatLeaderboardTable(
    sport: SportDefinition,
    state: LeaderboardUiState,
    items: List<LeaderboardItemDto>,
    schoolCode: String,
    unit: Dp,
    onOpenSystemConfig: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val outerShape = RoundedCornerShape(unit * 24f)
    Box(
        modifier = modifier
            .clip(outerShape)
            .background(Color.White)
            .border(unit * 2f, FlatLine, outerShape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(unit * 14f),
        ) {
            FlatLeaderboardHeader(
                scoreTitle = "${sport.name}个数",
                unit = unit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(unit * 65f),
            )
            Box(modifier = Modifier.weight(1f)) {
                when {
                    schoolCode.isBlank() -> FlatLeaderboardStatus(
                        title = "请先配置学校编号",
                        message = "配置学校后才能查看排行榜。",
                        buttonText = "前往系统配置",
                        onButtonClick = onOpenSystemConfig,
                        unit = unit,
                    )
                    state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = FlatBlue,
                            strokeWidth = unit * 4f,
                            modifier = Modifier.size(unit * 48f),
                        )
                    }
                    state.errorMessage != null -> FlatLeaderboardStatus(
                        title = "排行榜加载失败",
                        message = state.errorMessage.orEmpty(),
                        buttonText = "重新加载",
                        onButtonClick = onRefresh,
                        unit = unit,
                    )
                    items.isEmpty() -> FlatLeaderboardStatus(
                        title = "暂无成绩",
                        message = "当前筛选条件下还没有排行榜记录",
                        buttonText = "刷新",
                        onButtonClick = onRefresh,
                        unit = unit,
                    )
                    else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(items, key = { it.studentId }) { item ->
                            FlatLeaderboardDataRow(
                                item = item,
                                fallbackUnit = sport.scoreUnit,
                                unit = unit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(unit * 83.5f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlatLeaderboardHeader(scoreTitle: String, unit: Dp, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = unit * 14f, topEnd = unit * 14f))
            .background(Color(0xFFDCEBFF)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlatLeaderboardTextCell("排名", 0.18f, unit, FontWeight.Bold)
        FlatLeaderboardTextCell("年级班级", 0.27f, unit, FontWeight.Bold)
        FlatLeaderboardTextCell("姓名", 0.22f, unit, FontWeight.Bold)
        FlatLeaderboardTextCell(scoreTitle, 0.33f, unit, FontWeight.Bold)
    }
}

@Composable
private fun RowScope.FlatLeaderboardTextCell(
    text: String,
    weight: Float,
    unit: Dp,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = FlatInk,
    fontSizePx: Float = 25f,
) {
    Box(
        modifier = Modifier
            .weight(weight)
            .fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = color,
            fontSize = (unit.value * fontSizePx).sp,
            fontWeight = fontWeight,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FlatLeaderboardDataRow(
    item: LeaderboardItemDto,
    fallbackUnit: String,
    unit: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(unit * 11f)
    val background = when (item.rankNo) {
        1 -> Color(0xFFFFF6D8)
        2 -> Color(0xFFF0F5FC)
        3 -> Color(0xFFFFEEE8)
        else -> Color.White
    }
    Row(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(unit * 1f, FlatLine, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(0.18f)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            if (item.rankNo <= 3) {
                FlatRankBadge(item.rankNo, unit, Modifier.size(width = unit * 61f, height = unit * 69f))
            } else {
                Text(
                    text = item.rankNo.toString(),
                    color = FlatInk,
                    fontSize = (unit.value * 29f).sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        FlatLeaderboardTextCell(item.className.ifBlank { "—" }, 0.27f, unit, fontSizePx = 27f)
        FlatLeaderboardTextCell(item.studentName, 0.22f, unit, fontSizePx = 27f)
        val displayUnit = item.scoreUnit.ifBlank { fallbackUnit }
        FlatLeaderboardTextCell(
            text = "${flatDisplayNumber(item.metricValue)}$displayUnit",
            weight = 0.33f,
            unit = unit,
            fontWeight = FontWeight.Bold,
            color = if (item.rankNo <= 3) FlatCoral else FlatInk,
            fontSizePx = 30f,
        )
    }
}

@Composable
private fun FlatRankBadge(rank: Int, unit: Dp, modifier: Modifier = Modifier) {
    val medalColor = when (rank) {
        1 -> FlatYellow
        2 -> Color(0xFFB9C8DC)
        else -> Color(0xFFF29A74)
    }
    val ribbonColor = when (rank) {
        1 -> FlatCoral
        2 -> FlatBlue
        else -> FlatMint
    }
    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val leftRibbon = Path().apply {
                moveTo(size.width * 0.24f, size.height * 0.60f)
                lineTo(size.width * 0.47f, size.height * 0.59f)
                lineTo(size.width * 0.39f, size.height * 0.97f)
                lineTo(size.width * 0.24f, size.height * 0.82f)
                lineTo(size.width * 0.09f, size.height * 0.96f)
                close()
            }
            val rightRibbon = Path().apply {
                moveTo(size.width * 0.53f, size.height * 0.59f)
                lineTo(size.width * 0.76f, size.height * 0.60f)
                lineTo(size.width * 0.91f, size.height * 0.96f)
                lineTo(size.width * 0.76f, size.height * 0.82f)
                lineTo(size.width * 0.61f, size.height * 0.97f)
                close()
            }
            drawPath(leftRibbon, ribbonColor)
            drawPath(rightRibbon, ribbonColor)
            drawCircle(medalColor, size.width * 0.39f, Offset(size.width * 0.50f, size.height * 0.38f))
            drawCircle(Color.White.copy(alpha = 0.38f), size.width * 0.29f, Offset(size.width * 0.50f, size.height * 0.38f))
        }
        Text(
            text = rank.toString(),
            color = if (rank == 1) FlatInk else Color.White,
            fontSize = (unit.value * 28f).sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(top = unit * 11f),
        )
    }
}

@Composable
private fun FlatLeaderboardStatus(
    title: String,
    message: String,
    buttonText: String,
    onButtonClick: () -> Unit,
    unit: Dp,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(unit * 66f)
                .clip(RoundedCornerShape(unit * 18f))
                .background(FlatBlueSoft),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(unit * 33f)) {
                drawCircle(FlatBlue, size.width * 0.13f, Offset(size.width * 0.27f, size.height * 0.50f))
                drawCircle(FlatMint, size.width * 0.13f, Offset(size.width * 0.50f, size.height * 0.50f))
                drawCircle(FlatCoral, size.width * 0.13f, Offset(size.width * 0.73f, size.height * 0.50f))
            }
        }
        Text(
            text = title,
            color = FlatInk,
            fontSize = (unit.value * 28f).sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = unit * 14f),
        )
        Text(
            text = message,
            color = Color(0xFF71829A),
            fontSize = (unit.value * 22f).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = unit * 9f, bottom = unit * 18f),
        )
        Button(
            onClick = onButtonClick,
            colors = ButtonDefaults.buttonColors(containerColor = FlatBlue),
            shape = RoundedCornerShape(unit * 13f),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        ) {
            Text(buttonText, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

private fun flatDisplayNumber(value: Double): String {
    return if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
}

private data class DropdownOption(
    val label: String,
    val enabled: Boolean = true,
    val onSelected: () -> Unit,
)
