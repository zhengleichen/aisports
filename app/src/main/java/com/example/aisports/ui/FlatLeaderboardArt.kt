package com.example.aisports.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

@Composable
internal fun FlatLeaderboardBackdrop() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val scale = size.width / FlatLeaderboardWidth
        drawRect(Color(0xFFDDF2FF))

        drawCircle(Color.White.copy(alpha = 0.72f), 48f * scale, Offset(702f * scale, 62f * scale))
        drawCircle(Color.White.copy(alpha = 0.72f), 33f * scale, Offset(646f * scale, 75f * scale))
        drawCircle(Color.White.copy(alpha = 0.72f), 35f * scale, Offset(760f * scale, 77f * scale))

        val buildingColors = listOf(
            Color(0xFFB8DBF5), Color(0xFFC7E5F8), Color(0xFFAFD7F3),
            Color(0xFFCBE8F9), Color(0xFFB8DDF6), Color(0xFFC5E4F8),
        )
        val buildingWidths = listOf(118f, 88f, 130f, 96f, 122f, 102f)
        var buildingX = -18f
        buildingWidths.forEachIndexed { index, width ->
            val height = if (index % 2 == 0) 82f else 62f
            drawRoundRect(
                color = buildingColors[index],
                topLeft = Offset(buildingX * scale, (282f - height) * scale),
                size = Size(width * scale, height * scale),
                cornerRadius = CornerRadius(6f * scale),
            )
            repeat(3) { windowIndex ->
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.56f),
                    topLeft = Offset(
                        (buildingX + 16f + windowIndex * 27f) * scale,
                        (294f - height) * scale,
                    ),
                    size = Size(13f * scale, 27f * scale),
                    cornerRadius = CornerRadius(3f * scale),
                )
            }
            buildingX += width + 66f
        }

        drawRect(Color(0xFFFF8068), Offset(0f, 278f * scale), Size(size.width, 12f * scale))
        drawRect(Color(0xFFFFB59F), Offset(0f, 290f * scale), Size(size.width, 7f * scale))
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(-44f * scale, 292f * scale),
            size = Size(1174f * scale, 1230f * scale),
            cornerRadius = CornerRadius(76f * scale),
        )

        val leftGround = Path().apply {
            moveTo(0f, 1396f * scale)
            cubicTo(150f * scale, 1350f * scale, 330f * scale, 1371f * scale, 520f * scale, 1448f * scale)
            lineTo(0f, 1448f * scale)
            close()
        }
        drawPath(leftGround, Color(0xFFB9E86B))
        val leftGroundTop = Path().apply {
            moveTo(0f, 1413f * scale)
            cubicTo(132f * scale, 1370f * scale, 288f * scale, 1390f * scale, 430f * scale, 1448f * scale)
            lineTo(0f, 1448f * scale)
            close()
        }
        drawPath(leftGroundTop, Color(0xFF73D07A))
        val rightGround = Path().apply {
            moveTo(765f * scale, 1448f * scale)
            cubicTo(850f * scale, 1382f * scale, 1000f * scale, 1308f * scale, 1086f * scale, 1334f * scale)
            lineTo(1086f * scale, 1448f * scale)
            close()
        }
        drawPath(rightGround, Color(0xFFB9E4FF))

        drawCircle(FlatYellow, 9f * scale, Offset(329f * scale, 1372f * scale))
        drawCircle(FlatMint, 10f * scale, Offset(685f * scale, 1390f * scale))
        drawCircle(FlatCoral, 7f * scale, Offset(842f * scale, 1345f * scale))
        drawCircle(FlatBlue, 8f * scale, Offset(1036f * scale, 1290f * scale))

        val shoe = Path().apply {
            moveTo(45f * scale, 1394f * scale)
            lineTo(101f * scale, 1362f * scale)
            lineTo(151f * scale, 1390f * scale)
            cubicTo(180f * scale, 1408f * scale, 232f * scale, 1410f * scale, 256f * scale, 1430f * scale)
            lineTo(252f * scale, 1442f * scale)
            lineTo(58f * scale, 1442f * scale)
            close()
        }
        drawPath(shoe, FlatBlue)
        drawRoundRect(
            Color.White,
            Offset(59f * scale, 1434f * scale),
            Size(197f * scale, 11f * scale),
            CornerRadius(6f * scale),
        )
        repeat(3) { lace ->
            drawLine(
                Color.White,
                Offset((116f + lace * 22f) * scale, (1394f + lace * 4f) * scale),
                Offset((137f + lace * 22f) * scale, (1382f + lace * 4f) * scale),
                5f * scale,
                StrokeCap.Round,
            )
        }

        drawArc(
            color = FlatBlue,
            startAngle = 192f,
            sweepAngle = 155f,
            useCenter = false,
            topLeft = Offset(822f * scale, 1354f * scale),
            size = Size(200f * scale, 116f * scale),
            style = Stroke(7f * scale, cap = StrokeCap.Round),
        )
        drawRoundRect(
            FlatBlue,
            Offset(795f * scale, 1415f * scale),
            Size(72f * scale, 18f * scale),
            CornerRadius(9f * scale),
        )
        drawRoundRect(
            FlatBlue,
            Offset(1000f * scale, 1411f * scale),
            Size(66f * scale, 18f * scale),
            CornerRadius(9f * scale),
        )
    }
}

@Composable
internal fun FlatHeaderArtwork(unit: Dp) {
    Box(modifier = Modifier.fillMaxSize()) {
        FlatTrophyIllustration(
            modifier = Modifier
                .offset(x = unit * 68f, y = unit * 123f)
                .size(width = unit * 188f, height = unit * 165f),
        )
        Row(
            modifier = Modifier.offset(x = unit * 290f, y = unit * 112f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Text(
                text = "运动",
                color = FlatBlue,
                fontSize = (unit.value * 68f).sp,
                fontWeight = FontWeight.ExtraBold,
            )
            androidx.compose.material3.Text(
                text = "排行榜",
                color = FlatMint,
                fontSize = (unit.value * 68f).sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        androidx.compose.material3.Text(
            text = "快乐运动  ·  一起上榜",
            color = FlatInk.copy(alpha = 0.68f),
            fontSize = (unit.value * 21f).sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.offset(x = unit * 408f, y = unit * 207f),
        )
        FlatAthleteIllustration(
            modifier = Modifier
                .offset(x = unit * 844f, y = unit * 88f)
                .size(width = unit * 178f, height = unit * 207f),
        )
    }
}

@Composable
private fun FlatTrophyIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cup = Path().apply {
            moveTo(size.width * 0.25f, size.height * 0.18f)
            lineTo(size.width * 0.75f, size.height * 0.18f)
            cubicTo(
                size.width * 0.72f, size.height * 0.54f,
                size.width * 0.63f, size.height * 0.64f,
                size.width * 0.50f, size.height * 0.66f,
            )
            cubicTo(
                size.width * 0.37f, size.height * 0.64f,
                size.width * 0.28f, size.height * 0.54f,
                size.width * 0.25f, size.height * 0.18f,
            )
            close()
        }
        drawPath(cup, FlatYellow)
        drawArc(
            FlatYellow, 95f, 175f, false,
            Offset(size.width * 0.07f, size.height * 0.23f),
            Size(size.width * 0.31f, size.height * 0.30f),
            style = Stroke(size.width * 0.08f, cap = StrokeCap.Round),
        )
        drawArc(
            FlatYellow, 270f, 175f, false,
            Offset(size.width * 0.62f, size.height * 0.23f),
            Size(size.width * 0.31f, size.height * 0.30f),
            style = Stroke(size.width * 0.08f, cap = StrokeCap.Round),
        )
        drawRect(
            FlatYellow,
            Offset(size.width * 0.45f, size.height * 0.63f),
            Size(size.width * 0.10f, size.height * 0.17f),
        )
        drawRoundRect(
            FlatCoral,
            Offset(size.width * 0.31f, size.height * 0.78f),
            Size(size.width * 0.38f, size.height * 0.10f),
            CornerRadius(size.width * 0.04f),
        )
        drawCircle(
            Color.White.copy(alpha = 0.88f),
            size.width * 0.085f,
            Offset(size.width * 0.50f, size.height * 0.39f),
        )
    }
}

@Composable
private fun FlatAthleteIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val navy = Color(0xFF224071)
        val skin = Color(0xFFFFB28E)
        drawCircle(Color(0xFF24304A), size.width * 0.13f, Offset(size.width * 0.55f, size.height * 0.15f))
        drawCircle(skin, size.width * 0.105f, Offset(size.width * 0.55f, size.height * 0.18f))
        drawRoundRect(
            FlatBlue,
            Offset(size.width * 0.40f, size.height * 0.28f),
            Size(size.width * 0.30f, size.height * 0.29f),
            CornerRadius(size.width * 0.08f),
        )
        drawLine(skin, Offset(size.width * 0.43f, size.height * 0.34f), Offset(size.width * 0.08f, size.height * 0.42f), size.width * 0.08f, StrokeCap.Round)
        drawLine(skin, Offset(size.width * 0.64f, size.height * 0.35f), Offset(size.width * 0.91f, size.height * 0.44f), size.width * 0.08f, StrokeCap.Round)
        drawRoundRect(
            navy,
            Offset(size.width * 0.37f, size.height * 0.54f),
            Size(size.width * 0.36f, size.height * 0.15f),
            CornerRadius(size.width * 0.05f),
        )
        drawLine(skin, Offset(size.width * 0.43f, size.height * 0.67f), Offset(size.width * 0.25f, size.height * 0.84f), size.width * 0.11f, StrokeCap.Round)
        drawLine(skin, Offset(size.width * 0.66f, size.height * 0.67f), Offset(size.width * 0.82f, size.height * 0.84f), size.width * 0.11f, StrokeCap.Round)
        drawLine(navy, Offset(size.width * 0.25f, size.height * 0.84f), Offset(size.width * 0.18f, size.height * 0.98f), size.width * 0.105f, StrokeCap.Round)
        drawLine(navy, Offset(size.width * 0.82f, size.height * 0.84f), Offset(size.width * 0.91f, size.height * 0.97f), size.width * 0.105f, StrokeCap.Round)
    }
}

@Composable
internal fun FlatSportIcon(
    sportCode: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        when (sportCode) {
            "jump_rope" -> {
                drawArc(
                    color = color,
                    startAngle = 170f,
                    sweepAngle = 200f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.15f, size.height * 0.08f),
                    size = Size(size.width * 0.70f, size.height * 0.78f),
                    style = Stroke(size.width * 0.09f, cap = StrokeCap.Round),
                )
                drawLine(color, Offset(size.width * 0.20f, size.height * 0.73f), Offset(size.width * 0.12f, size.height * 0.95f), size.width * 0.10f, StrokeCap.Round)
                drawLine(color, Offset(size.width * 0.80f, size.height * 0.73f), Offset(size.width * 0.88f, size.height * 0.95f), size.width * 0.10f, StrokeCap.Round)
            }

            "jumping_jack" -> {
                drawCircle(color, size.width * 0.12f, Offset(size.width * 0.50f, size.height * 0.16f))
                drawLine(color, Offset(size.width * 0.50f, size.height * 0.31f), Offset(size.width * 0.50f, size.height * 0.66f), size.width * 0.11f, StrokeCap.Round)
                drawLine(color, Offset(size.width * 0.47f, size.height * 0.40f), Offset(size.width * 0.16f, size.height * 0.14f), size.width * 0.10f, StrokeCap.Round)
                drawLine(color, Offset(size.width * 0.53f, size.height * 0.40f), Offset(size.width * 0.84f, size.height * 0.14f), size.width * 0.10f, StrokeCap.Round)
                drawLine(color, Offset(size.width * 0.48f, size.height * 0.64f), Offset(size.width * 0.23f, size.height * 0.94f), size.width * 0.11f, StrokeCap.Round)
                drawLine(color, Offset(size.width * 0.52f, size.height * 0.64f), Offset(size.width * 0.77f, size.height * 0.94f), size.width * 0.11f, StrokeCap.Round)
            }

            else -> {
                drawCircle(color, size.width * 0.12f, Offset(size.width * 0.53f, size.height * 0.16f))
                drawLine(color, Offset(size.width * 0.51f, size.height * 0.31f), Offset(size.width * 0.43f, size.height * 0.62f), size.width * 0.12f, StrokeCap.Round)
                drawLine(color, Offset(size.width * 0.45f, size.height * 0.40f), Offset(size.width * 0.16f, size.height * 0.45f), size.width * 0.10f, StrokeCap.Round)
                drawLine(color, Offset(size.width * 0.55f, size.height * 0.40f), Offset(size.width * 0.83f, size.height * 0.45f), size.width * 0.10f, StrokeCap.Round)
                drawLine(color, Offset(size.width * 0.42f, size.height * 0.61f), Offset(size.width * 0.22f, size.height * 0.84f), size.width * 0.12f, StrokeCap.Round)
                drawLine(color, Offset(size.width * 0.42f, size.height * 0.61f), Offset(size.width * 0.77f, size.height * 0.83f), size.width * 0.12f, StrokeCap.Round)
            }
        }
    }
}
