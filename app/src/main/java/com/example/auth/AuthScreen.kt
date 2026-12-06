package com.example.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.example.R
import com.example.ui.components.ShopLogoBadge
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.GoldShimmer

/**
 * Clean, uncluttered startup entry screen when neither PIN nor biometric lock is enabled.
 * Displays ONLY the rich emerald green background and the large centered Ahmad Bilal Kiryana Store logo,
 * and waits until the user taps the screen/logo to enter the app.
 */
@Composable
fun AuthScreen(
    customPhotoPath: String? = null,
    onContinue: () -> Unit
) {
    var handledContinue by remember { mutableStateOf(false) }
    val triggerContinue = remember(onContinue) {
        {
            if (!handledContinue) {
                handledContinue = true
                onContinue()
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        EmeraldPrimaryDark,
                        EmeraldPrimary,
                        Color(0xFF065F46)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                role = Role.Button,
                onClickLabel = "Enter Store",
                onClick = triggerContinue
            )
            .testTag("clean_startup_entry_screen"),
        contentAlignment = Alignment.Center
    ) {
        val logoSize = min(maxWidth * 0.62f, maxHeight * 0.36f).coerceIn(200.dp, 260.dp)

        Box(
            modifier = Modifier
                .size(logoSize)
                .clip(CircleShape)
                .border(
                    width = 3.5.dp,
                    brush = Brush.linearGradient(
                        listOf(GoldShimmer, Color(0xFFF59E0B), GoldShimmer)
                    ),
                    shape = CircleShape
                )
                .clickable(onClick = triggerContinue)
                .testTag("clean_startup_logo"),
            contentAlignment = Alignment.Center
        ) {
            ShopLogoBadge(
                resId = R.drawable.img_shop_logo,
                contentDescription = "Store Logo - Tap to Enter",
                maxWidthPx = 720,
                customPhotoPath = customPhotoPath,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        }
    }
}
