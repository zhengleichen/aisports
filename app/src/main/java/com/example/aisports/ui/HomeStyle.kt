package com.example.aisports.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text

internal val HomePageBlue = Color(0xFF087FF5)
internal val HomePageOrange = Color(0xFFFF8B32)
internal val HomePageGreen = Color(0xFF2BC47D)
internal val HomePageInk = Color(0xFF102C49)
internal val HomePageMuted = Color(0xFF668097)
internal val HomePageGradient = listOf(
    Color(0xFFD9EFFF),
    Color(0xFFF7FAFC),
    Color(0xFFE8FBF4),
)

@Composable
internal fun HomeStyleBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(HomePageGradient)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = size.minDimension * 0.28f,
                center = androidx.compose.ui.geometry.Offset(size.width * 0.94f, size.height * 0.14f),
            )
            drawCircle(
                color = Color(0xFFFFD878).copy(alpha = 0.14f),
                radius = size.minDimension * 0.20f,
                center = androidx.compose.ui.geometry.Offset(size.width * 0.02f, size.height * 0.62f),
            )
            drawCircle(
                color = HomePageGreen.copy(alpha = 0.08f),
                radius = size.minDimension * 0.30f,
                center = androidx.compose.ui.geometry.Offset(size.width * 0.88f, size.height * 0.92f),
            )
        }
        content()
    }
}

@Composable
internal fun HomeStyleTopBar(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(Color.White.copy(alpha = 0.92f), CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Text("‹", color = HomePageInk, fontSize = 30.sp, lineHeight = 30.sp)
        }
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(start = 13.dp),
        ) {
            Text(
                text = title,
                color = HomePageInk,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
            )
            subtitle?.let {
                Text(
                    text = it,
                    color = HomePageMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
    }
}
