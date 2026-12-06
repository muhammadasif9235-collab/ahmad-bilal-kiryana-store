package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BillingCobalt
import com.example.ui.theme.BillingCobaltDark
import com.example.ui.theme.CharityForest
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.HomeTopGreen
import com.example.ui.theme.KhataRoyalIndigo
import com.example.ui.theme.KhataViolet
import com.example.ui.theme.OrderExpressOrange
import com.example.ui.theme.OrderOceanSky
import com.example.ui.theme.RationAmberGold
import com.example.ui.theme.RationImperialGreen
import com.example.ui.theme.RoznamchaJade
import com.example.ui.theme.SettingsSlate
import com.example.ui.theme.StockTerracotta
import com.example.ui.theme.StockTerracottaDark

enum class PageSectionTheme {
    HOME,
    BILLING,
    RATION_CARD,
    STOCK,
    KHATA,
    ROZNAMCHA,
    CUSTOMER_ORDER,
    RATION_FUND,
    SETTINGS
}

data class PageThemePalette(
    val topBarColor: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val lightBackdropColors: List<Color>,
    val darkBackdropColors: List<Color>,
    val headerHaloColor: Color
)

fun pagePaletteFor(theme: PageSectionTheme): PageThemePalette {
    return when (theme) {
        PageSectionTheme.HOME -> PageThemePalette(
            topBarColor = HomeTopGreen,
            primaryAccent = Color(0xFF047857),
            secondaryAccent = Color(0xFFD97706),
            lightBackdropColors = listOf(Color(0xFFCFFAEA), Color(0xFFE6FAF3), Color(0xFFF3FBF8)),
            darkBackdropColors = listOf(Color(0xFF04261E), Color(0xFF071D26), Color(0xFF09131F)),
            headerHaloColor = Color(0xFF10B981)
        )

        PageSectionTheme.BILLING -> PageThemePalette(
            topBarColor = BillingCobaltDark,
            primaryAccent = BillingCobalt,
            secondaryAccent = Color(0xFF0284C7),
            lightBackdropColors = listOf(Color(0xFFDBEAFE), Color(0xFFEFF6FF), Color(0xFFF5F8FF)),
            darkBackdropColors = listOf(Color(0xFF0C1E4A), Color(0xFF0D1836), Color(0xFF091124)),
            headerHaloColor = Color(0xFF3B82F6)
        )

        PageSectionTheme.RATION_CARD -> PageThemePalette(
            topBarColor = RationImperialGreen,
            primaryAccent = RationImperialGreen,
            secondaryAccent = RationAmberGold,
            lightBackdropColors = listOf(Color(0xFFD1FAE5), Color(0xFFFEF3C7), Color(0xFFF7FDF9)),
            darkBackdropColors = listOf(Color(0xFF063225), Color(0xFF1A2218), Color(0xFF0A1416)),
            headerHaloColor = Color(0xFF059669)
        )

        PageSectionTheme.STOCK -> PageThemePalette(
            topBarColor = StockTerracottaDark,
            primaryAccent = StockTerracotta,
            secondaryAccent = Color(0xFFE11D48),
            lightBackdropColors = listOf(Color(0xFFFED7AA), Color(0xFFFFEDD5), Color(0xFFFFF8F1)),
            darkBackdropColors = listOf(Color(0xFF3A1A0B), Color(0xFF231614), Color(0xFF141118)),
            headerHaloColor = Color(0xFFF59E0B)
        )

        PageSectionTheme.KHATA -> PageThemePalette(
            topBarColor = KhataRoyalIndigo,
            primaryAccent = KhataRoyalIndigo,
            secondaryAccent = KhataViolet,
            lightBackdropColors = listOf(Color(0xFFE0E7FF), Color(0xFFEDE9FE), Color(0xFFF6F5FF)),
            darkBackdropColors = listOf(Color(0xFF1A164B), Color(0xFF1B1539), Color(0xFF0F1024)),
            headerHaloColor = Color(0xFF6366F1)
        )

        PageSectionTheme.ROZNAMCHA -> PageThemePalette(
            topBarColor = RoznamchaJade,
            primaryAccent = Color(0xFF059669),
            secondaryAccent = Color(0xFF0D9488),
            lightBackdropColors = listOf(Color(0xFFCCFBF1), Color(0xFFE6FFFA), Color(0xFFF4FDFB)),
            darkBackdropColors = listOf(Color(0xFF052E28), Color(0xFF082227), Color(0xFF0A151D)),
            headerHaloColor = Color(0xFF14B8A6)
        )

        PageSectionTheme.CUSTOMER_ORDER -> PageThemePalette(
            topBarColor = OrderOceanSky,
            primaryAccent = OrderOceanSky,
            secondaryAccent = OrderExpressOrange,
            lightBackdropColors = listOf(Color(0xFFBAE6FD), Color(0xFFE0F2FE), Color(0xFFF3FAFF)),
            darkBackdropColors = listOf(Color(0xFF082C47), Color(0xFF0A2036), Color(0xFF091423)),
            headerHaloColor = Color(0xFF0EA5E9)
        )

        PageSectionTheme.RATION_FUND -> PageThemePalette(
            topBarColor = CharityForest,
            primaryAccent = Color(0xFF047857),
            secondaryAccent = Color(0xFFCA8A04),
            lightBackdropColors = listOf(Color(0xFFBBF7D0), Color(0xFFFEF9C3), Color(0xFFF4FBF6)),
            darkBackdropColors = listOf(Color(0xFF042D1E), Color(0xFF1C2312), Color(0xFF091513)),
            headerHaloColor = GoldShimmer
        )

        PageSectionTheme.SETTINGS -> PageThemePalette(
            topBarColor = SettingsSlate,
            primaryAccent = Color(0xFF2563EB),
            secondaryAccent = Color(0xFF0F766E),
            lightBackdropColors = listOf(Color(0xFFCBD5E1), Color(0xFFE2E8F0), Color(0xFFF1F5F9)),
            darkBackdropColors = listOf(Color(0xFF0F172A), Color(0xFF172136), Color(0xFF0B1120)),
            headerHaloColor = Color(0xFF475569)
        )
    }
}

@Composable
fun PageThemedBackdrop(
    theme: PageSectionTheme,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable BoxScope.() -> Unit
) {
    val palette = pagePaletteFor(theme)
    val bgColors = if (darkTheme) palette.darkBackdropColors else palette.lightBackdropColors
    val haloAlpha = if (darkTheme) 0.22f else 0.26f
    val ringAlpha = if (darkTheme) 0.14f else 0.18f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = bgColors))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas

            val primaryRadius = (w * 0.82f).coerceAtLeast(1f)
            val secondaryRadius = (w * 0.68f).coerceAtLeast(1f)
            val primaryCenter = Offset(w * 0.85f, h * 0.08f)
            val secondaryCenter = Offset(w * 0.12f, h * 0.86f)

            // Soft top radiant color wash
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.headerHaloColor.copy(alpha = haloAlpha),
                        Color.Transparent
                    ),
                    center = primaryCenter,
                    radius = primaryRadius
                ),
                radius = primaryRadius,
                center = primaryCenter
            )

            // Secondary bottom-left colorful orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.secondaryAccent.copy(alpha = haloAlpha * 0.78f),
                        Color.Transparent
                    ),
                    center = secondaryCenter,
                    radius = secondaryRadius
                ),
                radius = secondaryRadius,
                center = secondaryCenter
            )

            // Crisp architectural ring arcs for subtle fintech geometric texture
            drawCircle(
                color = palette.primaryAccent.copy(alpha = ringAlpha),
                radius = (w * 0.56f).coerceAtLeast(1f),
                center = Offset(w * 0.94f, h * 0.14f),
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = palette.secondaryAccent.copy(alpha = ringAlpha * 0.85f),
                radius = (w * 0.42f).coerceAtLeast(1f),
                center = Offset(w * 0.05f, h * 0.78f),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        content()
    }
}
