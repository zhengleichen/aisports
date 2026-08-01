package com.example.aisports.model

import java.io.File

enum class SportCategory(val title: String) {
    BASIC("基本运动动作"),
    GAME("运动游戏"),
    BROADCAST("广播操"),
}

enum class SportType {
    BASIC_ACTION,
    FRUIT_CUT,
    RHYTHM_DANCE,
    BOXING,
    SPACE_DODGE,
    BROADCAST_EXERCISE,
}

data class SportDefinition(
    val code: String,
    val name: String,
    val category: SportCategory,
    val type: SportType,
    val scoreUnit: String,
    val summary: String,
    val introduction: String,
    val implemented: Boolean,
)

object SportCatalog {
    val items: List<SportDefinition> = listOf(
        SportDefinition(
            code = "squat",
            name = "深蹲",
            category = SportCategory.BASIC,
            type = SportType.BASIC_ACTION,
            scoreUnit = "次",
            summary = "稳定下蹲并站起，AI 实时识别动作次数",
            introduction = "保持全身进入画面，双脚自然分开。下蹲至膝关节达到有效角度后重新站直，系统会完成一次计数。",
            implemented = true,
        ),
        SportDefinition(
            code = "jump_rope",
            name = "跳绳",
            category = SportCategory.BASIC,
            type = SportType.BASIC_ACTION,
            scoreUnit = "次",
            summary = "双脚连续起跳，落地后自动完成计数",
            introduction = "正对镜头并保持全身可见。双脚同时离地、稳定落地后记为一次，单脚抬起和轻微抖动不会计数。",
            implemented = true,
        ),
        SportDefinition(
            code = "jumping_jack",
            name = "开合跳",
            category = SportCategory.BASIC,
            type = SportType.BASIC_ACTION,
            scoreUnit = "次",
            summary = "完成手臂与双腿开合，实时反馈计数",
            introduction = "自然站立进入准备区域。双臂举起且双腿打开，再回到闭合站姿后记为一次完整动作。",
            implemented = true,
        ),
        SportDefinition(
            code = "fruit_cut",
            name = "体感切水果",
            category = SportCategory.GAME,
            type = SportType.FRUIT_CUT,
            scoreUnit = "分",
            summary = "挥动手臂切中水果的体感运动游戏",
            introduction = "保持上半身位于画面中央，用左右手快速划过水果。切中水果可得分并累积连击，切中炸弹会扣分并中断连击。",
            implemented = true,
        ),
        SportDefinition(
            code = "rhythm_dance",
            name = "体感节奏舞步",
            category = SportCategory.GAME,
            type = SportType.RHYTHM_DANCE,
            scoreUnit = "分",
            summary = "跟随音乐踩踏板、抬膝和跳跃的全身体感游戏",
            introduction = "保持全身位于画面中央。左脚动作看左侧音符，右脚动作看右侧音符；双脚并拢、分开和跳跃看中间音符。音符出现后按顺序完成动作，系统会记录命中、漏掉和最高连击。",
            implemented = true,
        ),
        SportDefinition(
            code = "boxing",
            name = "\u52A8\u611F\u62F3\u51FB",
            category = SportCategory.GAME,
            type = SportType.BOXING,
            scoreUnit = "\u5206",
            summary = "\u901A\u8FC7\u51FA\u62F3\u3001\u683C\u6321\u548C\u4E0B\u8E72\u5B8C\u6210\u4F53\u611F\u6311\u6218",
            introduction = "\u4FDD\u6301\u5168\u8EAB\u8FDB\u5165\u753B\u9762\uFF0C\u6839\u636E\u63D0\u793A\u5B8C\u6210\u5DE6\u53F3\u51FA\u62F3\u3001\u683C\u6321\u4E0E\u4E0B\u8E72\u52A8\u4F5C\u3002",
            implemented = true,
        ),
        SportDefinition(
            code = "space_dodge",
            name = "\u592A\u7A7A\u95EA\u907F",
            category = SportCategory.GAME,
            type = SportType.SPACE_DODGE,
            scoreUnit = "\u5206",
            summary = "\u901A\u8FC7\u5DE6\u53F3\u95EA\u907F\u3001\u4E0B\u8E72\u548C\u8DF3\u8DC3\u907F\u5F00\u969C\u788D",
            introduction = "\u4FDD\u6301\u5168\u8EAB\u8FDB\u5165\u753B\u9762\uFF0C\u6839\u636E\u592A\u7A7A\u969C\u788D\u7269\u7684\u4F4D\u7F6E\u5B8C\u6210\u95EA\u907F\u3001\u4E0B\u8E72\u6216\u8DF3\u8DC3\u3002",
            implemented = true,
        ),
        SportDefinition(
            code = "broadcast_exercise_8",
            name = "第八套广播体操",
            category = SportCategory.BROADCAST,
            type = SportType.BROADCAST_EXERCISE,
            scoreUnit = "分",
            summary = "跟随标准视频完成第八套广播体操",
            introduction = "运动页将展示标准视频和右下角摄像头画面。本版本先提供完整页面原型，视频跟练与评分功能后续开放。",
            implemented = false,
        ),
    )

    fun find(code: String?): SportDefinition? = items.firstOrNull { it.code == code }

    fun byCategory(category: SportCategory): List<SportDefinition> =
        items.filter { it.category == category }
}

sealed interface TrainingMode {
    data class Timed(val durationSeconds: Int) : TrainingMode
    data object Free : TrainingMode
}

data class TrainingResult(
    val sport: SportDefinition,
    val score: Int,
    val durationSeconds: Int,
    val isFreeMode: Boolean,
    val videoFile: File?,
    val fruitCutStats: FruitCutResultStats? = null,
    val rhythmDanceStats: RhythmDanceResultStats? = null,
    val boxingStats: BoxingResultStats? = null,
    val spaceDodgeStats: SpaceDodgeResultStats? = null,
)

data class FruitCutResultStats(
    val leftHandHits: Int,
    val rightHandHits: Int,
    val horizontalSwipes: Int,
    val verticalSwipes: Int,
    val diagonalSwipes: Int,
    val maxCombo: Int,
)

data class RhythmDanceResultStats(
    val hits: Int,
    val misses: Int,
    val maxCombo: Int,
)

data class BoxingResultStats(
    val hits: Int,
    val misses: Int,
    val leftPunches: Int,
    val rightPunches: Int,
    val guards: Int,
    val ducks: Int,
    val maxCombo: Int,
)

data class SpaceDodgeResultStats(
    val hits: Int,
    val misses: Int,
    val leftDodges: Int,
    val rightDodges: Int,
    val ducks: Int,
    val jumps: Int,
    val maxCombo: Int,
)

enum class LeaderboardPeriod(
    val apiValue: String,
    val label: String,
) {
    TOTAL("total", "总榜"),
    TODAY("today", "今日"),
    WEEK("week", "本周"),
    MONTH("month", "本月"),
}

enum class LeaderboardMetric(
    val apiValue: String,
    val label: String,
) {
    TOTAL("total", "总数"),
    COUNT("count", "个数"),
}

enum class LeaderboardScope(
    val apiValue: String,
    val label: String,
) {
    CLASS("class", "本班"),
    SCHOOL("school", "全校"),
}

val VisibleLeaderboardPeriods = listOf(
    LeaderboardPeriod.WEEK,
    LeaderboardPeriod.MONTH,
    LeaderboardPeriod.TODAY,
)

data class DurationFilter(
    val seconds: Int?,
    val label: String,
)

val PresetDurations = listOf(1, 2, 4, 6, 8, 10)

val LeaderboardDurations = listOf(DurationFilter(null, "全部时长")) +
    PresetDurations.map { DurationFilter(it * 60, "${it}分钟") }

fun formatDuration(totalSeconds: Int): String {
    val safeSeconds = totalSeconds.coerceAtLeast(0)
    val minutes = safeSeconds / 60
    val seconds = safeSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}
