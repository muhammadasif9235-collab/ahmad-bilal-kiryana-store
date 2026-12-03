package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class RationBillDraft(
    val posModeName: String = "MARYAM_RATION",
    val activeTabName: String = "BILL",
    val isBillingPageOpen: Boolean = false,
    val cardUid: String = "",
    val cardNumber: String = "",
    val beneficiaryName: String = "",
    val cnic: String = "",
    val phone: String = "",
    val subsidyLimitStr: String = "3000",
    val feeDeductionStr: String = "100",
    val selectedMonths: Int = 1,
    val note: String = "",
    val scannedViaNfc: Boolean = false,
    val nameAutoFilledFromCard: Boolean = false,
    val lastHandledScanAtMs: Long = 0L,
    val generalCustomerName: String = "",
    val generalCardDigits: String = "",
    val generalAmountStr: String = "",
    val generalReferenceNote: String = "",
    val quickLogName: String = "",
    val quickLogCardNo: String = "",
    val quickLogAmountStr: String = "3000",
    val cartItems: List<RationCartItem> = emptyList(),
    val updatedAtMs: Long = 0L
) {
    fun hasActiveWork(): Boolean =
        isBillingPageOpen ||
            cartItems.isNotEmpty() ||
            cardUid.isNotBlank() ||
            cardNumber.isNotBlank() ||
            beneficiaryName.isNotBlank() ||
            cnic.isNotBlank() ||
            phone.isNotBlank() ||
            note.isNotBlank() ||
            generalAmountStr.isNotBlank() ||
            generalCardDigits.isNotBlank()

    fun shouldResumeBillingDestination(): Boolean =
        posModeName == "MARYAM_RATION" && isBillingPageOpen
}

data class RegularBillDraft(
    val cartItems: List<CartItem> = emptyList(),
    val selectedCustomerId: String? = null,
    val manualCustomerName: String = "",
    val manualCustomerPhone: String = "",
    val updatedAtMs: Long = 0L
) {
    fun hasActiveWork(): Boolean =
        cartItems.isNotEmpty() ||
            !selectedCustomerId.isNullOrBlank() ||
            manualCustomerName.isNotBlank() ||
            manualCustomerPhone.isNotBlank()
}

object DraftBillCodec {

    private fun Double.safeFinite(defaultVal: Double = 0.0): Double =
        if (isNaN() || isInfinite()) defaultVal else this

    fun encodeRationDraft(draft: RationBillDraft): String {
        val root = JSONObject().apply {
            put("posModeName", draft.posModeName)
            put("activeTabName", draft.activeTabName)
            put("isBillingPageOpen", draft.isBillingPageOpen)
            put("cardUid", draft.cardUid)
            put("cardNumber", draft.cardNumber)
            put("beneficiaryName", draft.beneficiaryName)
            put("cnic", draft.cnic)
            put("phone", draft.phone)
            put("subsidyLimitStr", draft.subsidyLimitStr)
            put("feeDeductionStr", draft.feeDeductionStr)
            put("selectedMonths", draft.selectedMonths.coerceIn(1, 3))
            put("note", draft.note)
            put("scannedViaNfc", draft.scannedViaNfc)
            put("nameAutoFilledFromCard", draft.nameAutoFilledFromCard)
            put("lastHandledScanAtMs", draft.lastHandledScanAtMs)
            put("generalCustomerName", draft.generalCustomerName)
            put("generalCardDigits", draft.generalCardDigits)
            put("generalAmountStr", draft.generalAmountStr)
            put("generalReferenceNote", draft.generalReferenceNote)
            put("quickLogName", draft.quickLogName)
            put("quickLogCardNo", draft.quickLogCardNo)
            put("quickLogAmountStr", draft.quickLogAmountStr)
            put("updatedAtMs", draft.updatedAtMs)
        }

        val itemsArray = JSONArray()
        for (ci in draft.cartItems) {
            val itemObj = JSONObject().apply {
                put("id", ci.item.id)
                put("nameUrdu", ci.item.nameUrdu)
                put("nameEnglish", ci.item.nameEnglish)
                put("unit", ci.item.unit)
                put("price", ci.item.price.safeFinite(0.0))
                put("sortOrder", ci.item.sortOrder)
                put("quantity", ci.quantity.safeFinite(1.0))
                if (ci.customUnitPrice != null && !ci.customUnitPrice.isNaN() && !ci.customUnitPrice.isInfinite()) {
                    put("customUnitPrice", ci.customUnitPrice)
                }
            }
            itemsArray.put(itemObj)
        }
        root.put("cartItems", itemsArray)
        return root.toString()
    }

    fun decodeRationDraft(raw: String?): RationBillDraft {
        if (raw.isNullOrBlank()) return RationBillDraft()
        return try {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("cartItems")
            val decodedCart = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "")
                        if (id.isBlank()) continue
                        val item = RationCardItem(
                            id = id,
                            nameUrdu = obj.optString("nameUrdu", ""),
                            nameEnglish = obj.optString("nameEnglish", ""),
                            unit = obj.optString("unit", "kg"),
                            price = obj.optDouble("price", 0.0).safeFinite(0.0),
                            sortOrder = obj.optInt("sortOrder", 0)
                        )
                        val qty = obj.optDouble("quantity", 1.0).safeFinite(1.0).coerceAtLeast(0.001)
                        val customPrice = if (obj.has("customUnitPrice") && !obj.isNull("customUnitPrice")) {
                            obj.optDouble("customUnitPrice", 0.0).safeFinite(0.0)
                        } else null
                        add(RationCartItem(item = item, quantity = qty, customUnitPrice = customPrice))
                    }
                }
            }
            RationBillDraft(
                posModeName = root.optString("posModeName", "MARYAM_RATION").ifBlank { "MARYAM_RATION" },
                activeTabName = root.optString("activeTabName", "BILL").ifBlank { "BILL" },
                isBillingPageOpen = root.optBoolean("isBillingPageOpen", false),
                cardUid = root.optString("cardUid", ""),
                cardNumber = root.optString("cardNumber", ""),
                beneficiaryName = root.optString("beneficiaryName", ""),
                cnic = root.optString("cnic", ""),
                phone = root.optString("phone", ""),
                subsidyLimitStr = root.optString("subsidyLimitStr", "3000").ifBlank { "3000" },
                feeDeductionStr = root.optString("feeDeductionStr", "100"),
                selectedMonths = root.optInt("selectedMonths", 1).coerceIn(1, 3),
                note = root.optString("note", ""),
                scannedViaNfc = root.optBoolean("scannedViaNfc", false),
                nameAutoFilledFromCard = root.optBoolean("nameAutoFilledFromCard", false),
                lastHandledScanAtMs = root.optLong("lastHandledScanAtMs", 0L),
                generalCustomerName = root.optString("generalCustomerName", ""),
                generalCardDigits = root.optString("generalCardDigits", ""),
                generalAmountStr = root.optString("generalAmountStr", ""),
                generalReferenceNote = root.optString("generalReferenceNote", ""),
                quickLogName = root.optString("quickLogName", ""),
                quickLogCardNo = root.optString("quickLogCardNo", ""),
                quickLogAmountStr = root.optString("quickLogAmountStr", "3000").ifBlank { "3000" },
                cartItems = decodedCart,
                updatedAtMs = root.optLong("updatedAtMs", 0L)
            )
        } catch (_: Exception) {
            RationBillDraft()
        }
    }

    fun encodeRegularDraft(draft: RegularBillDraft): String {
        val root = JSONObject().apply {
            if (!draft.selectedCustomerId.isNullOrBlank()) {
                put("selectedCustomerId", draft.selectedCustomerId)
            }
            put("manualCustomerName", draft.manualCustomerName)
            put("manualCustomerPhone", draft.manualCustomerPhone)
            put("updatedAtMs", draft.updatedAtMs)
        }
        val arr = JSONArray()
        for (ci in draft.cartItems) {
            val obj = JSONObject().apply {
                put("productId", ci.product.id)
                put("nameUrdu", ci.product.nameUrdu)
                put("nameEnglish", ci.product.nameEnglish)
                put("category", ci.product.category)
                put("unit", ci.product.unit)
                put("costPrice", ci.product.costPrice.safeFinite(0.0))
                put("sellingPrice", ci.product.sellingPrice.safeFinite(0.0))
                put("marginPercent", ci.product.marginPercent.safeFinite(8.0))
                put("autoPriceEnabled", ci.product.autoPriceEnabled)
                put("stockQty", ci.product.stockQty.safeFinite(0.0))
                put("lowStockThreshold", ci.product.lowStockThreshold.safeFinite(5.0))
                put("barcode", ci.product.barcode)
                put("quantity", ci.quantity.safeFinite(1.0))
                if (ci.customUnitPrice != null && !ci.customUnitPrice.isNaN() && !ci.customUnitPrice.isInfinite()) {
                    put("customUnitPrice", ci.customUnitPrice)
                }
            }
            arr.put(obj)
        }
        root.put("cartItems", arr)
        return root.toString()
    }

    fun decodeRegularDraft(raw: String?): RegularBillDraft {
        if (raw.isNullOrBlank()) return RegularBillDraft()
        return try {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("cartItems")
            val decodedCart = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val pid = obj.optString("productId", "")
                        if (pid.isBlank()) continue
                        val product = Product(
                            id = pid,
                            nameUrdu = obj.optString("nameUrdu", ""),
                            nameEnglish = obj.optString("nameEnglish", ""),
                            category = obj.optString("category", ProductCategory.OTHER.name),
                            unit = obj.optString("unit", "kg"),
                            costPrice = obj.optDouble("costPrice", 0.0).safeFinite(0.0),
                            sellingPrice = obj.optDouble("sellingPrice", 0.0).safeFinite(0.0),
                            marginPercent = obj.optDouble("marginPercent", 8.0).safeFinite(8.0),
                            autoPriceEnabled = obj.optBoolean("autoPriceEnabled", true),
                            stockQty = obj.optDouble("stockQty", 0.0).safeFinite(0.0),
                            lowStockThreshold = obj.optDouble("lowStockThreshold", 5.0).safeFinite(5.0),
                            barcode = obj.optString("barcode", "")
                        )
                        val qty = obj.optDouble("quantity", 1.0).safeFinite(1.0).coerceAtLeast(0.001)
                        val customPrice = if (obj.has("customUnitPrice") && !obj.isNull("customUnitPrice")) {
                            obj.optDouble("customUnitPrice", 0.0).safeFinite(0.0)
                        } else null
                        add(CartItem(product = product, quantity = qty, customUnitPrice = customPrice))
                    }
                }
            }
            val custId = if (root.has("selectedCustomerId") && !root.isNull("selectedCustomerId")) {
                root.optString("selectedCustomerId", "").takeIf { it.isNotBlank() }
            } else null
            RegularBillDraft(
                cartItems = decodedCart,
                selectedCustomerId = custId,
                manualCustomerName = root.optString("manualCustomerName", ""),
                manualCustomerPhone = root.optString("manualCustomerPhone", ""),
                updatedAtMs = root.optLong("updatedAtMs", 0L)
            )
        } catch (_: Exception) {
            RegularBillDraft()
        }
    }
}

/**
 * Persists active unsaved billing drafts in a dedicated SharedPreferences file
 * independent of authentication/lock state so screen-off, biometric lock,
 * process death, or sign-out/re-login never discards in-progress customer bills.
 */
class DraftBillStorage(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun loadRationDraft(): RationBillDraft =
        DraftBillCodec.decodeRationDraft(prefs.getString(KEY_RATION_DRAFT, null))

    fun saveRationDraft(draft: RationBillDraft) {
        prefs.edit().putString(KEY_RATION_DRAFT, DraftBillCodec.encodeRationDraft(draft)).apply()
    }

    fun clearRationDraft() {
        prefs.edit().remove(KEY_RATION_DRAFT).apply()
    }

    fun loadRegularDraft(): RegularBillDraft =
        DraftBillCodec.decodeRegularDraft(prefs.getString(KEY_REGULAR_DRAFT, null))

    fun saveRegularDraft(draft: RegularBillDraft) {
        prefs.edit().putString(KEY_REGULAR_DRAFT, DraftBillCodec.encodeRegularDraft(draft)).apply()
    }

    fun clearRegularDraft() {
        prefs.edit().remove(KEY_REGULAR_DRAFT).apply()
    }

    private companion object {
        const val PREFS_NAME = "kiryana_active_draft_bills_prefs"
        const val KEY_RATION_DRAFT = "ration_bill_draft_json"
        const val KEY_REGULAR_DRAFT = "regular_bill_draft_json"
    }
}
