package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.pick

/**
 * Pure pagination math helper so screens never require vertical or horizontal scrolling:
 * dynamically fits as many items as cleanly fit in the available viewport height, and puts
 * overflow items onto Next / Previous pages.
 */
object ViewportPagination {
    fun computePageSize(
        availableHeightDp: Float,
        estimatedItemHeightDp: Float,
        itemSpacingDp: Float,
        minPerPage: Int = 2,
        maxPerPage: Int = 12
    ): Int {
        val unit = (estimatedItemHeightDp + itemSpacingDp).coerceAtLeast(36f)
        val raw = ((availableHeightDp + itemSpacingDp) / unit).toInt()
        return raw.coerceIn(minPerPage, maxPerPage)
    }

    fun totalPages(itemCount: Int, pageSize: Int): Int {
        if (itemCount <= 0) return 1
        val safeSize = pageSize.coerceAtLeast(1)
        return ((itemCount + safeSize - 1) / safeSize).coerceAtLeast(1)
    }

    fun <T> slicePage(items: List<T>, page: Int, pageSize: Int): List<T> {
        if (items.isEmpty()) return emptyList()
        val safeSize = pageSize.coerceAtLeast(1)
        val pages = totalPages(items.size, safeSize)
        val safePage = page.coerceIn(0, pages - 1)
        val start = safePage * safeSize
        val end = (start + safeSize).coerceAtMost(items.size)
        return items.subList(start, end)
    }
}

/**
 * Screen-fitted non-scrolling container: shows exactly the items that fit inside the current
 * viewport height without any vertical scrolling, plus a crisp Next/Previous Page bar when needed.
 */
@Composable
fun <T> PagedViewport(
    items: List<T>,
    estimatedItemHeightDp: Dp,
    currentPage: Int,
    onPageChange: (Int) -> Unit,
    language: AppLanguage,
    modifier: Modifier = Modifier,
    itemSpacingDp: Dp = 6.dp,
    horizontalPaddingDp: Dp = 0.dp,
    minItemsPerPage: Int = 2,
    maxItemsPerPage: Int = 10,
    testTagPrefix: String,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    emptyContent: @Composable BoxScope.() -> Unit = {},
    itemContent: @Composable (T) -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPaddingDp),
                contentAlignment = Alignment.Center,
                content = emptyContent
            )
            return@BoxWithConstraints
        }

        val maxH = maxHeight
        val estTotalWithoutPager = (estimatedItemHeightDp * items.size) + (itemSpacingDp * (items.size - 1).coerceAtLeast(0))
        val pagerHeightReserve = 52.dp
        val fitsAllOnOnePage = estTotalWithoutPager <= maxH && items.size <= maxItemsPerPage

        val pageSize = if (fitsAllOnOnePage) {
            items.size.coerceAtLeast(1)
        } else {
            val availableForItems = (maxH - pagerHeightReserve).coerceAtLeast(estimatedItemHeightDp)
            ViewportPagination.computePageSize(
                availableHeightDp = availableForItems.value,
                estimatedItemHeightDp = estimatedItemHeightDp.value,
                itemSpacingDp = itemSpacingDp.value,
                minPerPage = minItemsPerPage,
                maxPerPage = maxItemsPerPage
            )
        }

        val totalPages = ViewportPagination.totalPages(items.size, pageSize)
        val safePage = currentPage.coerceIn(0, totalPages - 1)
        val pageItems = ViewportPagination.slicePage(items, safePage, pageSize)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPaddingDp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(itemSpacingDp)
            ) {
                pageItems.forEach { item ->
                    itemContent(item)
                }
            }

            if (totalPages > 1) {
                PaginationBar(
                    currentPage = safePage,
                    totalPages = totalPages,
                    totalItems = items.size,
                    language = language,
                    accentColor = accentColor,
                    testTagPrefix = testTagPrefix,
                    onPreviousPage = { onPageChange((safePage - 1).coerceAtLeast(0)) },
                    onNextPage = { onPageChange((safePage + 1).coerceAtMost(totalPages - 1)) },
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
fun PaginationBar(
    currentPage: Int,
    totalPages: Int,
    totalItems: Int,
    language: AppLanguage,
    accentColor: Color,
    testTagPrefix: String,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onPreviousPage,
                enabled = currentPage > 0,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = accentColor.copy(alpha = 0.14f),
                    contentColor = accentColor
                ),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("${testTagPrefix}_prev_page_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(2.dp))
                Text(
                    text = language.pick("پچھلا پیج", "Prev"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            Text(
                text = language.pick(
                    "صفحہ ${currentPage + 1} / $totalPages ($totalItems)",
                    "Page ${currentPage + 1} / $totalPages ($totalItems)"
                ),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("${testTagPrefix}_page_indicator")
            )

            FilledTonalButton(
                onClick = onNextPage,
                enabled = currentPage < totalPages - 1,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = accentColor,
                    contentColor = Color.White,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("${testTagPrefix}_next_page_btn")
            ) {
                Text(
                    text = language.pick("اگلا پیج", "Next"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(Modifier.width(2.dp))
                Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}
