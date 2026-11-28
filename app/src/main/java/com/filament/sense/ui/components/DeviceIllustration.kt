package com.filament.sense.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath

// Ілюстрація пристрою — перебудована з SVG (Figma 17:76)
@Composable
fun DeviceIllustration(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant

    Canvas(modifier = modifier) {
        val s = size.minDimension / 200f           // scale factor (SVG viewBox = 200×200)
        val cx = size.width / 2
        val cy = size.height / 2

        // Clip всього малювання до кола щоб бар не виходив за межі
        val circlePath = Path().apply { addOval(Rect(center = Offset(cx, cy), radius = size.minDimension / 2)) }
        clipPath(circlePath) {
            // Зовнішнє коло (#2C2C2C = surfaceVariant), r=100
            drawCircle(color = surfaceVariant, radius = size.minDimension / 2, center = Offset(cx, cy))
            // Середнє коло (#383838), r=67
            drawCircle(color = Color(0xFF383838), radius = 67f * s, center = Offset(cx, cy))
            // PrimaryContainer (темно-бурштиновий), r=33
            drawCircle(color = primaryContainer, radius = 33f * s, center = Offset(cx, cy))
            // Центральна бурштинова крапка, r=16
            drawCircle(color = primary, radius = 16f * s, center = Offset(cx, cy))
            // Нижня бурштинова смужка — "підставка" котушки (clipPath не дає їй виходити за коло)
            drawRoundRect(
                color = primary,
                topLeft = Offset(16f * s, 182f * s),
                size = Size(168f * s, 18f * s),
                cornerRadius = CornerRadius(3f * s),
            )
        } // end clipPath
    }
}
