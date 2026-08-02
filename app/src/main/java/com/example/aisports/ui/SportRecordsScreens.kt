package com.example.aisports.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.aisports.data.AiAnalysisDto
import com.example.aisports.data.AiAnalysisMetricDto
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.data.SelectedStudent
import com.example.aisports.data.SportRecordDetailDto
import com.example.aisports.data.SportRecordListItemDto
import com.example.aisports.data.SportRecordMediaDto
import com.example.aisports.model.SportCatalog
import com.example.aisports.model.SportDefinition
import com.example.aisports.model.formatDuration
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private val RecordsBackground = HomePageGradient[1]
private val RecordsBlue = HomePageBlue
private val RecordsDarkText = HomePageInk
private val RecordsMutedText = HomePageMuted

@Composable
fun SportRecordsScreen(
    initialSport: SportDefinition,
    repository: MobileSportsRepository,
    selectedStudent: SelectedStudent?,
    onBack: () -> Unit,
    onSelectStudent: () -> Unit,
    onRecordClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val studentNo = selectedStudent?.studentNo.orEmpty()
    val viewModel: SportRecordsViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "sport-records-$studentNo-${initialSport.code}",
        factory = SportRecordsViewModel.Factory(
            studentNo = studentNo,
            initialSportCode = initialSport.code,
            repository = repository,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sports = remember { SportCatalog.items.filter(SportDefinition::implemented) }
    val sportListState = rememberLazyListState(
        initialFirstVisibleItemIndex =
            (sports.indexOfFirst { it.code == initialSport.code } + 1).coerceAtLeast(0),
    )

    HomeStyleBackground(modifier = modifier) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
        topBar = { SimpleTopBar(title = "我的运动记录", onBack = onBack) },
    ) { padding ->
        if (selectedStudent == null) {
            RecordsStatusPanel(
                title = "请先选择学生",
                message = "选择学生后才能查看归属于该学号的运动记录。",
                buttonText = "选择学生",
                onButtonClick = onSelectStudent,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
            )
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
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
                            .background(Color(0xFFE5F2FF), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = selectedStudent.studentName.take(1),
                            color = RecordsBlue,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp),
                    ) {
                        Text(
                            text = selectedStudent.studentName,
                            color = RecordsDarkText,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = buildString {
                                append(selectedStudent.studentNo)
                                selectedStudent.className.takeIf { it.isNotBlank() }?.let {
                                    append(" · ")
                                    append(it)
                                }
                            },
                            color = RecordsMutedText,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    Text(
                        text = "共 ${state.total} 条",
                        color = RecordsMutedText,
                        fontSize = 13.sp,
                    )
                }
            }

            Text(
                text = "运动项目",
                color = RecordsDarkText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 18.dp, top = 2.dp, bottom = 6.dp),
            )
            LazyRow(
                state = sportListState,
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.selectedSportCode == null,
                        onClick = { viewModel.selectSport(null) },
                        label = { Text("全部") },
                    )
                }
                items(sports, key = { it.code }) { sport ->
                    FilterChip(
                        selected = state.selectedSportCode == sport.code,
                        onClick = { viewModel.selectSport(sport.code) },
                        label = { Text(sport.name) },
                    )
                }
            }

            when {
                state.loading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

                state.errorMessage != null && state.items.isEmpty() -> RecordsStatusPanel(
                    title = "运动记录加载失败",
                    message = state.errorMessage.orEmpty(),
                    buttonText = "重新加载",
                    onButtonClick = viewModel::refresh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                )

                state.items.isEmpty() -> RecordsStatusPanel(
                    title = "暂无运动记录",
                    message = "当前运动项目下还没有记录，完成一次运动后会显示在这里。",
                    buttonText = "刷新",
                    onButtonClick = viewModel::refresh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                )

                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.items, key = { it.id }) { record ->
                        SportRecordCard(
                            record = record,
                            onClick = { onRecordClick(record.id) },
                        )
                    }
                    state.errorMessage?.let { message ->
                        item {
                            RecordsStatusPanel(
                                title = "更多记录加载失败",
                                message = message,
                                buttonText = "重试",
                                onButtonClick = viewModel::loadMore,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                            )
                        }
                    }
                    if (state.hasMore) {
                        item {
                            OutlinedButton(
                                onClick = viewModel::loadMore,
                                enabled = !state.loadingMore,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                if (state.loadingMore) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else {
                                    Text("加载更多")
                                }
                            }
                        }
                    } else {
                        item {
                            Text(
                                text = "已显示全部 ${state.total} 条记录",
                                color = RecordsMutedText,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun SportRecordCard(
    record: SportRecordListItemDto,
    onClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(20.dp),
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
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = record.sportName,
                        color = RecordsDarkText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    AiStatusBadge(
                        status = record.aiStatus,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                Text(
                    text = buildString {
                        append(formatSportRecordDate(record.submittedAt))
                        append(" · ")
                        append(if (record.isFreeMode) "自由运动" else formatDuration(record.durationSeconds))
                    },
                    color = RecordsMutedText,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    text = "记录编号 ${record.recordNo}",
                    color = RecordsMutedText,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatSportRecordScore(record.scoreValue),
                    color = RecordsBlue,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = record.scoreUnit,
                    color = RecordsMutedText,
                    fontSize = 12.sp,
                )
                Text(
                    text = "查看详情 ›",
                    color = RecordsBlue,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
fun SportRecordDetailScreen(
    recordId: Long,
    repository: MobileSportsRepository,
    selectedStudent: SelectedStudent?,
    onBack: () -> Unit,
    onSelectStudent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val studentNo = selectedStudent?.studentNo.orEmpty()
    val viewModel: SportRecordDetailViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "sport-record-detail-$recordId-$studentNo",
        factory = SportRecordDetailViewModel.Factory(
            recordId = recordId,
            studentNo = studentNo,
            repository = repository,
        ),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    HomeStyleBackground(modifier = modifier) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
        topBar = { SimpleTopBar(title = "运动记录详情", onBack = onBack) },
    ) { padding ->
        when {
            selectedStudent == null -> RecordsStatusPanel(
                title = "请先选择学生",
                message = "需要使用当前学生学号校验运动记录归属。",
                buttonText = "选择学生",
                onButtonClick = onSelectStudent,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
            )

            state.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            state.errorMessage != null -> RecordsStatusPanel(
                title = "详情加载失败",
                message = state.errorMessage.orEmpty(),
                buttonText = "重新加载",
                onButtonClick = viewModel::refresh,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
            )

            state.record != null -> SportRecordDetailContent(
                record = requireNotNull(state.record),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        }
    }
}
}

@Composable
private fun SportRecordDetailContent(
    record: SportRecordDetailDto,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = RecordsBlue),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(22.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = record.sport.sportName,
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = formatSportRecordDate(record.submittedAt),
                                color = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatSportRecordScore(record.scoreValue),
                                color = Color.White,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = record.scoreUnit.ifBlank { record.sport.scoreUnit },
                                color = Color.White.copy(alpha = 0.8f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    RecordDetailRow("运动时长", formatDuration(record.durationSeconds), light = true)
                    RecordDetailRow("运动模式", if (record.isFreeMode) "自由运动" else "计时运动", light = true)
                    RecordDetailRow("参与排行", if (record.rankEnabled) "是" else "否", light = true)
                    RecordDetailRow("记录编号", record.recordNo, light = true)
                }
            }
        }

        item {
            RecordSection(title = "记录信息") {
                RecordDetailRow("学生", record.studentName.ifBlank { "—" })
                RecordDetailRow("来源", sourceTypeLabel(record.sourceType))
                RecordDetailRow("AI 状态", aiStatusLabel(record.aiStatus))
                RecordDetailRow("提交时间", formatSportRecordDate(record.submittedAt))
            }
        }

        item {
            RecordSection(title = "运动媒体") {
                if (record.media.isEmpty()) {
                    Text(
                        text = "本次运动没有上传媒体文件",
                        color = RecordsMutedText,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                } else {
                    record.media.forEachIndexed { index, media ->
                        if (index > 0) Spacer(modifier = Modifier.height(10.dp))
                        RecordMediaRow(
                            media = media,
                            onOpen = { openRecordMedia(context, media) },
                        )
                    }
                }
            }
        }

        item {
            AiAnalysisSection(
                aiStatus = record.aiStatus,
                analysis = record.aiAnalysis,
            )
        }
    }
}

@Composable
private fun RecordSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                color = RecordsDarkText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            content()
        }
    }
}

@Composable
private fun RecordDetailRow(
    label: String,
    value: String,
    light: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Text(
            text = label,
            color = if (light) Color.White.copy(alpha = 0.72f) else RecordsMutedText,
            fontSize = 13.sp,
            modifier = Modifier.weight(0.34f),
        )
        Text(
            text = value,
            color = if (light) Color.White else RecordsDarkText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.66f),
        )
    }
}

@Composable
private fun RecordMediaRow(
    media: SportRecordMediaDto,
    onOpen: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFF5F8FC), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(Color(0xFFE5F2FF), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (media.mediaType == "video") "▶" else "图")
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
        ) {
            Text(
                text = media.fileName.orEmpty().ifBlank {
                    if (media.mediaType == "video") "运动视频" else "运动图片"
                },
                color = RecordsDarkText,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = media.fileSize?.let(::formatFileSize)
                    ?: media.mimeType.orEmpty().ifBlank { media.mediaType },
                color = RecordsMutedText,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        OutlinedButton(onClick = onOpen, shape = RoundedCornerShape(12.dp)) {
            Text("查看")
        }
    }
}

@Composable
private fun AiAnalysisSection(
    aiStatus: String,
    analysis: AiAnalysisDto?,
) {
    RecordSection(title = "AI 动作分析") {
        if (analysis == null) {
            Text(
                text = when (aiStatus) {
                    "pending" -> "分析任务已提交，正在等待处理。"
                    "processing" -> "AI 正在分析本次运动视频，请稍后刷新查看。"
                    "failed" -> "本次 AI 分析失败，暂时没有分析结果。"
                    else -> "本次运动暂无 AI 分析结果。"
                },
                color = RecordsMutedText,
                lineHeight = 22.sp,
            )
            return@RecordSection
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnalysisStat(
                label = "综合得分",
                value = analysis.totalScore?.let(::formatSportRecordScore) ?: "—",
                modifier = Modifier.weight(1f),
            )
            AnalysisStat(
                label = "标准匹配",
                value = analysis.standardMatchRate?.let { "${formatSportRecordScore(it)}%" } ?: "—",
                modifier = Modifier.weight(1f),
            )
            AnalysisStat(
                label = "待改进",
                value = analysis.improvementCount?.toString() ?: "—",
                modifier = Modifier.weight(1f),
            )
        }

        analysis.summary?.takeIf { it.isNotBlank() }?.let { summary ->
            Text(
                text = summary,
                color = RecordsDarkText,
                lineHeight = 22.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .background(Color(0xFFF5F8FC), RoundedCornerShape(12.dp))
                    .padding(12.dp),
            )
        }

        if (analysis.metrics.isNotEmpty()) {
            Text(
                text = "逐项指标",
                color = RecordsDarkText,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
            )
            analysis.metrics.forEachIndexed { index, metric ->
                if (index > 0) Spacer(modifier = Modifier.height(10.dp))
                AnalysisMetricCard(metric)
            }
        }

        val modelLabel = listOfNotNull(
            analysis.modelName?.takeIf { it.isNotBlank() },
            analysis.modelVersion?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (modelLabel.isNotBlank() || !analysis.analyzedAt.isNullOrBlank()) {
            Text(
                text = buildString {
                    if (modelLabel.isNotBlank()) append(modelLabel)
                    analysis.analyzedAt?.takeIf { it.isNotBlank() }?.let {
                        if (isNotEmpty()) append(" · ")
                        append(formatSportRecordDate(it))
                    }
                },
                color = RecordsMutedText,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
    }
}

@Composable
private fun AnalysisStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(Color(0xFFEAF4FF), RoundedCornerShape(12.dp))
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = RecordsBlue, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(
            text = label,
            color = RecordsMutedText,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun AnalysisMetricCard(metric: AiAnalysisMetricDto) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFF7F9FC), RoundedCornerShape(12.dp))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = metric.metricName,
                color = RecordsDarkText,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            metric.scoreValue?.let {
                Text(
                    text = "${formatSportRecordScore(it)} 分",
                    color = metricStatusColor(metric.statusCode),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (!metric.userValue.isNullOrBlank() || !metric.standardValue.isNullOrBlank()) {
            Text(
                text = "本次：${metric.userValue ?: "—"}  ·  标准：${metric.standardValue ?: "—"}",
                color = RecordsMutedText,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        metric.advice?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                color = RecordsDarkText,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun AiStatusBadge(
    status: String,
    modifier: Modifier = Modifier,
) {
    val (background, foreground) = when (status) {
        "done" -> Color(0xFFE5F8EF) to Color(0xFF168455)
        "pending", "processing" -> Color(0xFFFFF4D8) to Color(0xFF9A6700)
        "failed" -> Color(0xFFFFE8E8) to Color(0xFFB42318)
        else -> Color(0xFFF0F3F7) to RecordsMutedText
    }
    Text(
        text = aiStatusLabel(status),
        color = foreground,
        fontSize = 10.sp,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun RecordsStatusPanel(
    title: String,
    message: String,
    buttonText: String,
    onButtonClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            color = RecordsDarkText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = message,
            color = RecordsMutedText,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp,
            modifier = Modifier.padding(top = 8.dp, bottom = 14.dp),
        )
        Button(onClick = onButtonClick, shape = RoundedCornerShape(12.dp)) {
            Text(buttonText)
        }
    }
}

internal fun formatSportRecordScore(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        "%.2f".format(Locale.US, value).trimEnd('0').trimEnd('.')
    }
}

internal fun formatSportRecordDate(value: String): String {
    if (value.isBlank()) return "—"
    val parsed = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        "yyyy-MM-dd'T'HH:mm:ssX",
    ).firstNotNullOfOrNull { pattern ->
        runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(value)
        }.getOrNull()
    }
    return if (parsed != null) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }.format(parsed)
    } else {
        value.replace('T', ' ').removeSuffix("Z").take(16)
    }
}

private fun aiStatusLabel(status: String): String = when (status) {
    "pending" -> "待分析"
    "processing" -> "分析中"
    "done" -> "已分析"
    "failed" -> "分析失败"
    else -> "未分析"
}

private fun sourceTypeLabel(sourceType: String): String = when (sourceType) {
    "user" -> "学生端提交"
    "admin" -> "管理端录入"
    "import" -> "批量导入"
    else -> sourceType.ifBlank { "—" }
}

private fun metricStatusColor(statusCode: String?): Color = when (statusCode) {
    "excellent", "good", "pass" -> Color(0xFF168455)
    "warning", "improve" -> Color(0xFFD97706)
    "failed", "bad" -> Color(0xFFB42318)
    else -> RecordsBlue
}

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f MB".format(Locale.US, bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%.1f KB".format(Locale.US, bytes / 1024.0)
    else -> "$bytes B"
}

private fun openRecordMedia(context: Context, media: SportRecordMediaDto) {
    val mimeType = media.mimeType ?: when (media.mediaType) {
        "video" -> "video/*"
        "image" -> "image/*"
        else -> "*/*"
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(media.fileUrl), mimeType)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(media.fileUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }.onFailure {
            Toast.makeText(context, "未找到可查看该媒体的应用", Toast.LENGTH_SHORT).show()
        }
    }
}
