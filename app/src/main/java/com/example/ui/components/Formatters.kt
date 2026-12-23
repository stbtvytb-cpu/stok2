package com.example.ui.components

import com.example.data.StockItem
import com.google.firebase.Timestamp
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private val indonesianLocale = Locale("id", "ID")

fun formatRupiah(amount: Long): String {
    val formatter = NumberFormat.getNumberInstance(indonesianLocale)
    return "Rp ${formatter.format(amount)}"
}

fun formatCompactNumber(value: Long): String {
    val formatter = NumberFormat.getNumberInstance(indonesianLocale)
    return formatter.format(value)
}

fun formatKgDecimal(kg: Double): String {
    val safeKg = kg.coerceAtLeast(0.0)
    if (abs(safeKg - safeKg.roundToLong()) < 1e-6) {
        return "${formatCompactNumber(safeKg.roundToLong())} kg"
    }
    val symbols = DecimalFormatSymbols(indonesianLocale)
    val formatter = DecimalFormat("#,##0.##", symbols)
    return "${formatter.format(safeKg)} kg"
}

fun formatTimestamp(timestamp: Timestamp?): String {
    val date = (timestamp ?: Timestamp.now()).toDate()
    val formatter = SimpleDateFormat("dd MMM yyyy, HH:mm", indonesianLocale)
    return formatter.format(date)
}

fun formatStockQuantity(quantity: Long, useSackUnit: Boolean): String {
    val num = formatCompactNumber(quantity)
    return if (useSackUnit) "$num sak" else num
}

fun formatStockDisplay(quantity: Long, extraKg: Long, useSackUnit: Boolean): String {
    val base = formatStockQuantity(quantity, useSackUnit)
    return if (extraKg > 0L) "$base + ${formatCompactNumber(extraKg)} kg" else base
}

fun formatTotalWeightKg(quantity: Long, sackWeightKg: Int, extraKg: Long = 0L): String {
    val totalKg = quantity * sackWeightKg.toLong() + extraKg
    return "${formatCompactNumber(totalKg)} kg"
}

fun formatStockHeaderTitle(items: List<StockItem>): String = when (items.size) {
    0 -> "Jumlah Stok Barang"
    1 -> "Jumlah Stok ${items.first().name}"
    2 -> "Jumlah Stok ${items[0].name} & ${items[1].name}"
    else -> "Jumlah Stok ${items[0].name}, ${items[1].name} (+${items.size - 2} lainnya)"
}
