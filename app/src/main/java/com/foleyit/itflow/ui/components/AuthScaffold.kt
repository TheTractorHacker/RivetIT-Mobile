package com.foleyit.itflow.ui.components

import android.app.Activity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.foleyit.itflow.ui.theme.Amber
import com.foleyit.itflow.ui.theme.OnAmber
import com.foleyit.itflow.ui.theme.deep

/**
 * Signed-out screens: the brand band in the palette's deep shade, then the form on a rounded sheet.
 * One scrolling column, so every field and button stays reachable above the keyboard.
 */
@Composable
fun AuthScaffold(content: @Composable ColumnScope.() -> Unit) {
    LightStatusBarIcons()
    val deep = MaterialTheme.colorScheme.deep()
    BoxWithConstraints(Modifier.fillMaxSize().background(deep).imePadding()) {
        val height = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val centre = Offset(size.width * 0.86f, size.height * 0.2f)
                    for (ring in 1..4) {
                        drawCircle(Color.White.copy(alpha = 0.07f), ring * 56.dp.toPx(), centre, style = Stroke(1.dp.toPx()))
                    }
                }
                Column(
                    Modifier.statusBarsPadding().padding(top = 36.dp, bottom = 30.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(shape = RoundedCornerShape(22.dp), color = Amber, modifier = Modifier.size(72.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            RivetItLogoMark(Modifier.size(44.dp), markColor = OnAmber, accentColor = OnAmber)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("RivetIT", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    Text(
                        "Your IT help desk, in your pocket", style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.76f), textAlign = TextAlign.Center,
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = (height - 230.dp).coerceAtLeast(0.dp)),
            ) {
                Column(
                    Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content,
                )
            }
        }
    }
}

/** Signed-out screens on show. Counted because the next one composes before the last one leaves. */
private var darkHeaders = 0

/** White clock and battery over the dark band; the theme's own choice comes back afterwards. */
@Composable
private fun LightStatusBarIcons() {
    val view = LocalView.current
    val lightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    DisposableEffect(lightTheme) {
        val controller = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        darkHeaders++
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (--darkHeaders == 0) controller?.isAppearanceLightStatusBars = lightTheme
        }
    }
}
