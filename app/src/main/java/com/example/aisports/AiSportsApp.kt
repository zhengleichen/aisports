package com.example.aisports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.example.aisports.data.AppSettingsStore
import com.example.aisports.data.DefaultMobileSportsRepository
import com.example.aisports.data.StudentSelectionStore
import com.example.aisports.model.SportCatalog
import com.example.aisports.model.SportType
import com.example.aisports.model.TrainingMode
import com.example.aisports.ui.BasicTrainingScreen
import com.example.aisports.ui.BoxingTrainingScreen
import com.example.aisports.ui.FruitCutTrainingScreen
import com.example.aisports.ui.HomeScreen
import com.example.aisports.ui.LeaderboardScreen
import com.example.aisports.ui.LocalSelectedStudent
import com.example.aisports.ui.LocalUseFrontCamera
import com.example.aisports.ui.PlaceholderTrainingScreen
import com.example.aisports.ui.RhythmDanceTrainingScreen
import com.example.aisports.ui.SpaceDodgeTrainingScreen
import com.example.aisports.ui.SportIntroScreen
import com.example.aisports.ui.SportRecordDetailScreen
import com.example.aisports.ui.SportRecordsScreen
import com.example.aisports.ui.StudentSelectionScreen
import com.example.aisports.ui.SystemConfigScreen
import com.example.aisports.ui.WeeklyStarsScreen

private object Routes {
    const val HOME = "home"
    const val SYSTEM_CONFIG = "system-config"
    const val STUDENT_SELECTION = "student-selection"
    const val WEEKLY_STARS = "weekly-stars"
    const val INTRO = "intro/{sportCode}"
    const val LEADERBOARD = "leaderboard/{sportCode}"
    const val RECORDS = "records/{sportCode}"
    const val RECORD_DETAIL = "record-detail/{recordId}"
    const val TRAINING =
        "training/{sportCode}?durationSeconds={durationSeconds}&free={free}"

    fun intro(sportCode: String) = "intro/$sportCode"
    fun leaderboard(sportCode: String) = "leaderboard/$sportCode"
    fun records(sportCode: String) = "records/$sportCode"
    fun recordDetail(recordId: Long) = "record-detail/$recordId"
    fun training(sportCode: String, mode: TrainingMode): String = when (mode) {
        is TrainingMode.Timed ->
            "training/$sportCode?durationSeconds=${mode.durationSeconds}&free=false"
        TrainingMode.Free -> "training/$sportCode?durationSeconds=0&free=true"
    }
}

@Composable
fun AiSportsApp(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val repository = remember(context) {
        DefaultMobileSportsRepository.create(context.applicationContext)
    }
    val studentSelectionStore = remember(context) {
        StudentSelectionStore(context.applicationContext)
    }
    val appSettingsStore = remember(context) {
        AppSettingsStore(context.applicationContext)
    }
    val studentSelection by studentSelectionStore.state.collectAsStateWithLifecycle()
    val appSettings by appSettingsStore.state.collectAsStateWithLifecycle()

    LaunchedEffect(
        studentSelection.schoolCode,
        studentSelection.selectedStudent?.studentNo,
    ) {
        val selected = studentSelection.selectedStudent
        if (
            selected != null &&
            (selected.classId == null || selected.className.isBlank() || selected.gradeName.isBlank()) &&
            studentSelection.schoolCode.isNotBlank()
        ) {
            runCatching {
                repository.getStudents(studentSelection.schoolCode)
            }.getOrNull()
                ?.items
                ?.firstOrNull { student -> student.studentNo == selected.studentNo }
                ?.let { student ->
                    studentSelectionStore.selectStudent(
                        selected.copy(
                            classId = student.classId,
                            className = student.className,
                            gradeName = student.gradeName.orEmpty(),
                        ),
                    )
                }
        }
    }

    CompositionLocalProvider(
        LocalSelectedStudent provides studentSelection.selectedStudent,
        LocalUseFrontCamera provides appSettings.useFrontCamera,
    ) {
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = modifier,
        ) {
            composable(
                Routes.HOME,
                deepLinks = listOf(navDeepLink { uriPattern = "aisports://home" }),
            ) {
                HomeScreen(
                    onSportClick = { navController.navigate(Routes.intro(it.code)) },
                    selectedStudent = studentSelection.selectedStudent,
                    onSelectStudent = { navController.navigate(Routes.STUDENT_SELECTION) },
                    onOpenWeeklyStars = { navController.navigate(Routes.WEEKLY_STARS) },
                    onOpenSystemConfig = { navController.navigate(Routes.SYSTEM_CONFIG) },
                )
            }
            composable(
                Routes.SYSTEM_CONFIG,
                deepLinks = listOf(navDeepLink { uriPattern = "aisports://system-config" }),
            ) {
                SystemConfigScreen(
                    schoolCode = studentSelection.schoolCode,
                    selectedStudent = studentSelection.selectedStudent,
                    useFrontCamera = appSettings.useFrontCamera,
                    onSaveSchoolCode = studentSelectionStore::saveSchoolCode,
                    onSaveUseFrontCamera = appSettingsStore::saveUseFrontCamera,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                Routes.STUDENT_SELECTION,
                deepLinks = listOf(navDeepLink { uriPattern = "aisports://student-selection" }),
            ) {
                StudentSelectionScreen(
                    schoolCode = studentSelection.schoolCode,
                    selectedStudent = studentSelection.selectedStudent,
                    repository = repository,
                    onBack = { navController.popBackStack() },
                    onOpenSystemConfig = { navController.navigate(Routes.SYSTEM_CONFIG) },
                    onSelectStudent = { student ->
                        studentSelectionStore.selectStudent(student)
                        navController.popBackStack()
                    },
                    onClearStudent = {
                        studentSelectionStore.clearSelectedStudent()
                        navController.popBackStack()
                    },
                )
            }
        composable(
            route = Routes.WEEKLY_STARS,
            deepLinks = listOf(navDeepLink { uriPattern = "aisports://weekly-stars" }),
        ) {
            WeeklyStarsScreen(
                repository = repository,
                schoolCode = studentSelection.schoolCode,
                selectedStudent = studentSelection.selectedStudent,
                onBack = { navController.popBackStack() },
                onOpenSystemConfig = { navController.navigate(Routes.SYSTEM_CONFIG) },
                onSelectStudent = { navController.navigate(Routes.STUDENT_SELECTION) },
            )
        }
        composable(
            route = Routes.INTRO,
            arguments = listOf(navArgument("sportCode") { type = NavType.StringType }),
            deepLinks = listOf(navDeepLink { uriPattern = "aisports://intro/{sportCode}" }),
        ) { entry ->
            val sport = SportCatalog.find(entry.arguments?.getString("sportCode"))
            if (sport != null) {
                SportIntroScreen(
                    sport = sport,
                    onBack = { navController.popBackStack() },
                    onStart = { mode ->
                        navController.navigate(Routes.training(sport.code, mode))
                    },
                    onLeaderboard = {
                        navController.navigate(Routes.leaderboard(sport.code))
                    },
                    onRecords = {
                        navController.navigate(Routes.records(sport.code))
                    },
                )
            }
        }
        composable(
            route = Routes.LEADERBOARD,
            arguments = listOf(navArgument("sportCode") { type = NavType.StringType }),
            deepLinks = listOf(navDeepLink { uriPattern = "aisports://leaderboard/{sportCode}" }),
        ) { entry ->
            val sport = SportCatalog.find(entry.arguments?.getString("sportCode"))
            if (sport != null) {
                LeaderboardScreen(
                    sport = sport,
                    repository = repository,
                    schoolCode = studentSelection.schoolCode,
                    selectedStudent = studentSelection.selectedStudent,
                    onBack = { navController.popBackStack() },
                    onOpenSystemConfig = { navController.navigate(Routes.SYSTEM_CONFIG) },
                    onSelectStudent = { navController.navigate(Routes.STUDENT_SELECTION) },
                    onSportChange = { nextSport ->
                        navController.navigate(Routes.leaderboard(nextSport.code)) {
                            launchSingleTop = true
                        }
                    },
                )
            }
        }
        composable(
            route = Routes.RECORDS,
            arguments = listOf(navArgument("sportCode") { type = NavType.StringType }),
            deepLinks = listOf(navDeepLink { uriPattern = "aisports://records/{sportCode}" }),
        ) { entry ->
            val sport = SportCatalog.find(entry.arguments?.getString("sportCode"))
            if (sport != null) {
                SportRecordsScreen(
                    initialSport = sport,
                    repository = repository,
                    selectedStudent = studentSelection.selectedStudent,
                    onBack = { navController.popBackStack() },
                    onSelectStudent = { navController.navigate(Routes.STUDENT_SELECTION) },
                    onRecordClick = { recordId ->
                        navController.navigate(Routes.recordDetail(recordId))
                    },
                )
            }
        }
        composable(
            route = Routes.RECORD_DETAIL,
            arguments = listOf(
                navArgument("recordId") { type = NavType.LongType },
            ),
            deepLinks = listOf(
                navDeepLink { uriPattern = "aisports://record-detail/{recordId}" },
            ),
        ) { entry ->
            val recordId = entry.arguments?.getLong("recordId") ?: return@composable
            SportRecordDetailScreen(
                recordId = recordId,
                repository = repository,
                selectedStudent = studentSelection.selectedStudent,
                onBack = { navController.popBackStack() },
                onSelectStudent = { navController.navigate(Routes.STUDENT_SELECTION) },
            )
        }
        composable(
            route = Routes.TRAINING,
            arguments = listOf(
                navArgument("sportCode") { type = NavType.StringType },
                navArgument("durationSeconds") {
                    type = NavType.IntType
                    defaultValue = 60
                },
                navArgument("free") {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
            deepLinks = listOf(
                navDeepLink { uriPattern = "aisports://training/{sportCode}?durationSeconds={durationSeconds}&free={free}" }
            ),
        ) { entry ->
            val sport = SportCatalog.find(entry.arguments?.getString("sportCode"))
            if (sport != null) {
                val isFree = entry.arguments?.getBoolean("free") == true
                val mode = if (isFree) {
                    TrainingMode.Free
                } else {
                    TrainingMode.Timed(
                        entry.arguments?.getInt("durationSeconds") ?: 60,
                    )
                }
                when (sport.type) {
                    SportType.BASIC_ACTION -> BasicTrainingScreen(
                        sport = sport,
                        mode = mode,
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onSubmitted = { navController.popBackStack() },
                    )
                    SportType.FRUIT_CUT -> FruitCutTrainingScreen(
                        sport = sport,
                        mode = mode,
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onSubmitted = { navController.popBackStack() },
                    )
                    SportType.RHYTHM_DANCE -> RhythmDanceTrainingScreen(
                        sport = sport,
                        mode = mode,
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onSubmitted = { navController.popBackStack() },
                    )
                    SportType.BOXING -> BoxingTrainingScreen(
                        sport = sport,
                        mode = mode,
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onSubmitted = { navController.popBackStack() },
                    )
                    SportType.SPACE_DODGE -> SpaceDodgeTrainingScreen(
                        sport = sport,
                        mode = mode,
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onSubmitted = { navController.popBackStack() },
                    )
                    SportType.BROADCAST_EXERCISE -> PlaceholderTrainingScreen(
                        sport = sport,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
        }
    }
}
