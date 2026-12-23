package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface InventoryStore {
    fun observeItems(userId: String): Flow<List<StockItem>>

    fun observeMovements(userId: String): Flow<List<StockMovement>>

    fun observeSales(userId: String): Flow<List<SaleRecord>>

    fun observePendingWritesCount(): Flow<Int> = flowOf(0)

    suspend fun createItem(
        userId: String,
        name: String,
        sku: String,
        quantity: Long,
        extraKg: Long = 0L,
        minStock: Long,
        price: Long,
        notes: String,
    ): Result<Unit>

    suspend fun updateItemDetails(
        userId: String,
        itemId: String,
        name: String,
        sku: String,
        minStock: Long,
        price: Long,
        notes: String,
    ): Result<Unit>

    suspend fun adjustStock(
        userId: String,
        item: StockItem,
        type: MovementType,
        delta: Long,
        note: String,
    ): Result<Unit>

    suspend fun produceFinishedGoods(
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
    ): Result<Unit>

    suspend fun recordSale(
        userId: String,
        item: StockItem,
        quantity: Long,
        unitPrice: Long,
        note: String,
        rawItems: List<StockItem> = emptyList(),
        sackWeightKg: Int = 25,
    ): Result<Unit>

    suspend fun deleteItem(userId: String, itemId: String): Result<Unit>

    suspend fun deleteMovement(userId: String, movementId: String): Result<Unit>

    suspend fun deleteSale(userId: String, saleId: String): Result<Unit>
}
