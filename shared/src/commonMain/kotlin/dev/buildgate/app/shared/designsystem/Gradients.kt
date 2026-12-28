package dev.buildgate.app.shared.designsystem

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object BgGradients {
    val heroPrimary: Brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF5865F2), // Discord Blurple-Violet
            Color(0xFFA855F7), // Vivid Purple
            Color(0xFFEC4899)  // Electric Pink
        )
    )

    val karmaFlame: Brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFF43F5E),
            Color(0xFFF97316),
            Color(0xFFFBBF24)
        )
    )

    val verifiedMint: Brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF10B981),
            Color(0xFF06B6D4)
        )
    )

    val trustRing: Brush = Brush.sweepGradient(
        colors = listOf(
            Color(0xFF6366F1),
            Color(0xFFEC4899),
            Color(0xFFF59E0B),
            Color(0xFF10B981),
            Color(0xFF6366F1)
        )
    )

    fun categoryAccent(category: String): Brush {
        val key = category.trim().lowercase()
        return when {
            key.contains("game") || key.contains("arcade") || key.contains("puzzle") -> Brush.linearGradient(
                listOf(Color(0xFFA855F7), Color(0xFFEC4899))
            )
            key.contains("finance") || key.contains("budget") || key.contains("business") -> Brush.linearGradient(
                listOf(Color(0xFF10B981), Color(0xFF0EA5E9))
            )
            key.contains("health") || key.contains("fitness") || key.contains("lifestyle") -> Brush.linearGradient(
                listOf(Color(0xFFF43F5E), Color(0xFFF97316))
            )
            key.contains("tool") || key.contains("dev") || key.contains("util") -> Brush.linearGradient(
                listOf(Color(0xFF3B82F6), Color(0xFF6366F1))
            )
            else -> Brush.linearGradient(
                listOf(Color(0xFF6366F1), Color(0xFF8B5CF6))
            )
        }
    }
}
