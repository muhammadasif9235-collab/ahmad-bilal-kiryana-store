package com.example.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppLanguage
import com.example.i18n.stripBidiControls

/**
 * Renders card numbers, CNICs, NFC UIDs, and reference codes strictly Left-to-Right (LTR)
 * even when the surrounding screen uses RTL Urdu layout, preventing segment reversal.
 */
@Composable
fun LtrCodeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = stripBidiControls(text),
            modifier = modifier,
            style = style.copy(
                textDirection = TextDirection.Ltr,
                textAlign = TextAlign.Left
            ),
            color = color,
            fontWeight = fontWeight,
            maxLines = maxLines,
            overflow = overflow
        )
    }
}

/**
 * Input field for POS card numbers, CNICs, and phone/reference codes that always aligns
 * cursor, typing, and scanned segments strictly Left-to-Right ("انگلش والی سائیڈ سے")
 * even when Urdu language (RTL) is active.
 */
@Composable
fun LtrCodeOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    val baseStyle = LocalTextStyle.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        OutlinedTextField(
            value = stripBidiControls(value),
            onValueChange = { incoming -> onValueChange(stripBidiControls(incoming)) },
            label = {
                Text(
                    text = label,
                    style = LocalTextStyle.current.copy(textDirection = TextDirection.Content)
                )
            },
            placeholder = placeholder?.let {
                {
                    Text(
                        text = it,
                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
                    )
                }
            },
            textStyle = baseStyle.copy(
                textDirection = TextDirection.Ltr,
                textAlign = TextAlign.Left
            ),
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            trailingIcon = trailingIcon,
            modifier = modifier
        )
    }
}
