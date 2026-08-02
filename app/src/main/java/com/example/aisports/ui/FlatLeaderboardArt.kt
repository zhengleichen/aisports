package com.example.aisports.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.example.aisports.R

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
    Image(
        painter = painterResource(R.drawable.leaderboard_header),
        contentDescription = "运动排行榜",
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxWidth()
            .height(unit * 278f),
    )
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
