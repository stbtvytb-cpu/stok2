package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.MovementType
import com.example.data.StockHealthStatus
import com.example.data.StockItem
import com.example.data.calculateFinishedStockKgExact
import com.example.data.calculateFinishedStockKgLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemFormSheet(
    existingItem: StockItem?,
    isSaving: Boolean,
    defaultMinStock: Long = 5L,
    useSackUnit: Boolean = false,
    sackWeightKg: Int = 25,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        sku: String,
        quantity: Long,
        extraKg: Long,
        minStock: Long,
        price: Long,
        notes: String,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = existingItem != null

    var name by remember(existingItem) { mutableStateOf(existingItem?.name ?: "") }
    var sku by remember(existingItem) { mutableStateOf(existingItem?.sku ?: "") }
    var quantityText by remember(existingItem) {
        mutableStateOf(existingItem?.quantity?.toString() ?: "10")
    }
    var extraKgText by remember(existingItem) {
        mutableStateOf(existingItem?.extraKg?.toString() ?: "0")
    }
    var minStockText by remember(existingItem, defaultMinStock) {
        mutableStateOf(existingItem?.minStock?.toString() ?: defaultMinStock.toString())
    }
    var priceText by remember(existingItem) {
        mutableStateOf(existingItem?.price?.toString() ?: "0")
    }
    var notes by remember(existingItem) { mutableStateOf(existingItem?.notes ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isEdit) "Edit Detail Barang" else "Tambah Barang Baru",
                    style = MaterialTheme.typography.titleLarge,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Tutup formulir")
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    if (it.length <= 100) name = it
                    validationError = null
                },
                label = { Text("Nama Barang *") },
                placeholder = { Text("Contoh: Kopi Arabika 1kg") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_name_input"),
            )

            OutlinedTextField(
                value = sku,
                onValueChange = {
                    if (it.length <= 40) sku = it
                    validationError = null
                },
                label = { Text("Kode SKU") },
                placeholder = { Text("SKU-001") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_sku_input"),
            )

            if (!isEdit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { input ->
                            quantityText = input.filter { it.isDigit() }
                            validationError = null
                        },
                        label = { Text("Stok (Sak) *") },
                        suffix = { Text("sak") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("item_quantity_input"),
                    )

                    OutlinedTextField(
                        value = extraKgText,
                        onValueChange = { input ->
                            extraKgText = input.filter { it.isDigit() }
                            validationError = null
                        },
                        label = { Text("Tambah Stok (Kg)") },
                        prefix = { Text("+ ") },
                        suffix = { Text("kg") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("item_quantity_kg_input"),
                    )
                }

                val parsedSak = quantityText.toLongOrNull() ?: 0L
                val parsedExtraKg = extraKgText.toLongOrNull() ?: 0L
                val totalWeightText = formatTotalWeightKg(parsedSak, sackWeightKg, parsedExtraKg)
                val summaryLine = if (parsedExtraKg > 0L) {
                    "Total stok: $parsedSak sak + $parsedExtraKg kg = $totalWeightText (1 sak = $sackWeightKg kg)"
                } else {
                    "Total stok: $parsedSak sak = $totalWeightText (1 sak = $sackWeightKg kg)"
                }
                Text(
                    text = summaryLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            OutlinedTextField(
                value = minStockText,
                onValueChange = { input ->
                    minStockText = input.filter { it.isDigit() }
                    validationError = null
                },
                label = { Text(if (useSackUnit) "Batas Minimum (sak) *" else "Batas Minimum *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_min_stock_input"),
            )

            if (isEdit && (useSackUnit || existingItem!!.extraKg > 0L)) {
                Text(
                    text = "Stok saat ini: ${formatStockDisplay(existingItem!!.quantity, existingItem.extraKg, useSackUnit)} (${formatTotalWeightKg(existingItem.quantity, sackWeightKg, existingItem.extraKg)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            OutlinedTextField(
                value = priceText,
                onValueChange = { input ->
                    priceText = input.filter { it.isDigit() }
                    validationError = null
                },
                label = { Text("Harga (Rp)") },
                prefix = { Text("Rp ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_price_input"),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = {
                    if (it.length <= 300) notes = it
                    validationError = null
                },
                label = { Text("Catatan") },
                placeholder = { Text("Lokasi rak, supplier, atau info tambahan") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_notes_input"),
            )

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Button(
                onClick = {
                    val cleanName = name.trim()
                    val qty = if (isEdit) existingItem!!.quantity else quantityText.ifBlank { "0" }.toLongOrNull()
                    val extraKg = if (isEdit) existingItem!!.extraKg else extraKgText.ifBlank { "0" }.toLongOrNull()
                    val min = minStockText.toLongOrNull()
                    val price = priceText.ifBlank { "0" }.toLongOrNull()

                    validationError = when {
                        cleanName.isEmpty() -> "Nama barang wajib diisi."
                        qty == null || qty !in 0L..10_000_000L -> "Jumlah stok sak harus 0 – 10.000.000."
                        extraKg == null || extraKg !in 0L..10_000_000L -> "Penambahan stok kg harus 0 – 10.000.000."
                        min == null || min !in 0L..1_000_000L -> "Batas minimum harus 0 – 1.000.000."
                        price == null || price !in 0L..100_000_000_000L -> "Harga tidak valid."
                        else -> null
                    }
                    if (validationError == null) {
                        onSave(
                            cleanName,
                            sku.trim(),
                            qty!!,
                            extraKg!!,
                            min!!,
                            price!!,
                            notes.trim(),
                        )
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_item_button"),
            ) {
                Text(
                    text = when {
                        isSaving -> "Menyimpan..."
                        isEdit -> "Simpan Perubahan"
                        else -> "Tambahkan ke Inventaris"
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockAdjustDialog(
    item: StockItem,
    initialType: MovementType,
    isSaving: Boolean,
    useSackUnit: Boolean = false,
    sackWeightKg: Int = 25,
    onDismiss: () -> Unit,
    onConfirm: (type: MovementType, delta: Long, note: String) -> Unit,
) {
    var selectedType by remember(item.id, initialType) { mutableStateOf(initialType) }
    var amountText by remember(item.id, initialType) {
        mutableStateOf(if (initialType == MovementType.ADJUST) item.quantity.toString() else "1")
    }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedAmount = amountText.toLongOrNull() ?: 0L
    val computedDelta = when (selectedType) {
        MovementType.IN -> parsedAmount
        MovementType.OUT -> -parsedAmount
        MovementType.ADJUST -> parsedAmount - item.quantity
    }
    val projectedQty = item.quantity + computedDelta

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Atur Stok Barang",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MovementType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = {
                                selectedType = type
                                errorMsg = null
                                amountText = if (type == MovementType.ADJUST) {
                                    item.quantity.toString()
                                } else {
                                    "1"
                                }
                            },
                            label = { Text(type.label) },
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        amountText = input.filter { it.isDigit() }
                        errorMsg = null
                    },
                    label = {
                        val unitSuffix = if (useSackUnit) " (sak)" else ""
                        Text(
                            when (selectedType) {
                                MovementType.IN -> "Jumlah Masuk$unitSuffix"
                                MovementType.OUT -> "Jumlah Keluar$unitSuffix"
                                MovementType.ADJUST -> "Stok Akhir Baru$unitSuffix"
                            }
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("adjust_amount_input"),
                )

                if (selectedType != MovementType.ADJUST) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1L, 5L, 10L, 25L).forEach { quick ->
                            FilterChip(
                                selected = parsedAmount == quick,
                                onClick = {
                                    amountText = quick.toString()
                                    errorMsg = null
                                },
                                label = {
                                    Text(if (selectedType == MovementType.IN) "+$quick" else "-$quick")
                                },
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (projectedQty < 0) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (useSackUnit) {
                                "Saat ini: ${item.quantity} sak"
                            } else {
                                "Stok saat ini: ${item.quantity}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = if (useSackUnit) {
                                "→ $projectedQty sak (${formatTotalWeightKg(projectedQty.coerceAtLeast(0L), sackWeightKg)})"
                            } else {
                                "→ $projectedQty"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (projectedQty < 0) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 250) note = it },
                    label = { Text("Keterangan (opsional)") },
                    placeholder = {
                        Text(
                            when (selectedType) {
                                MovementType.IN -> "Contoh: Restok dari supplier"
                                MovementType.OUT -> "Contoh: Terjual / pengiriman"
                                MovementType.ADJUST -> "Contoh: Hasil stok opname"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toLongOrNull()
                    errorMsg = when {
                        amount == null -> "Masukkan jumlah yang valid."
                        selectedType != MovementType.ADJUST && amount <= 0L ->
                            "Jumlah harus lebih dari 0."
                        computedDelta == 0L ->
                            "Stok tidak mengalami perubahan."
                        projectedQty < 0L ->
                            "Stok tidak mencukupi (tersedia ${item.quantity})."
                        projectedQty > 10_000_000L ->
                            "Total stok melebihi batas maksimum."
                        else -> null
                    }
                    if (errorMsg == null) {
                        val defaultNote = when (selectedType) {
                            MovementType.IN -> "Penambahan stok"
                            MovementType.OUT -> "Pengurangan stok"
                            MovementType.ADJUST -> "Penyesuaian stok opname"
                        }
                        onConfirm(selectedType, computedDelta, note.trim().ifBlank { defaultNote })
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("confirm_adjust_button"),
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailSheet(
    item: StockItem,
    totalRawKg: Long = 0L,
    confirmBeforeDelete: Boolean = true,
    useSackUnit: Boolean = false,
    sackWeightKg: Int = 25,
    onDismiss: () -> Unit,
    onAdjustStock: (MovementType) -> Unit,
    onEditDetails: () -> Unit,
    onDeleteItem: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val calculatedFinishedKgExact = calculateFinishedStockKgExact(totalRawKg)
    val calculatedFinishedKgLong = calculateFinishedStockKgLong(totalRawKg)
    val effectiveStatus = item.effectiveStockStatus(calculatedFinishedKgLong)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (item.sku.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = item.sku,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Tutup detail")
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Stok Tersedia",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (item.isFinishedGood) {
                                Text(
                                    text = formatKgDecimal(calculatedFinishedKgExact),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Mengikuti bahan baku (${formatCompactNumber(totalRawKg)} kg • rasio 0,8:1)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else {
                                Text(
                                    text = formatStockDisplay(item.quantity, item.extraKg, useSackUnit),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (useSackUnit || item.extraKg > 0L) {
                                    Text(
                                        text = "Total berat: ${formatTotalWeightKg(item.quantity, sackWeightKg, item.extraKg)} ($sackWeightKg kg/sak)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        StockStatusBadge(status = effectiveStatus)
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        DetailMetric("Harga", formatRupiah(item.price))
                        DetailMetric(
                            "Total Nilai",
                            formatRupiah(
                                if (item.isFinishedGood) calculatedFinishedKgLong * item.price
                                else item.totalValue
                            ),
                        )
                        DetailMetric(
                            "Batas Min",
                            when {
                                item.isFinishedGood -> "${item.minStock} kg"
                                useSackUnit -> "${item.minStock} sak"
                                else -> item.minStock.toString()
                            },
                        )
                    }
                }
            }

            if (item.notes.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Catatan",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = item.notes,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (!item.isFinishedGood) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onAdjustStock(MovementType.IN) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_stock_in_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Masuk")
                    }

                    Button(
                        onClick = { onAdjustStock(MovementType.OUT) },
                        enabled = item.quantity > 0L,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_stock_out_button"),
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Keluar")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!item.isFinishedGood) {
                    OutlinedButton(
                        onClick = { onAdjustStock(MovementType.ADJUST) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Opname")
                    }
                }

                OutlinedButton(
                    onClick = onEditDetails,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("detail_edit_button"),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit")
                }
            }

            TextButton(
                onClick = {
                    if (confirmBeforeDelete) {
                        showDeleteConfirm = true
                    } else {
                        onDeleteItem()
                    }
                },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("detail_delete_button"),
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Hapus Barang dari Inventaris")
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Barang?") },
            text = {
                Text("Barang \"${item.name}\" akan dihapus permanen dari katalog stok Anda.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteItem()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Batal")
                }
            },
        )
    }
}

@Composable
private fun DetailMetric(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun StockStatusBadge(status: StockHealthStatus) {
    val (label, containerColor, contentColor) = when (status) {
        StockHealthStatus.HEALTHY -> Triple(
            "Stok Aman",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        StockHealthStatus.LOW_STOCK -> Triple(
            "Stok Menipis",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        StockHealthStatus.OUT_OF_STOCK -> Triple(
            "Stok Habis",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}
