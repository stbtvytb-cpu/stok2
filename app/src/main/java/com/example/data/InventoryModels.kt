package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar

enum class MovementType(val label: String) {
    IN("Stok Masuk"),
    OUT("Stok Keluar"),
    ADJUST("Penyesuaian");

    companion object {
        fun fromRaw(raw: String): MovementType =
            entries.firstOrNull { it.name == raw } ?: ADJUST
    }
}

@Keep
@IgnoreExtraProperties
data class StockItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val sku: String = "",
    val quantity: Long = 0L,
    val extraKg: Long = 0L,
    val minStock: Long = 5L,
    val price: Long = 0L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val isFinishedGood: Boolean
        get() = notes.contains("Bahan jadi", ignoreCase = true)

    val stockStatus: StockHealthStatus
        get() = when {
            quantity <= 0L && extraKg <= 0L -> StockHealthStatus.OUT_OF_STOCK
            minStock > 0L && quantity <= minStock -> StockHealthStatus.LOW_STOCK
            else -> StockHealthStatus.HEALTHY
        }

    val totalValue: Long
        get() = quantity * price

    fun effectiveStockStatus(calculatedFinishedKgLong: Long): StockHealthStatus =
        if (isFinishedGood) {
            when {
                calculatedFinishedKgLong <= 0L -> StockHealthStatus.OUT_OF_STOCK
                minStock > 0L && calculatedFinishedKgLong <= minStock -> StockHealthStatus.LOW_STOCK
                else -> StockHealthStatus.HEALTHY
            }
        } else {
            stockStatus
        }
}

const val RAW_TO_FINISHED_RATIO = 0.8

fun StockItem.totalWeightKg(sackWeightKg: Int): Long {
    val safeSackWeight = sackWeightKg.coerceAtLeast(1).toLong()
    return quantity * safeSackWeight + extraKg
}

fun calculateRawTotalKg(items: List<StockItem>, sackWeightKg: Int): Long =
    items.filter { !it.isFinishedGood }.sumOf { it.totalWeightKg(sackWeightKg) }

fun calculateFinishedStockKgExact(rawTotalKg: Long): Double =
    (rawTotalKg.coerceAtLeast(0L) * 10.0) / 8.0

fun calculateFinishedStockKgLong(rawTotalKg: Long): Long =
    (rawTotalKg.coerceAtLeast(0L) * 10L) / 8L

fun calculateRawNeededKgForSale(finishedQtyKg: Long, maxRawKg: Long): Long =
    kotlin.math.round(finishedQtyKg * RAW_TO_FINISHED_RATIO)
        .toLong()
        .coerceIn(1L, maxRawKg.coerceAtLeast(1L))

enum class StockHealthStatus {
    HEALTHY,
    LOW_STOCK,
    OUT_OF_STOCK,
}

@Keep
@IgnoreExtraProperties
data class StockMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val type: String = MovementType.IN.name,
    val delta: Long = 0L,
    val previousQty: Long = 0L,
    val newQty: Long = 0L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val typeEnum: MovementType
        get() = MovementType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class SaleRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val quantity: Long = 0L,
    val unitPrice: Long = 0L,
    val totalPrice: Long = 0L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class RawMaterialUsageToday(
    val itemId: String,
    val itemName: String,
    val totalUsedKg: Long,
    val usedSacks: Long,
    val remainingKg: Long,
)

private val KG_USAGE_NOTE_REGEX = Regex("""-(\d+)\s*kg""")

fun extractMovementUsedKg(movement: StockMovement): Long? =
    KG_USAGE_NOTE_REGEX.find(movement.note)?.groupValues?.getOrNull(1)?.toLongOrNull()

fun calculateRawMaterialUsageToday(
    items: List<StockItem>,
    movements: List<StockMovement>,
    sackWeightKg: Int,
): List<RawMaterialUsageToday> {
    val safeSackWeight = sackWeightKg.coerceAtLeast(1).toLong()
    val itemById = items.associateBy { it.id }

    val todayCal = Calendar.getInstance()
    val todayYear = todayCal.get(Calendar.YEAR)
    val todayDay = todayCal.get(Calendar.DAY_OF_YEAR)
    val movCal = Calendar.getInstance()

    val usageByItemId = linkedMapOf<String, Pair<String, Long>>()
    for (movement in movements) {
        val isUsage = movement.typeEnum == MovementType.OUT ||
            (movement.typeEnum == MovementType.ADJUST && movement.delta < 0L)
        if (!isUsage) continue

        val linkedItem = itemById[movement.itemId]
        if (linkedItem?.isFinishedGood == true) continue

        val ts = movement.createdAt ?: continue
        movCal.time = ts.toDate()
        if (movCal.get(Calendar.YEAR) != todayYear || movCal.get(Calendar.DAY_OF_YEAR) != todayDay) {
            continue
        }

        val usedKg = extractMovementUsedKg(movement)
            ?: if (movement.delta < 0L) (-movement.delta) * safeSackWeight else 0L
        if (usedKg <= 0L) continue

        val displayName = linkedItem?.name?.takeIf { it.isNotBlank() }
            ?: movement.itemName.ifBlank { "Bahan Baku" }
        val existing = usageByItemId[movement.itemId]
        usageByItemId[movement.itemId] = displayName to ((existing?.second ?: 0L) + usedKg)
    }

    return usageByItemId.entries
        .map { (itemId, pair) ->
            val totalKg = pair.second
            RawMaterialUsageToday(
                itemId = itemId,
                itemName = pair.first,
                totalUsedKg = totalKg,
                usedSacks = totalKg / safeSackWeight,
                remainingKg = totalKg % safeSackWeight,
            )
        }
        .sortedByDescending { it.totalUsedKg }
}
