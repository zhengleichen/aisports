package com.example.aisports.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.aisports.data.CampusStarDto
import com.example.aisports.data.ClassStarDto
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.data.SelectedStudent

private val WeeklyBackground = HomePageGradient[1]
private val WeeklyNavy = HomePageInk
private val WeeklyBlue = HomePageBlue
private val WeeklyMuted = HomePageMuted
private val HonorGold = Color(0xFFF3B51B)

@Composable
fun WeeklyStarsScreen(
    repository: MobileSportsRepository,
    schoolCode: String,
    selectedStudent: SelectedStudent?,
    onBack: () -> Unit,
    onOpenSystemConfig: () -> Unit,
    onSelectStudent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: WeeklyStarsViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "weekly-stars-${schoolCode}-${selectedStudent?.classId ?: "none"}",
        factory = WeeklyStarsViewModel.Factory(
            schoolCode = schoolCode,
            classId = selectedStudent?.classId,
            repository = repository,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedAward by remember { mutableStateOf<WeeklyAwardDetail?>(null) }

    selectedAward?.let { award ->
        WeeklyAwardDialog(
            award = award,
            onDismiss = { selectedAward = null },
        )
    }

    HomeStyleBackground(modifier = modifier) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            SimpleTopBar(
                title = "每周运动之星",
                onBack = onBack,
            )
        },
    ) { padding ->
        when {
            schoolCode.isBlank() -> WeeklyStatusPanel(
                title = "请先配置学校编号",
                message = "配置学校后才能查看每周运动之星。",
                buttonText = "前往系统配置",
                onButtonClick = onOpenSystemConfig,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )

            state.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = WeeklyBlue)
                    Text(
                        text = "正在加载本周荣耀…",
                        color = WeeklyMuted,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                }
            }

            state.errorMessage != null -> WeeklyStatusPanel(
                title = "每周运动之星加载失败",
                message = state.errorMessage.orEmpty(),
                buttonText = "重新加载",
                onButtonClick = viewModel::refresh,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )

            state.response != null -> {
                val response = state.response ?: return@Scaffold
                val className = response.classStars.firstOrNull()?.className
                    ?.takeIf(String::isNotBlank)
                    ?: selectedStudent?.className?.takeIf(String::isNotBlank)
                    ?: "当前班级"
                val classStars = response.classStars.sortedBy { tagOrder(it.tagCode) }
                val campusStars = response.campusStars.sortedBy(CampusStarDto::rankNo)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(start = 18.dp, top = 18.dp, end = 18.dp, bottom = 30.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        WeeklyHero(
                            weekStart = response.weekStart,
                            weekEnd = response.weekEnd,
                            canGoToNextWeek = state.canGoToNextWeek,
                            onPreviousWeek = viewModel::showPreviousWeek,
                            onNextWeek = viewModel::showNextWeek,
                            onRefresh = viewModel::refresh,
                        )
                    }

                    if (state.isCurrentWeekInProgress) {
                        item { CurrentWeekProgressBanner() }
                    }

                    if (selectedStudent?.classId == null) {
                        item {
                            MissingClassBanner(
                                className = className,
                                onSelectStudent = onSelectStudent,
                            )
                        }
                    }

                    item {
                        SectionHeader(
                            title = "班级之星",
                            subtitle = "$className · 每种荣誉只属于一名同学",
                        )
                    }

                    if (classStars.isEmpty()) {
                        item {
                            EmptyAwardCard(
                                title = "本周暂无班级之星",
                                message = "完成运动并提交有效成绩，就有机会登上荣耀榜。",
                            )
                        }
                    } else {
                        items(
                            items = classStars,
                            key = { "${it.tagCode}-${it.studentId}" },
                        ) { star ->
                            ClassStarCard(
                                star = star,
                                onClick = { selectedAward = star.toAwardDetail() },
                            )
                        }
                    }

                    item {
                        SectionHeader(
                            title = "校园之星 TOP3",
                            subtitle = "从全校班级之星中脱颖而出",
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }

                    if (campusStars.isEmpty()) {
                        item {
                            EmptyAwardCard(
                                title = "本周暂无校园之星",
                                message = "校园 TOP3 将从本周班级之星中产生。",
                            )
                        }
                    } else {
                        items(
                            items = campusStars,
                            key = { "${it.rankNo}-${it.studentId}" },
                        ) { star ->
                            CampusStarCard(
                                star = star,
                                onClick = { selectedAward = star.toAwardDetail() },
                            )
                        }
                    }

                    item { WeeklyRulesCard() }
                }
            }

            else -> WeeklyStatusPanel(
                title = "暂无每周之星数据",
                message = "本周还没有可展示的评选结果。",
                buttonText = "刷新",
                onButtonClick = viewModel::refresh,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        }
    }
}
}

@Composable
private fun WeeklyHero(
    weekStart: String,
    weekEnd: String,
    canGoToNextWeek: Boolean,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onRefresh: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF188DF2), Color(0xFF56C7F4), Color(0xFF2BC47D)),
                    ),
                )
                .padding(horizontal = 20.dp, vertical = 22.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "荣耀每一份坚持",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 23.sp,
                    )
                    Text(
                        text = "每一次运动，都在让你闪闪发光",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .background(Color.White.copy(alpha = 0.16f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("★", color = Color(0xFFFFDF75), fontSize = 30.sp)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 22.dp)
                    .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = onPreviousWeek,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                ) {
                    Text("‹ 上一周")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "评选周期",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                    )
                    Text(
                        text = "${formatWeekDate(weekStart)} — ${formatWeekDate(weekEnd)}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                TextButton(
                    onClick = onNextWeek,
                    enabled = canGoToNextWeek,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = Color.White,
                        disabledContentColor = Color.White.copy(alpha = 0.32f),
                    ),
                ) {
                    Text("下一周 ›")
                }
            }

            TextButton(
                onClick = onRefresh,
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = 0.9f)),
                modifier = Modifier.align(Alignment.End),
            ) {
                Text("刷新本周结果", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun CurrentWeekProgressBanner() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFFFF4D7), RoundedCornerShape(20.dp))
            .border(1.dp, Color(0xFFFFD874), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⏳", fontSize = 22.sp)
        Column(modifier = Modifier.padding(start = 10.dp)) {
            Text("本周评选中", color = Color(0xFF855600), fontWeight = FontWeight.Bold)
            Text(
                "当前展示最近一个已结算自然周的结果",
                color = Color(0xFF9C7424),
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun MissingClassBanner(
    className: String,
    onSelectStudent: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFE9F4FF), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "暂未绑定班级，当前展示 $className 的结果。",
            color = Color(0xFF275A87),
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onSelectStudent) { Text("选择学生") }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 5.dp, height = 22.dp)
                    .background(HonorGold, RoundedCornerShape(3.dp)),
            )
            Text(
                text = title,
                color = WeeklyNavy,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 9.dp),
            )
        }
        Text(
            text = subtitle,
            color = WeeklyMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 14.dp, top = 4.dp),
        )
    }
}

@Composable
private fun ClassStarCard(
    star: ClassStarDto,
    onClick: () -> Unit,
) {
    val presentation = tagPresentation(star.tagCode, star.tagLabel)
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, presentation.accent.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(presentation.pale, presentation.accent.copy(alpha = 0.28f)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(presentation.symbol, color = presentation.accent, fontSize = 30.sp)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = presentation.title,
                    color = presentation.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(presentation.pale, RoundedCornerShape(20.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                )
                Text(
                    text = star.studentName,
                    color = WeeklyNavy,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    text = star.className.ifBlank { "暂无班级信息" },
                    color = WeeklyMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    text = star.slogan.ifBlank { presentation.fallbackSlogan },
                    color = Color(0xFF435F78),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(presentation.valueLabel, color = WeeklyMuted, fontSize = 11.sp)
                Text(
                    text = formatAwardValue(star.value, star.tagCode),
                    color = presentation.accent,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp,
                    modifier = Modifier.padding(top = 3.dp),
                )
                Text("查看 ›", color = WeeklyMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}

@Composable
private fun CampusStarCard(
    star: CampusStarDto,
    onClick: () -> Unit,
) {
    val rank = rankPresentation(star.rankNo)
    val tag = tagPresentation(star.sourceTagCode, star.sourceTagLabel)
    Card(
        colors = CardDefaults.cardColors(containerColor = rank.background),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(if (star.rankNo == 1) 2.dp else 1.dp, rank.accent.copy(alpha = 0.62f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (star.rankNo == 1) 18.dp else 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(if (star.rankNo == 1) 54.dp else 46.dp)
                    .background(rank.accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = star.rankNo.toString(),
                    color = if (star.rankNo == 2) WeeklyNavy else Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (star.rankNo == 1) 23.sp else 19.sp,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = star.studentName,
                    color = WeeklyNavy,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (star.rankNo == 1) 20.sp else 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "来自${star.className.ifBlank { "未知班级" }}",
                    color = WeeklyMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 3.dp),
                )
                Text(
                    text = "原标签：${tag.title}",
                    color = tag.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(rank.label, color = rank.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(
                    text = formatAwardValue(star.value, star.sourceTagCode),
                    color = WeeklyNavy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun WeeklyRulesCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFEEF4FA)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("评选规则", color = WeeklyNavy, fontWeight = FontWeight.Bold)
            Text(
                text = "同一学生同周只保留一个标签，其余名额自动顺延。校园之星仅从当周班级之星中产生。",
                color = WeeklyMuted,
                lineHeight = 20.sp,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 7.dp),
            )
        }
    }
}

@Composable
private fun EmptyAwardCard(title: String, message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(18.dp))
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("☆", color = HonorGold, fontSize = 30.sp)
        Text(title, color = WeeklyNavy, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        Text(
            message,
            color = WeeklyMuted,
            textAlign = TextAlign.Center,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 5.dp),
        )
    }
}

@Composable
private fun WeeklyStatusPanel(
    title: String,
    message: String,
    buttonText: String,
    onButtonClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("☆", color = HonorGold, fontSize = 44.sp)
        Text(title, fontWeight = FontWeight.Bold, color = WeeklyNavy, modifier = Modifier.padding(top = 10.dp))
        Text(
            text = message,
            color = WeeklyMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
        )
        OutlinedButton(onClick = onButtonClick) { Text(buttonText) }
    }
}

@Composable
private fun WeeklyAwardDialog(
    award: WeeklyAwardDetail,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(award.title, color = WeeklyNavy, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(award.studentName, color = WeeklyNavy, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text(award.className, color = WeeklyMuted, modifier = Modifier.padding(top = 4.dp))
                Spacer(modifier = Modifier.height(16.dp))
                Text(award.valueLabel, color = WeeklyMuted, fontSize = 12.sp)
                Text(award.value, color = award.accent, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                Text(
                    award.reason,
                    color = Color(0xFF435F78),
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 14.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } },
    )
}

private data class TagPresentation(
    val title: String,
    val valueLabel: String,
    val fallbackSlogan: String,
    val symbol: String,
    val accent: Color,
    val pale: Color,
)

private data class RankPresentation(
    val label: String,
    val accent: Color,
    val background: Color,
)

private data class WeeklyAwardDetail(
    val title: String,
    val studentName: String,
    val className: String,
    val valueLabel: String,
    val value: String,
    val reason: String,
    val accent: Color,
)

private fun tagPresentation(code: String, apiLabel: String): TagPresentation = when (code) {
    "standard_star" -> TagPresentation(
        title = apiLabel.ifBlank { "标准之星" },
        valueLabel = "标准率",
        fallbackSlogan = "动作最标准，值得学习",
        symbol = "✓",
        accent = Color(0xFF08A678),
        pale = Color(0xFFE5F8F2),
    )
    "improvement_star" -> TagPresentation(
        title = apiLabel.ifBlank { "进步之星" },
        valueLabel = "提升值",
        fallbackSlogan = "进步最明显，再接再厉",
        symbol = "↗",
        accent = Color(0xFF8A5BD7),
        pale = Color(0xFFF2EAFF),
    )
    else -> TagPresentation(
        title = apiLabel.ifBlank { "得分之星" },
        valueLabel = "本周总数",
        fallbackSlogan = "本周得分最高，状态超棒",
        symbol = "★",
        accent = Color(0xFFE89900),
        pale = Color(0xFFFFF2CF),
    )
}

private fun rankPresentation(rank: Int): RankPresentation = when (rank) {
    1 -> RankPresentation("校园冠军", Color(0xFFD89A00), Color(0xFFFFFBEC))
    2 -> RankPresentation("校园亚军", Color(0xFFA6B1BE), Color(0xFFF8FAFC))
    else -> RankPresentation("校园季军", Color(0xFFC87947), Color(0xFFFFF7F1))
}

private fun ClassStarDto.toAwardDetail(): WeeklyAwardDetail {
    val presentation = tagPresentation(tagCode, tagLabel)
    return WeeklyAwardDetail(
        title = presentation.title,
        studentName = studentName,
        className = className.ifBlank { "暂无班级信息" },
        valueLabel = presentation.valueLabel,
        value = formatAwardValue(value, tagCode),
        reason = slogan.ifBlank { presentation.fallbackSlogan },
        accent = presentation.accent,
    )
}

private fun CampusStarDto.toAwardDetail(): WeeklyAwardDetail {
    val tag = tagPresentation(sourceTagCode, sourceTagLabel)
    return WeeklyAwardDetail(
        title = "校园之星 TOP$rankNo · ${tag.title}",
        studentName = studentName,
        className = className.ifBlank { "暂无班级信息" },
        valueLabel = tag.valueLabel,
        value = formatAwardValue(value, sourceTagCode),
        reason = "从班级之星中脱颖而出，获得本周校园之星。",
        accent = rankPresentation(rankNo).accent,
    )
}

private fun tagOrder(code: String): Int = when (code) {
    "score_star" -> 0
    "standard_star" -> 1
    "improvement_star" -> 2
    else -> 3
}

private fun formatWeekDate(value: String): String = value.replace('-', '.')

private fun formatAwardValue(value: Double, tagCode: String): String {
    val number = if (value % 1.0 == 0.0) value.toLong().toString() else "%.1f".format(value)
    return when (tagCode) {
        "standard_star" -> "$number%"
        "improvement_star" -> if (value > 0) "+$number" else number
        else -> "$number 次"
    }
}
