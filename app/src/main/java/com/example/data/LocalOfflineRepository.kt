package com.example.data

import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Date
import java.util.UUID

class LocalOfflineRepository(
    private val dao: LocalInventoryDao,
) : InventoryStore {

    override fun observeItems(userId: String): Flow<List<StockItem>> =
        dao.observeItems().map { entities ->
            entities.map { it.toStockItem() }
        }

    override fun observeMovements(userId: String): Flow<List<StockMovement>> =
        dao.observeMovements().map { entities ->
            entities.map { it.toStockMovement() }
        }

    override fun observeSales(userId: String): Flow<List<SaleRecord>> =
        dao.observeSales().map { entities ->
            entities.map { it.toSaleRecord() }
        }

    override suspend fun createItem(
        userId: String,
        name: String,
        sku: String,
        quantity: Long,
        extraKg: Long,
        minStock: Long,
        price: Long,
        notes: String,
    ): Result<Unit> = try {
        val cleanName = name.trim()
        val cleanSku = sku.trim()
        val cleanNotes = notes.trim()

        require(cleanName.length in 1..100) { "Nama barang wajib 1–100 karakter." }
        require(cleanSku.length <= 40) { "SKU maksimal 40 karakter." }
        require(quantity in 0L..10_000_000L) { "Jumlah stok harus antara 0 dan 10.000.000." }
        require(extraKg in 0L..10_000_000L) { "Penambahan stok kg harus antara 0 dan 10.000.000." }
        require(minStock in 0L..1_000_000L) { "Batas minimum stok harus antara 0 dan 1.000.000." }
        require(price in 0L..100_000_000_000L) { "Harga tidak valid." }
        require(cleanNotes.length <= 300) { "Catatan maksimal 300 karakter." }

        val now = System.currentTimeMillis()
        val itemId = newValidId()
        val entity = LocalStockItemEntity(
            id = itemId,
            name = cleanName,
            sku = cleanSku,
            quantity = quantity,
            extraKg = extraKg,
            minStock = minStock,
            price = price,
            notes = cleanNotes,
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        val initialMovement = if (quantity > 0L) {
            val noteText = if (extraKg > 0L) {
                "Stok awal barang baru (+$extraKg kg)"
            } else {
                "Stok awal barang baru"
            }
            LocalStockMovementEntity(
                id = newValidId(),
                itemId = itemId,
                itemName = cleanName,
                type = MovementType.IN.name,
                delta = quantity,
                previousQty = 0L,
                newQty = quantity,
                note = noteText,
                createdAtMillis = now,
            )
        } else {
            null
        }
        dao.createItemWithMovement(entity, initialMovement)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun updateItemDetails(
        userId: String,
        itemId: String,
        name: String,
        sku: String,
        minStock: Long,
        price: Long,
        notes: String,
    ): Result<Unit> = try {
        require(itemId.isNotBlank()) { "ID barang tidak boleh kosong." }
        val cleanName = name.trim()
        val cleanSku = sku.trim()
        val cleanNotes = notes.trim()

        require(cleanName.length in 1..100) { "Nama barang wajib 1–100 karakter." }
        require(cleanSku.length <= 40) { "SKU maksimal 40 karakter." }
        require(minStock in 0L..1_000_000L) { "Batas minimum stok harus antara 0 dan 1.000.000." }
        require(price in 0L..100_000_000_000L) { "Harga tidak valid." }
        require(cleanNotes.length <= 300) { "Catatan maksimal 300 karakter." }

        val existing = dao.getItemById(itemId)
            ?: throw IllegalStateException("Barang tidak ditemukan.")
        dao.updateItem(
            existing.copy(
                name = cleanName,
                sku = cleanSku,
                minStock = minStock,
                price = price,
                notes = cleanNotes,
                updatedAtMillis = System.currentTimeMillis(),
            )
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun adjustStock(
        userId: String,
        item: StockItem,
        type: MovementType,
        delta: Long,
        note: String,
    ): Result<Unit> = try {
        require(item.id.isNotBlank()) { "ID barang tidak valid." }
        require(delta != 0L) { "Perubahan stok tidak boleh nol." }
        require(delta in -10_000_000L..10_000_000L) { "Jumlah perubahan di luar batas." }

        val existing = dao.getItemById(item.id)
            ?: throw IllegalStateException("Barang tidak ditemukan.")
        val previousQty = existing.quantity
        val newQty = previousQty + delta
        require(newQty in 0L..10_000_000L) {
            if (newQty < 0L) "Stok tidak mencukupi (stok saat ini $previousQty)." else "Total stok melebihi batas."
        }

        val cleanNote = note.trim()
        require(cleanNote.length <= 250) { "Catatan mutasi maksimal 250 karakter." }
        val now = System.currentTimeMillis()
        val movement = LocalStockMovementEntity(
            id = newValidId(),
            itemId = existing.id,
            itemName = existing.name.trim().ifBlank { "Barang" }.take(100),
            type = type.name,
            delta = delta,
            previousQty = previousQty,
            newQty = newQty,
            note = cleanNote,
            createdAtMillis = now,
        )
        dao.adjustStockWithMovement(
            itemId = existing.id,
            newQty = newQty,
            updatedAtMillis = now,
            movement = movement,
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun produceFinishedGoods(
        userId: String,
        rawItem: StockItem,
        rawUsedKg: Long,
        finishedAddedKg: Long,
        sackWeightKg: Int,
        targetExistingItem: StockItem?,
        newTargetName: String,
        newTargetSku: String,
        newTargetMinStock: Long,
        newTargetPrice: Long,
    ): Result<Unit> = try {
        require(rawItem.id.isNotBlank()) { "ID bahan baku tidak valid." }
        val safeSackWeight = sackWeightKg.coerceAtLeast(1).toLong()
        require(rawUsedKg > 0L && finishedAddedKg > 0L) {
            "Jumlah bahan jadi dan bahan baku harus lebih dari 0 kg."
        }

        val existingRaw = dao.getItemById(rawItem.id)
            ?: throw IllegalStateException("Bahan baku tidak ditemukan.")
        val rawTotalKg = existingRaw.quantity * safeSackWeight + existingRaw.extraKg
        require(rawUsedKg <= rawTotalKg) {
            "Stok ${existingRaw.name} tidak mencukupi (tersedia $rawTotalKg kg)."
        }

        val remainingRawKg = rawTotalKg - rawUsedKg
        val newRawSak = remainingRawKg / safeSackWeight
        val newRawExtraKg = remainingRawKg % safeSackWeight
        val now = System.currentTimeMillis()
        val safeRawName = existingRaw.name.trim().ifBlank { "Bahan Baku" }.take(100)

        val rawDelta = newRawSak - existingRaw.quantity
        val rawMovement = if (rawDelta != 0L) {
            LocalStockMovementEntity(
                id = newValidId(),
                itemId = existingRaw.id,
                itemName = safeRawName,
                type = MovementType.OUT.name,
                delta = rawDelta,
                previousQty = existingRaw.quantity,
                newQty = newRawSak,
                note = "Diolah jadi bahan jadi (-$rawUsedKg kg)".take(250),
                createdAtMillis = now,
            )
        } else {
            null
        }

        if (targetExistingItem != null) {
            require(targetExistingItem.id != existingRaw.id) {
                "Bahan jadi tujuan harus berbeda dengan bahan baku."
            }
            val existingTarget = dao.getItemById(targetExistingItem.id)
                ?: throw IllegalStateException("Barang jadi tujuan tidak ditemukan.")
            val currentTargetKg = existingTarget.quantity * safeSackWeight + existingTarget.extraKg
            val newTargetTotalKg = currentTargetKg + finishedAddedKg
            val newTargetSak = newTargetTotalKg / safeSackWeight
            val newTargetExtraKg = newTargetTotalKg % safeSackWeight
            val targetDelta = newTargetSak - existingTarget.quantity
            val targetMovement = if (targetDelta != 0L) {
                LocalStockMovementEntity(
                    id = newValidId(),
                    itemId = existingTarget.id,
                    itemName = existingTarget.name.trim().ifBlank { "Bahan Jadi" }.take(100),
                    type = MovementType.IN.name,
                    delta = targetDelta,
                    previousQty = existingTarget.quantity,
                    newQty = newTargetSak,
                    note = "Produksi dari $safeRawName (+$finishedAddedKg kg)".take(250),
                    createdAtMillis = now,
                )
            } else {
                null
            }

            dao.executeProductionTransaction(
                rawItemId = existingRaw.id,
                newRawSak = newRawSak,
                newRawExtraKg = newRawExtraKg,
                rawMovement = rawMovement,
                targetExistingItemId = existingTarget.id,
                newTargetSak = newTargetSak,
                newTargetExtraKg = newTargetExtraKg,
                newTargetEntity = null,
                targetMovement = targetMovement,
                updatedAtMillis = now,
            )
        } else {
            val cleanName = newTargetName.trim()
            val cleanSku = newTargetSku.trim()
            require(cleanName.length in 1..100) { "Nama bahan jadi wajib 1–100 karakter." }
            require(cleanSku.length <= 40) { "SKU maksimal 40 karakter." }
            require(newTargetMinStock in 0L..1_000_000L) { "Batas minimum stok tidak valid." }
            require(newTargetPrice in 0L..100_000_000_000L) { "Harga tidak valid." }

            val newTargetSak = finishedAddedKg / safeSackWeight
            val newTargetExtraKg = finishedAddedKg % safeSackWeight
            val newTargetId = newValidId()
            val newTargetEntity = LocalStockItemEntity(
                id = newTargetId,
                name = cleanName,
                sku = cleanSku,
                quantity = newTargetSak,
                extraKg = newTargetExtraKg,
                minStock = newTargetMinStock,
                price = newTargetPrice,
                notes = "Bahan jadi dari $safeRawName".take(300),
                createdAtMillis = now,
                updatedAtMillis = now,
            )
            val targetMovement = if (newTargetSak > 0L) {
                LocalStockMovementEntity(
                    id = newValidId(),
                    itemId = newTargetId,
                    itemName = cleanName,
                    type = MovementType.IN.name,
                    delta = newTargetSak,
                    previousQty = 0L,
                    newQty = newTargetSak,
                    note = "Produksi bahan jadi dari $safeRawName (+$finishedAddedKg kg)".take(250),
                    createdAtMillis = now,
                )
            } else {
                null
            }

            dao.executeProductionTransaction(
                rawItemId = existingRaw.id,
                newRawSak = newRawSak,
                newRawExtraKg = newRawExtraKg,
                rawMovement = rawMovement,
                targetExistingItemId = null,
                newTargetSak = newTargetSak,
                newTargetExtraKg = newTargetExtraKg,
                newTargetEntity = newTargetEntity,
                targetMovement = targetMovement,
                updatedAtMillis = now,
            )
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun recordSale(
        userId: String,
        item: StockItem,
        quantity: Long,
        unitPrice: Long,
        note: String,
        rawItems: List<StockItem>,
        sackWeightKg: Int,
    ): Result<Unit> = try {
        require(item.id.isNotBlank()) { "ID bahan jadi tidak valid." }
        require(quantity in 1L..10_000_000L) { "Jumlah penjualan harus 1 – 10.000.000 kg." }
        require(unitPrice in 0L..100_000_000_000L) { "Harga satuan tidak valid." }
        val totalPrice = Math.multiplyExact(quantity, unitPrice)
        val cleanNote = note.trim()
        require(cleanNote.length <= 250) { "Catatan penjualan maksimal 250 karakter." }

        val existing = dao.getItemById(item.id)
            ?: throw IllegalStateException("Bahan jadi tidak ditemukan.")
        val safeItemName = existing.name.trim().ifBlank { "Bahan Jadi" }.take(100)
        val safeSackWeight = sackWeightKg.coerceAtLeast(1).toLong()

        val freshRawEntities = dao.getAllItemsOnce()
            .filter { !it.notes.contains("Bahan jadi", ignoreCase = true) && it.id != existing.id }
            .filter { it.quantity * safeSackWeight + it.extraKg > 0L }
        val totalRawKg = freshRawEntities.sumOf { it.quantity * safeSackWeight + it.extraKg }
        val maxSellableKg = calculateFinishedStockKgLong(totalRawKg)
        require(totalRawKg > 0L && quantity <= maxSellableKg) {
            "Stok bahan jadi tidak mencukupi (tersedia $maxSellableKg kg dari $totalRawKg kg bahan baku)."
        }

        val now = System.currentTimeMillis()
        val saleEntity = LocalSaleEntity(
            id = newValidId(),
            itemId = existing.id,
            itemName = safeItemName,
            quantity = quantity,
            unitPrice = unitPrice,
            totalPrice = totalPrice,
            note = cleanNote,
            createdAtMillis = now,
        )

        var remainingToDeductKg = calculateRawNeededKgForSale(quantity, totalRawKg)
        val updatedRawEntities = mutableListOf<LocalStockItemEntity>()
        val movementEntities = mutableListOf<LocalStockMovementEntity>()

        for (rawEntity in freshRawEntities) {
            if (remainingToDeductKg <= 0L) break
            val currentKg = rawEntity.quantity * safeSackWeight + rawEntity.extraKg
            val takeKg = minOf(currentKg, remainingToDeductKg)
            val newTotalKg = currentKg - takeKg
            val newSak = newTotalKg / safeSackWeight
            val newExtraKg = newTotalKg % safeSackWeight
            remainingToDeductKg -= takeKg

            updatedRawEntities.add(
                rawEntity.copy(
                    quantity = newSak,
                    extraKg = newExtraKg,
                    updatedAtMillis = now,
                )
            )

            val rawDelta = newSak - rawEntity.quantity
            val safeRawName = rawEntity.name.trim().ifBlank { "Bahan Baku" }.take(100)
            val movNote = if (cleanNote.isNotBlank()) {
                "Penjualan $safeItemName ($quantity kg • $cleanNote) [-$takeKg kg bahan baku]".take(250)
            } else {
                "Penjualan $safeItemName ($quantity kg) [-$takeKg kg bahan baku]".take(250)
            }
            movementEntities.add(
                LocalStockMovementEntity(
                    id = newValidId(),
                    itemId = rawEntity.id,
                    itemName = safeRawName,
                    type = MovementType.OUT.name,
                    delta = rawDelta,
                    previousQty = rawEntity.quantity,
                    newQty = newSak,
                    note = movNote,
                    createdAtMillis = now,
                )
            )
        }

        dao.recordSaleWithRawDeductions(
            sale = saleEntity,
            updatedRawItems = updatedRawEntities,
            movements = movementEntities,
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteItem(userId: String, itemId: String): Result<Unit> = try {
        require(itemId.isNotBlank()) { "ID barang tidak valid." }
        dao.deleteItemById(itemId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteMovement(userId: String, movementId: String): Result<Unit> = try {
        require(movementId.isNotBlank()) { "ID mutasi tidak valid." }
        dao.deleteMovementById(movementId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteSale(userId: String, saleId: String): Result<Unit> = try {
        require(saleId.isNotBlank()) { "ID penjualan tidak valid." }
        dao.deleteSaleById(saleId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun newValidId(): String = UUID.randomUUID().toString().replace("-", "")

    private fun LocalStockItemEntity.toStockItem(): StockItem = StockItem(
        id = id,
        userId = OFFLINE_USER_ID,
        name = name,
        sku = sku,
        quantity = quantity,
        extraKg = extraKg,
        minStock = minStock,
        price = price,
        notes = notes,
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis)),
    )

    private fun LocalStockMovementEntity.toStockMovement(): StockMovement = StockMovement(
        id = id,
        userId = OFFLINE_USER_ID,
        itemId = itemId,
        itemName = itemName,
        type = type,
        delta = delta,
        previousQty = previousQty,
        newQty = newQty,
        note = note,
        createdAt = Timestamp(Date(createdAtMillis)),
    )

    private fun LocalSaleEntity.toSaleRecord(): SaleRecord = SaleRecord(
        id = id,
        userId = OFFLINE_USER_ID,
        itemId = itemId,
        itemName = itemName,
        quantity = quantity,
        unitPrice = unitPrice,
        totalPrice = totalPrice,
        note = note,
        createdAt = Timestamp(Date(createdAtMillis)),
    )

    companion object {
        const val OFFLINE_USER_ID = "local_offline"
    }
}
