package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MovementType
import com.example.data.RawMaterialUsageToday
import com.example.data.StockHealthStatus
import com.example.data.StockItem
import com.example.data.StockMovement
import com.example.data.UiState
import com.example.data.calculateFinishedStockKgExact
import com.example.data.calculateFinishedStockKgLong
import com.example.data.calculateRawMaterialUsageToday
import com.example.data.calculateRawTotalKg
import com.example.data.extractMovementUsedKg
import com.example.ui.InventorySummary
import com.example.ui.components.StockStatusBadge
import com.example.ui.components.formatCompactNumber
import com.example.ui.components.formatKgDecimal
import com.example.ui.components.formatRupiah
import com.example.ui.components.formatStockDisplay
import com.example.ui.components.formatStockHeaderTitle
import com.example.ui.components.formatTimestamp
import com.example.ui.components.formatTotalWeightKg

@Composable
fun DashboardScreen(
    userName: String,
    itemsState: UiState<List<StockItem>>,
    movementsState: UiState<List<StockMovement>>,
    summary: InventorySummary,
    onAddNewItem: () -> Unit,
    onOpenCatalogLowStock: () -> Unit,
    onOpenHistory: () -> Unit,
    onQuickRestock: (StockItem) -> Unit,
    onOpenItemDetail: (StockItem) -> Unit,
    showLowStockAlerts: Boolean = true,
    useSackUnit: Boolean = false,
    sackWeightKg: Int = 25,
    modifier: Modifier = Modifier,
) {
    when (itemsState) {
        is UiState.Loading -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = itemsState.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        }
        is UiState.Success -> {
            val allItems = itemsState.data
            val rawItems = allItems.filter { !it.isFinishedGood }
            val totalRawKg = calculateRawTotalKg(allItems, sackWeightKg)
            val calculatedFinishedKgExact = calculateFinishedStockKgExact(totalRawKg)
            val calculatedFinishedKgLong = calculateFinishedStockKgLong(totalRawKg)
            val lowStockItems = allItems
                .filter { it.effectiveStockStatus(calculatedFinishedKgLong) != StockHealthStatus.HEALTHY }
                .sortedBy { if (it.isFinishedGood) calculatedFinishedKgLong else it.quantity }
            val allMovements = (movementsState as? UiState.Success)?.data.orEmpty()
            val todayRawUsage = calculateRawMaterialUsageToday(
                items = allItems,
                movements = allMovements,
                sackWeightKg = sackWeightKg,
            )
            val recentMovements = allMovements.take(3)

            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    WelcomeSummaryBanner(
                        userName = userName,
                        items = if (rawItems.isNotEmpty()) rawItems else allItems,
                        summary = summary,
                        sackWeightKg = sackWeightKg,
                    )
                }

                item {
                    QuickSummaryStrip(
                        summary = summary,
                        onLowStockClick = onOpenCatalogLowStock,
                    )
                }

                item {
                    TodayRawUsageCard(
                        usageList = todayRawUsage,
                        rawItems = rawItems,
                        sackWeightKg = sackWeightKg,
                    )
                }

                if (allItems.isEmpty()) {
                    item {
                        EmptyInventoryHeroCard(onAddNewItem = onAddNewItem)
                    }
                } else {
                    if (showLowStockAlerts && lowStockItems.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Perlu Segera Restok",
                                actionLabel = "Lihat Semua",
                                onAction = onOpenCatalogLowStock,
                            )
                        }

                        items(lowStockItems.take(3), key = { it.id }) { item ->
                            LowStockAlertCard(
                                item = item,
                                useSackUnit = useSackUnit,
                                sackWeightKg = sackWeightKg,
                                calculatedFinishedKg = calculatedFinishedKgExact,
                                calculatedFinishedKgLong = calculatedFinishedKgLong,
                                onRestockClick = { onQuickRestock(item) },
                                onCardClick = { onOpenItemDetail(item) },
                            )
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Aktivitas Stok Terkini",
                            actionLabel = if (recentMovements.isNotEmpty()) "Riwayat" else null,
                            onAction = onOpenHistory,
                        )
                    }

                    if (recentMovements.isEmpty()) {
                        item {
                            Text(
                                text = "Belum ada catatan masuk atau keluar stok.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    } else {
                        items(recentMovements, key = { it.id }) { movement ->
                            MovementRowCard(
                                movement = movement,
                                useSackUnit = useSackUnit,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeSummaryBanner(
    userName: String,
    items: List<StockItem>,
    summary: InventorySummary,
    sackWeightKg: Int,
) {
    val firstName = userName.trim().substringBefore(" ").ifBlank { "Pemilik Toko" }
    val alertCount = summary.lowStockCount + summary.outOfStockCount
    val sakLabel = "${formatCompactNumber(summary.totalUnits)} sak"
    val extraKgLabel = if (summary.totalExtraKg > 0L) {
        " + ${formatCompactNumber(summary.totalExtraKg)} kg"
    } else {
        ""
    }
    val totalWeightText = formatTotalWeightKg(summary.totalUnits, sackWeightKg, summary.totalExtraKg)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.84f),
                    )
                )
            )
            .padding(20.dp)
            .testTag("dashboard_stock_header_card"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Halo, $firstName",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Scale,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "1 sak = $sackWeightKg kg",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = formatStockHeaderTitle(items),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "$sakLabel$extraKgLabel",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                Text(
                    text = "Total Berat: $totalWeightText",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.94f),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Nilai Aset: ${formatRupiah(summary.totalValue)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                )
                Text(
                    text = if (alertCount > 0) {
                        "$alertCount perlu restok"
                    } else {
                        "${summary.totalProducts} jenis barang"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                )
            }
        }
    }
}

@Composable
private fun QuickSummaryStrip(
    summary: InventorySummary,
    onLowStockClick: () -> Unit,
) {
    val alertTotal = summary.lowStockCount + summary.outOfStockCount
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_quick_summary"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactStatCell(
                label = "Jenis Barang",
                value = formatCompactNumber(summary.totalProducts.toLong()),
                valueColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            VerticalDivider(
                modifier = Modifier.height(28.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            CompactStatCell(
                label = "Menipis",
                value = alertTotal.toString(),
                valueColor = if (alertTotal > 0) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                onClick = onLowStockClick,
                modifier = Modifier.weight(1f),
            )
            VerticalDivider(
                modifier = Modifier.height(28.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            CompactStatCell(
                label = "Habis",
                value = summary.outOfStockCount.toString(),
                valueColor = if (summary.outOfStockCount > 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                onClick = onLowStockClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CompactStatCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TodayRawUsageCard(
    usageList: List<RawMaterialUsageToday>,
    rawItems: List<StockItem>,
    sackWeightKg: Int,
) {
    val safeSackWeight = sackWeightKg.coerceAtLeast(1).toLong()
    val totalAllUsedKg = usageList.sumOf { it.totalUsedKg }
    val totalAllSacks = totalAllUsedKg / safeSackWeight
    val totalAllRemainingKg = totalAllUsedKg % safeSackWeight

    val displayRows = if (usageList.isNotEmpty()) {
        usageList
    } else {
        rawItems.map { item ->
            RawMaterialUsageToday(
                itemId = item.id,
                itemName = item.name,
                totalUsedKg = 0L,
                usedSacks = 0L,
                remainingKg = 0L,
            )
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_today_usage_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.14f),
                        modifier = Modifier.size(28.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Scale,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Text(
                        text = "Bahan Baku Terpakai Hari Ini",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Text(
                    text = "1 sak = $sackWeightKg kg",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.10f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_today_total_weight_box"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Total Berat Terpakai",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                        )
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = formatCompactNumber(totalAllUsedKg),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.alignByBaseline(),
                            )
                            Text(
                                text = "kg",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.88f),
                                modifier = Modifier.alignByBaseline(),
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.12f),
                    ) {
                        Text(
                            text = when {
                                totalAllUsedKg <= 0L -> "0 sak"
                                totalAllSacks > 0L && totalAllRemainingKg > 0L ->
                                    "${formatCompactNumber(totalAllSacks)} sak + ${formatCompactNumber(totalAllRemainingKg)} kg"
                                totalAllSacks > 0L -> "${formatCompactNumber(totalAllSacks)} sak"
                                else -> "0 sak + ${formatCompactNumber(totalAllRemainingKg)} kg"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            if (displayRows.isEmpty()) {
                Text(
                    text = "Belum ada bahan baku yang tercatat hari ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                )
            } else {
                displayRows.forEachIndexed { index, usage ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.18f),
                        )
                    }
                    val kgDisplay = if (usage.usedSacks > 0L && usage.remainingKg > 0L) {
                        usage.remainingKg
                    } else {
                        usage.totalUsedKg
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = usage.itemName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (usage.totalUsedKg > 0L) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Total ${formatCompactNumber(usage.totalUsedKg)} kg",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = formatCompactNumber(usage.usedSacks),
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.alignByBaseline(),
                                )
                                Text(
                                    text = "sak",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                    modifier = Modifier.alignByBaseline(),
                                )
                            }

                            Text(
                                text = "•",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier.padding(bottom = 4.dp),
                            )

                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = formatCompactNumber(kgDisplay),
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.alignByBaseline(),
                                )
                                Text(
                                    text = "kg",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                    modifier = Modifier.alignByBaseline(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LowStockAlertCard(
    item: StockItem,
    useSackUnit: Boolean,
    sackWeightKg: Int,
    calculatedFinishedKg: Double,
    calculatedFinishedKgLong: Long,
    onRestockClick: () -> Unit,
    onCardClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCardClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StockStatusBadge(status = item.effectiveStockStatus(calculatedFinishedKgLong))
                    Text(
                        text = when {
                            item.isFinishedGood -> "${formatKgDecimal(calculatedFinishedKg)} / Min ${item.minStock} kg"
                            useSackUnit -> "${formatStockDisplay(item.quantity, item.extraKg, true)} (${formatTotalWeightKg(item.quantity, sackWeightKg, item.extraKg)}) / Min ${item.minStock}"
                            item.extraKg > 0L -> "Stok ${item.quantity} + ${item.extraKg} kg / Min ${item.minStock}"
                            else -> "Stok ${item.quantity} / Min ${item.minStock}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!item.isFinishedGood) {
                FilledTonalButton(
                    onClick = onRestockClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Restok")
                }
            }
        }
    }
}

@Composable
fun MovementRowCard(
    movement: StockMovement,
    useSackUnit: Boolean = false,
) {
    val (icon, tint, bgColor) = when (movement.typeEnum) {
        MovementType.IN -> Triple(
            Icons.Filled.ArrowDownward,
            MaterialTheme.colorScheme.onTertiaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer,
        )
        MovementType.OUT -> Triple(
            Icons.Filled.ArrowUpward,
            MaterialTheme.colorScheme.onSecondaryContainer,
            MaterialTheme.colorScheme.secondaryContainer,
        )
        MovementType.ADJUST -> Triple(
            Icons.Filled.Tune,
            MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.primaryContainer,
        )
    }
    val usedKgFromNote = extractMovementUsedKg(movement)
    val deltaText = if (movement.delta > 0) "+${movement.delta}" else "${movement.delta}"
    val deltaDisplay = when {
        movement.delta == 0L && usedKgFromNote != null -> "-$usedKgFromNote kg"
        useSackUnit -> "$deltaText sak"
        else -> deltaText
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = bgColor,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = movement.typeEnum.label,
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = movement.itemName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = movement.note.ifBlank { movement.typeEnum.label },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatTimestamp(movement.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = deltaDisplay,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (movement.delta > 0) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                )
                Text(
                    text = "${movement.previousQty} → ${movement.newQty}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EmptyInventoryHeroCard(onAddNewItem: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_stock),
                contentDescription = "Ilustrasi gudang kosong",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(160.dp)
                    .clip(RoundedCornerShape(20.dp)),
            )
            Text(
                text = stringResource(R.string.empty_items_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.empty_items_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onAddNewItem,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_add_item_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Tambah Barang Pertama")
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
        )
        if (actionLabel != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel)
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

