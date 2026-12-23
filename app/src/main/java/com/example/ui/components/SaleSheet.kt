package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.RAW_TO_FINISHED_RATIO
import com.example.data.StockItem
import com.example.data.calculateFinishedStockKgExact
import com.example.data.calculateFinishedStockKgLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaleFormSheet(
    finishedItems: List<StockItem>,
    totalRawKg: Long,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onGoToProduction: () -> Unit,
    onConfirm: (item: StockItem, quantity: Long, unitPrice: Long, note: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedItem by remember(finishedItems) {
        mutableStateOf(finishedItems.firstOrNull())
    }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var quantityText by remember { mutableStateOf("1") }
    var unitPriceText by remember(selectedItem?.id) {
        mutableStateOf(selectedItem?.price?.toString() ?: "0")
    }
    var note by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val calculatedFinishedKg = calculateFinishedStockKgExact(totalRawKg)
    val maxSellableKg = calculateFinishedStockKgLong(totalRawKg)
    val parsedQty = quantityText.toLongOrNull() ?: 0L
    val parsedUnitPrice = unitPriceText.toLongOrNull() ?: 0L
    val computedTotal = runCatching { Math.multiplyExact(parsedQty, parsedUnitPrice) }.getOrNull()
    val rawUsedPreviewKg = parsedQty * RAW_TO_FINISHED_RATIO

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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Input Penjualan",
                    style = MaterialTheme.typography.titleLarge,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Tutup input penjualan")
                }
            }

            if (finishedItems.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Belum ada bahan jadi yang tersedia untuk dijual. Tambahkan produk di menu Bahan Jadi terlebih dahulu.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = onGoToProduction,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sale_go_to_production_button"),
                        ) {
                            Icon(Icons.Filled.Factory, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Buka Menu Bahan Jadi")
                        }
                    }
                }
            } else {
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = !dropdownExpanded },
                ) {
                    OutlinedTextField(
                        value = selectedItem?.let {
                            "${it.name} (${formatRupiah(it.price)})"
                        }.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Bahan Jadi yang Dijual *") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                            .testTag("sale_item_dropdown"),
                    )

                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                    ) {
                        finishedItems.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = formatRupiah(item.price),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                },
                                onClick = {
                                    selectedItem = item
                                    unitPriceText = item.price.toString()
                                    dropdownExpanded = false
                                    validationError = null
                                },
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Stok Bahan Jadi (${formatCompactNumber(totalRawKg)} kg bahan baku)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatKgDecimal(calculatedFinishedKg),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (maxSellableKg > 0L) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        )
                    }
                }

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
                        label = { Text("Jumlah (kg) *") },
                        suffix = { Text("kg") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("sale_quantity_input"),
                    )

                    OutlinedTextField(
                        value = unitPriceText,
                        onValueChange = { input ->
                            unitPriceText = input.filter { it.isDigit() }
                            validationError = null
                        },
                        label = { Text("Harga / kg") },
                        prefix = { Text("Rp ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("sale_unit_price_input"),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Total Penjualan",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = if (computedTotal != null) formatRupiah(computedTotal) else "Melebihi batas",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        if (parsedQty > 0L) {
                            Text(
                                text = "Mengambil ${formatKgDecimal(rawUsedPreviewKg)} dari bahan baku",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = {
                        if (it.length <= 250) note = it
                        validationError = null
                    },
                    label = { Text("Pembeli / Catatan (opsional)") },
                    placeholder = { Text("Contoh: Pak Budi / Tunai") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sale_note_input"),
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
                        val target = selectedItem
                        val qty = quantityText.toLongOrNull()
                        val price = unitPriceText.ifBlank { "0" }.toLongOrNull()
                        val total = if (qty != null && price != null) {
                            runCatching { Math.multiplyExact(qty, price) }.getOrNull()
                        } else {
                            null
                        }

                        validationError = when {
                            target == null -> "Pilih bahan jadi yang dijual."
                            qty == null || qty !in 1L..10_000_000L -> "Jumlah terjual harus 1 – 10.000.000 kg."
                            maxSellableKg <= 0L -> "Stok bahan baku habis (0 kg bahan jadi tersedia)."
                            qty > maxSellableKg -> "Stok bahan jadi tidak mencukupi (tersedia ${formatKgDecimal(calculatedFinishedKg)})."
                            price == null || price !in 0L..100_000_000_000L -> "Harga satuan tidak valid."
                            total == null -> "Total penjualan melebihi batas maksimum."
                            else -> null
                        }

                        if (validationError == null && target != null && qty != null && price != null) {
                            onConfirm(target, qty, price, note.trim())
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_sale_button"),
                ) {
                    Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isSaving) "Menyimpan..." else "Simpan Penjualan",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
