package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.PosGraphAnalytics
import com.example.data.RationBillDraft
import com.example.data.RationCardBill
import com.example.i18n.AppLanguage
import com.example.ui.screens.MaryamRationCardScreen
import com.example.ui.screens.PosCardMode
import com.example.ui.screens.RationCardTab
import com.example.ui.theme.KiryanaTheme
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PosDailyGraphTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun calAt(year: Int, monthZeroBased: Int, day: Int, hour: Int = 11): Calendar =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 15)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    @Test
    fun buildDailyBucketsForMonth_groupsCardsCountsAmountsAndFeesAccurately() {
        val refCal = calAt(2026, Calendar.DECEMBER, 6, 18)
        val dec6First = RationCardBill(
            id = "b1",
            billNumber = "RC-01",
            cardNumber = "6221 **** **** 1111",
            beneficiaryName = "علی رضا",
            monthKey = "2026-12",
            totalAmount = 3000.0,
            feeDeduction = 100.0,
            createdAt = Timestamp(calAt(2026, Calendar.DECEMBER, 6, 10).time)
        )
        val dec6Second = RationCardBill(
            id = "b2",
            billNumber = "RC-02",
            cardNumber = "6221 **** **** 2222",
            beneficiaryName = "فاطمہ بی بی",
            monthKey = "2026-12",
            totalAmount = 6000.0,
            feeDeduction = 0.0,
            createdAt = Timestamp(calAt(2026, Calendar.DECEMBER, 6, 15).time)
        )
        val dec4Single = RationCardBill(
            id = "b3",
            billNumber = "RC-03",
            cardNumber = "6221 **** **** 3333",
            beneficiaryName = "محمد اکرم",
            monthKey = "2026-12",
            totalAmount = 10000.0,
            feeDeduction = 150.0,
            createdAt = Timestamp(calAt(2026, Calendar.DECEMBER, 4, 14).time)
        )

        val buckets = PosGraphAnalytics.buildDailyBucketsForMonth(
            bills = listOf(dec6First, dec6Second, dec4Single),
            monthKey = "2026-12",
            referenceMillis = refCal.timeInMillis
        )

        assertEquals(6, buckets.size)

        val dec6Bucket = buckets.first { it.dateKey == "2026-12-06" }
        assertEquals(2, dec6Bucket.cardsCount)
        assertEquals(9000.0, dec6Bucket.grossAmount, 0.001)
        assertEquals(208.8, dec6Bucket.govtFeeCut(2.32), 0.01)
        assertEquals(100.0, dec6Bucket.serviceFeeTotal, 0.001)
        assertEquals(listOf("b2", "b1"), dec6Bucket.logs.map { it.id })

        val dec4Bucket = buckets.first { it.dateKey == "2026-12-04" }
        assertEquals(1, dec4Bucket.cardsCount)
        assertEquals(10000.0, dec4Bucket.grossAmount, 0.001)
        assertEquals(232.0, dec4Bucket.govtFeeCut(2.32), 0.01)
        assertEquals(150.0, dec4Bucket.serviceFeeTotal, 0.001)

        val dec5Bucket = buckets.first { it.dateKey == "2026-12-05" }
        assertEquals(0, dec5Bucket.cardsCount)
        assertEquals(0.0, dec5Bucket.grossAmount, 0.001)
        assertEquals(0.0, dec5Bucket.govtFeeCut(2.32), 0.001)

        val resolved = PosGraphAnalytics.resolveSelectedDateKey(
            dailyBuckets = buckets,
            currentSelectedDateKey = "2026-11-30",
            todayDateKey = "2026-12-06"
        )
        assertEquals("2026-12-06", resolved)
    }

    @Test
    fun switchingToDailyGraph_andTappingDifferentDateBar_updatesCountsFeesAndCardsList() {
        val nowCal = Calendar.getInstance()
        val year = nowCal.get(Calendar.YEAR)
        val month = nowCal.get(Calendar.MONTH)
        val todayDay = nowCal.get(Calendar.DAY_OF_MONTH)
        val otherDay = if (todayDay > 1) todayDay - 1 else 2

        val todayCal = calAt(year, month, todayDay, 10)
        val otherCal = calAt(year, month, otherDay, 12)
        val todayKey = PosGraphAnalytics.formatDateKey(todayCal.timeInMillis)
        val otherKey = PosGraphAnalytics.formatDateKey(otherCal.timeInMillis)
        val monthKey = PosGraphAnalytics.formatMonthKey(todayCal.timeInMillis)

        val todayCard = RationCardBill(
            id = "card_today_1",
            billNumber = "RC-TODAY",
            cardNumber = "6221 **** **** 8899",
            beneficiaryName = "آج کا صارف",
            monthKey = monthKey,
            totalAmount = 3000.0,
            feeDeduction = 0.0,
            createdAt = Timestamp(Date(todayCal.timeInMillis))
        )
        val otherCard1 = RationCardBill(
            id = "card_other_1",
            billNumber = "RC-OTHER-1",
            cardNumber = "6221 **** **** 4455",
            beneficiaryName = "پچھلی تاریخ کارڈ 1",
            monthKey = monthKey,
            totalAmount = 5000.0,
            feeDeduction = 0.0,
            createdAt = Timestamp(Date(otherCal.timeInMillis))
        )
        val otherCard2 = RationCardBill(
            id = "card_other_2",
            billNumber = "RC-OTHER-2",
            cardNumber = "6221 **** **** 6677",
            beneficiaryName = "پچھلی تاریخ کارڈ 2",
            monthKey = monthKey,
            totalAmount = 5000.0,
            feeDeduction = 0.0,
            createdAt = Timestamp(Date(otherCal.timeInMillis + 60_000L))
        )

        composeRule.setContent {
            KiryanaTheme(language = AppLanguage.URDU, darkTheme = false) {
                MaryamRationCardScreen(
                    language = AppLanguage.URDU,
                    rationItems = emptyList(),
                    rationBills = listOf(todayCard, otherCard1, otherCard2),
                    scannedNfcCard = null,
                    isBusy = false,
                    onClearScannedNfc = {},
                    onSaveRationItem = { _, _, _, _, _, _ -> },
                    onDeleteRationItem = {},
                    onCheckoutRationBill = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onOpenReceipt = {},
                    onOpenCharityFund = {},
                    draft = RationBillDraft(
                        posModeName = PosCardMode.MARYAM_RATION.name,
                        activeTabName = RationCardTab.GRAPH.name
                    )
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("monthly_summary_card").assertIsDisplayed()

        // Switch to Daily (Date-Wise) Graph mode
        composeRule.onNodeWithTag("pos_graph_mode_daily").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("daily_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("daily_summary_cards_count").assertTextContains("1", substring = true)
        composeRule.onNodeWithTag("daily_cards_list").performScrollToNode(hasTestTag("daily_card_item_card_today_1"))
        composeRule.onNodeWithTag("daily_card_item_card_today_1").assertIsDisplayed()

        // Scroll back to header / chip and tap the other date's chip
        composeRule.onNodeWithTag("daily_cards_list").performScrollToNode(hasTestTag("daily_summary_card"))
        composeRule.onNodeWithTag("daily_chip_$otherKey").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("daily_summary_cards_count").assertTextContains("2", substring = true)
        composeRule.onNodeWithTag("daily_summary_total_amount").assertTextContains("10,000", substring = true)
        composeRule.onNodeWithTag("daily_summary_fee_cut").assertTextContains("232", substring = true)
        composeRule.onNodeWithTag("daily_cards_list").performScrollToNode(hasTestTag("daily_card_item_card_other_1"))
        composeRule.onNodeWithTag("daily_card_item_card_other_1").assertIsDisplayed()
        composeRule.onNodeWithTag("daily_cards_list").performScrollToNode(hasTestTag("daily_card_item_card_other_2"))
        composeRule.onNodeWithTag("daily_card_item_card_other_2").assertIsDisplayed()
        assertTrue(todayKey != otherKey)
    }
}
