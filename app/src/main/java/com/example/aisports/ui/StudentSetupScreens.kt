package com.example.aisports.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import com.example.aisports.data.MobileSportsRepository
import com.example.aisports.data.SelectedStudent
import com.example.aisports.data.StudentListItemDto
import com.example.aisports.data.StudentListResponse

@Composable
fun SystemConfigScreen(
    schoolCode: String,
    selectedStudent: SelectedStudent?,
    useFrontCamera: Boolean,
    onSaveSchoolCode: (String) -> Unit,
    onSaveUseFrontCamera: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var input by remember(schoolCode) { mutableStateOf(schoolCode) }
    var saved by remember { mutableStateOf(false) }
    val normalizedInput = input.trim()

    HomeStyleBackground(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            SimpleTopBar(title = "系统配置", onBack = onBack)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.95f)),
                    shape = RoundedCornerShape(24.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "学校配置",
                            color = HomePageInk,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "配置学校编号后，首页即可按学校加载学生名单。",
                            color = HomePageMuted,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        OutlinedTextField(
                            value = input,
                            onValueChange = {
                                input = it
                                saved = false
                            },
                            singleLine = true,
                            label = { Text("学校编号") },
                            placeholder = { Text("例如：SCH001") },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 20.dp),
                        )
                        if (selectedStudent != null) {
                            Text(
                                text = "当前学生：${selectedStudent.studentName}（${selectedStudent.studentNo}）",
                                color = HomePageBlue,
                                modifier = Modifier.padding(top = 14.dp),
                            )
                        }
                        Text(
                            text = "修改学校编号会自动清除当前选择的学生。",
                            color = Color(0xFFB45309),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        Button(
                            onClick = {
                                onSaveSchoolCode(normalizedInput)
                                saved = true
                            },
                            enabled = normalizedInput.isNotEmpty(),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = HomePageOrange,
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 20.dp)
                                .height(52.dp),
                        ) {
                            Text("保存配置", fontWeight = FontWeight.Bold)
                        }
                        if (saved) {
                            Text(
                                text = "学校编号已保存",
                                color = HomePageGreen,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.95f)),
                    shape = RoundedCornerShape(24.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "运动摄像头",
                            color = HomePageInk,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "选择运动页面默认使用的摄像头，设置后立即全局生效。",
                            color = HomePageMuted,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(top = 16.dp),
                        ) {
                            CameraChoiceChip(
                                text = "前置摄像头",
                                selected = useFrontCamera,
                                onClick = { onSaveUseFrontCamera(true) },
                            )
                            CameraChoiceChip(
                                text = "后置摄像头",
                                selected = !useFrontCamera,
                                onClick = { onSaveUseFrontCamera(false) },
                            )
                        }
                        Text(
                            text = "当前设置：${if (useFrontCamera) "前置摄像头" else "后置摄像头"}",
                            color = HomePageGreen,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun CameraChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = if (selected) HomePageBlue else HomePageMuted,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) HomePageBlue.copy(alpha = 0.10f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) HomePageBlue else Color(0xFFCBD5E1),
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

private sealed interface StudentDirectoryUiState {
    data object Loading : StudentDirectoryUiState
    data class Loaded(val response: StudentListResponse) : StudentDirectoryUiState
    data class Failed(val message: String) : StudentDirectoryUiState
}

@Composable
fun StudentSelectionScreen(
    schoolCode: String,
    selectedStudent: SelectedStudent?,
    repository: MobileSportsRepository,
    onBack: () -> Unit,
    onOpenSystemConfig: () -> Unit,
    onSelectStudent: (SelectedStudent) -> Unit,
    onClearStudent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var reloadToken by remember { mutableIntStateOf(0) }
    var uiState by remember(schoolCode) {
        mutableStateOf<StudentDirectoryUiState>(StudentDirectoryUiState.Loading)
    }

    LaunchedEffect(schoolCode, reloadToken) {
        if (schoolCode.isBlank()) return@LaunchedEffect
        uiState = StudentDirectoryUiState.Loading
        uiState = runCatching { repository.getStudents(schoolCode) }
            .fold(
                onSuccess = { StudentDirectoryUiState.Loaded(it) },
                onFailure = {
                    StudentDirectoryUiState.Failed(it.message ?: "学生列表加载失败")
                },
            )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(HomePageGradient)),
    ) {
        SimpleTopBar(title = "选择学生", onBack = onBack)
        if (schoolCode.isBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "尚未配置学校编号",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "请先进入系统配置填写学校编号。",
                    color = HomePageMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 10.dp, bottom = 22.dp),
                )
                Button(onClick = onOpenSystemConfig) {
                    Text("前往系统配置")
                }
            }
            return@Column
        }

        when (val current = uiState) {
            StudentDirectoryUiState.Loading -> Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
                Text("正在加载学生名单…", modifier = Modifier.padding(top = 12.dp))
            }
            is StudentDirectoryUiState.Failed -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(current.message, color = MaterialTheme.colorScheme.error)
                Row(
                    modifier = Modifier.padding(top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(onClick = onOpenSystemConfig) { Text("修改学校编号") }
                    Button(onClick = { reloadToken += 1 }) { Text("重试") }
                }
            }
            is StudentDirectoryUiState.Loaded -> {
                val normalizedQuery = query.trim()
                val students = current.response.items.filter { student ->
                    normalizedQuery.isEmpty() ||
                        student.studentName.contains(normalizedQuery, ignoreCase = true) ||
                        student.studentNo.contains(normalizedQuery, ignoreCase = true) ||
                        student.className.contains(normalizedQuery, ignoreCase = true) ||
                        student.gradeName.orEmpty().contains(normalizedQuery, ignoreCase = true)
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                ) {
                    Text(
                        text = current.response.schoolName.ifBlank { schoolCode },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 18.dp),
                    )
                    Text(
                        text = "学校编号：$schoolCode · 共 ${current.response.total} 名学生",
                        color = HomePageMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        label = { Text("搜索学生") },
                        placeholder = { Text("姓名、学号、年级或班级") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                    )
                    if (selectedStudent != null) {
                        OutlinedButton(
                            onClick = onClearStudent,
                            modifier = Modifier.padding(top = 10.dp),
                        ) {
                            Text("取消当前学生：${selectedStudent.studentName}")
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (students.isEmpty()) {
                            item {
                                Text(
                                    text = if (query.isBlank()) "当前学校暂无可选学生" else "没有匹配的学生",
                                    color = HomePageMuted,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(30.dp),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        items(students, key = StudentListItemDto::id) { student ->
                            StudentSelectionCard(
                                student = student,
                                selected = student.studentNo == selectedStudent?.studentNo,
                                onClick = {
                                    onSelectStudent(
                                        SelectedStudent(
                                            studentNo = student.studentNo,
                                            studentName = student.studentName,
                                            classId = student.classId,
                                            className = student.className,
                                            gradeName = student.gradeName.orEmpty(),
                                        ),
                                    )
                                },
                            )
                        }
                        item { Spacer(modifier = Modifier.height(20.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentSelectionCard(
    student: StudentListItemDto,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) Color(0xFFE9F0FF) else Color.White,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 0.dp else 1.dp),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(student.studentName, fontWeight = FontWeight.Bold)
                Text(
                    text = student.studentNo,
                    color = HomePageMuted,
                    modifier = Modifier.padding(top = 3.dp),
                )
                val classText = listOfNotNull(
                    student.gradeName?.takeIf(String::isNotBlank),
                    student.className.takeIf(String::isNotBlank),
                ).joinToString(" · ")
                if (classText.isNotEmpty()) {
                    Text(
                        text = classText,
                        color = HomePageMuted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            Text(
                text = if (selected) "已选择" else "选择",
                color = HomePageBlue,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
