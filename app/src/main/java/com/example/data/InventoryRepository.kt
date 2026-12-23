package com.example.data

import android.content.Context
import com.example.R
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class InventoryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val networkMonitor: NetworkMonitor? = null,
) : InventoryStore {

    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        networkMonitor = NetworkMonitor(context.applicationContext),
    )

    init {
        configurePersistentOfflineCache(db)
    }

    private val _pendingItemWrites = MutableStateFlow(0)
    private val _pendingMovementWrites = MutableStateFlow(0)
    private val _pendingSaleWrites = MutableStateFlow(0)
    private val _pendingWritesCount = MutableStateFlow(0)

    override fun observePendingWritesCount(): Flow<Int> = _pendingWritesCount.asStateFlow()

    private fun updatePendingTotal() {
        _pendingWritesCount.value =
            _pendingItemWrites.value + _pendingMovementWrites.value + _pendingSaleWrites.value
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")

    override fun observeItems(userId: String): Flow<List<StockItem>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/items"
        emitAll(
            db.collection("users").document(userId).collection("items")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    _pendingItemWrites.value = snapshot.documents.count { it.metadata.hasPendingWrites() }
                    updatePendingTotal()
                    snapshot.toObjects(
                        StockItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeMovements(userId: String): Flow<List<StockMovement>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/movements"
        emitAll(
            db.collection("users").document(userId).collection("movements")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    _pendingMovementWrites.value = snapshot.documents.count { it.metadata.hasPendingWrites() }
                    updatePendingTotal()
                    snapshot.toObjects(
                        StockMovement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeSales(userId: String): Flow<List<SaleRecord>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/sales"
        emitAll(
            db.collection("users").document(userId).collection("sales")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    _pendingSaleWrites.value = snapshot.documents.count { it.metadata.hasPendingWrites() }
                    updatePendingTotal()
                    snapshot.toObjects(
                        SaleRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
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
    ): Result<Unit> {
        var docPath = "users/$userId/items"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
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

            val itemRef = db.collection("users").document(uid).collection("items").document()
            docPath = itemRef.path

            val itemPayload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "sku" to cleanSku,
                "quantity" to quantity,
                "extraKg" to extraKg,
                "minStock" to minStock,
                "price" to price,
                "notes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val batch = db.batch()
            batch.set(itemRef, itemPayload)

            if (quantity > 0L) {
                val movementRef = db.collection("users").document(uid).collection("movements").document()
                val noteText = if (extraKg > 0L) {
                    "Stok awal barang baru (+$extraKg kg)"
                } else {
                    "Stok awal barang baru"
                }
                val movementPayload = mapOf(
                    "userId" to uid,
                    "itemId" to itemRef.id,
                    "itemName" to cleanName,
                    "type" to MovementType.IN.name,
                    "delta" to quantity,
                    "previousQty" to 0L,
                    "newQty" to quantity,
                    "note" to noteText,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                batch.set(movementRef, movementPayload)
            }

            awaitOrEnqueue(batch.commit(), OperationType.CREATE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateItemDetails(
        userId: String,
        itemId: String,
        name: String,
        sku: String,
        minStock: Long,
        price: Long,
        notes: String,
    ): Result<Unit> {
        var docPath = "users/$userId/items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(itemId.isNotBlank()) { "ID barang tidak boleh kosong." }

            val cleanName = name.trim()
            val cleanSku = sku.trim()
            val cleanNotes = notes.trim()

            require(cleanName.length in 1..100) { "Nama barang wajib 1–100 karakter." }
            require(cleanSku.length <= 40) { "SKU maksimal 40 karakter." }
            require(minStock in 0L..1_000_000L) { "Batas minimum stok harus antara 0 dan 1.000.000." }
            require(price in 0L..100_000_000_000L) { "Harga tidak valid." }
            require(cleanNotes.length <= 300) { "Catatan maksimal 300 karakter." }

            val itemRef = db.collection("users").document(uid).collection("items").document(itemId)
            docPath = itemRef.path
            val task = itemRef.update(
                mapOf(
                    "name" to cleanName,
                    "sku" to cleanSku,
                    "minStock" to minStock,
                    "price" to price,
                    "notes" to cleanNotes,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            awaitOrEnqueue(task, OperationType.UPDATE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun adjustStock(
        userId: String,
        item: StockItem,
        type: MovementType,
        delta: Long,
        note: String,
    ): Result<Unit> {
        var docPath = "users/$userId/items/${item.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(item.id.isNotBlank()) { "ID barang tidak valid." }
            require(delta != 0L) { "Perubahan stok tidak boleh nol." }
            require(delta in -10_000_000L..10_000_000L) { "Jumlah perubahan di luar batas." }

            val previousQty = item.quantity
            val newQty = previousQty + delta
            require(newQty in 0L..10_000_000L) {
                if (newQty < 0L) "Stok tidak mencukupi (stok saat ini $previousQty)." else "Total stok melebihi batas."
            }

            val cleanNote = note.trim()
            require(cleanNote.length <= 250) { "Catatan mutasi maksimal 250 karakter." }
            val safeItemName = item.name.trim().ifBlank { "Barang" }.take(100)

            val itemRef = db.collection("users").document(uid).collection("items").document(item.id)
            docPath = itemRef.path
            val movementRef = db.collection("users").document(uid).collection("movements").document()

            val batch = db.batch()
            batch.update(
                itemRef,
                mapOf(
                    "quantity" to newQty,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.set(
                movementRef,
                mapOf(
                    "userId" to uid,
                    "itemId" to item.id,
                    "itemName" to safeItemName,
                    "type" to type.name,
                    "delta" to delta,
                    "previousQty" to previousQty,
                    "newQty" to newQty,
                    "note" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            awaitOrEnqueue(batch.commit(), OperationType.WRITE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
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
    ): Result<Unit> {
        var docPath = "users/$userId/items/${rawItem.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(rawItem.id.isNotBlank()) { "ID bahan baku tidak valid." }
            val safeSackWeight = sackWeightKg.coerceAtLeast(1).toLong()
            require(rawUsedKg > 0L && finishedAddedKg > 0L) {
                "Jumlah bahan jadi dan bahan baku harus lebih dari 0 kg."
            }

            val rawTotalKg = rawItem.quantity * safeSackWeight + rawItem.extraKg
            require(rawUsedKg <= rawTotalKg) {
                "Stok ${rawItem.name} tidak mencukupi (tersedia $rawTotalKg kg)."
            }

            val remainingRawKg = rawTotalKg - rawUsedKg
            val newRawSak = remainingRawKg / safeSackWeight
            val newRawExtraKg = remainingRawKg % safeSackWeight
            require(newRawSak in 0L..10_000_000L && newRawExtraKg in 0L..10_000_000L) {
                "Sisa stok bahan baku di luar batas."
            }

            val itemsCol = db.collection("users").document(uid).collection("items")
            val movsCol = db.collection("users").document(uid).collection("movements")
            val rawRef = itemsCol.document(rawItem.id)
            docPath = rawRef.path

            val batch = db.batch()
            batch.update(
                rawRef,
                mapOf(
                    "quantity" to newRawSak,
                    "extraKg" to newRawExtraKg,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )

            val rawDelta = newRawSak - rawItem.quantity
            val safeRawName = rawItem.name.trim().ifBlank { "Bahan Baku" }.take(100)
            if (rawDelta != 0L) {
                val rawMovRef = movsCol.document()
                batch.set(
                    rawMovRef,
                    mapOf(
                        "userId" to uid,
                        "itemId" to rawItem.id,
                        "itemName" to safeRawName,
                        "type" to MovementType.OUT.name,
                        "delta" to rawDelta,
                        "previousQty" to rawItem.quantity,
                        "newQty" to newRawSak,
                        "note" to "Diolah jadi bahan jadi (-$rawUsedKg kg)".take(250),
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }

            if (targetExistingItem != null) {
                require(targetExistingItem.id.isNotBlank()) { "ID barang jadi tujuan tidak valid." }
                require(targetExistingItem.id != rawItem.id) { "Bahan jadi tujuan harus berbeda dengan bahan baku." }
                val currentTargetKg = targetExistingItem.quantity * safeSackWeight + targetExistingItem.extraKg
                val newTargetTotalKg = currentTargetKg + finishedAddedKg
                val newTargetSak = newTargetTotalKg / safeSackWeight
                val newTargetExtraKg = newTargetTotalKg % safeSackWeight
                require(newTargetSak in 0L..10_000_000L && newTargetExtraKg in 0L..10_000_000L) {
                    "Total stok bahan jadi melebihi batas."
                }

                val targetRef = itemsCol.document(targetExistingItem.id)
                batch.update(
                    targetRef,
                    mapOf(
                        "quantity" to newTargetSak,
                        "extraKg" to newTargetExtraKg,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                val targetDelta = newTargetSak - targetExistingItem.quantity
                val safeTargetName = targetExistingItem.name.trim().ifBlank { "Bahan Jadi" }.take(100)
                if (targetDelta != 0L) {
                    val targetMovRef = movsCol.document()
                    batch.set(
                        targetMovRef,
                        mapOf(
                            "userId" to uid,
                            "itemId" to targetExistingItem.id,
                            "itemName" to safeTargetName,
                            "type" to MovementType.IN.name,
                            "delta" to targetDelta,
                            "previousQty" to targetExistingItem.quantity,
                            "newQty" to newTargetSak,
                            "note" to "Produksi dari $safeRawName (+$finishedAddedKg kg)".take(250),
                            "createdAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            } else {
                val cleanName = newTargetName.trim()
                val cleanSku = newTargetSku.trim()
                require(cleanName.length in 1..100) { "Nama bahan jadi wajib 1–100 karakter." }
                require(cleanSku.length <= 40) { "SKU maksimal 40 karakter." }
                require(newTargetMinStock in 0L..1_000_000L) { "Batas minimum stok tidak valid." }
                require(newTargetPrice in 0L..100_000_000_000L) { "Harga tidak valid." }

                val newTargetSak = finishedAddedKg / safeSackWeight
                val newTargetExtraKg = finishedAddedKg % safeSackWeight
                require(newTargetSak in 0L..10_000_000L && newTargetExtraKg in 0L..10_000_000L) {
                    "Total stok bahan jadi melebihi batas."
                }

                val targetRef = itemsCol.document()
                batch.set(
                    targetRef,
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "sku" to cleanSku,
                        "quantity" to newTargetSak,
                        "extraKg" to newTargetExtraKg,
                        "minStock" to newTargetMinStock,
                        "price" to newTargetPrice,
                        "notes" to "Bahan jadi dari $safeRawName".take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                if (newTargetSak > 0L) {
                    val targetMovRef = movsCol.document()
                    batch.set(
                        targetMovRef,
                        mapOf(
                            "userId" to uid,
                            "itemId" to targetRef.id,
                            "itemName" to cleanName,
                            "type" to MovementType.IN.name,
                            "delta" to newTargetSak,
                            "previousQty" to 0L,
                            "newQty" to newTargetSak,
                            "note" to "Produksi bahan jadi dari $safeRawName (+$finishedAddedKg kg)".take(250),
                            "createdAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }

            awaitOrEnqueue(batch.commit(), OperationType.WRITE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun recordSale(
        userId: String,
        item: StockItem,
        quantity: Long,
        unitPrice: Long,
        note: String,
        rawItems: List<StockItem>,
        sackWeightKg: Int,
    ): Result<Unit> {
        var docPath = "users/$userId/sales"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(item.id.isNotBlank()) { "ID bahan jadi tidak valid." }
            require(quantity in 1L..10_000_000L) { "Jumlah penjualan harus 1 – 10.000.000 kg." }
            require(unitPrice in 0L..100_000_000_000L) { "Harga satuan tidak valid." }
            val totalPrice = Math.multiplyExact(quantity, unitPrice)
            val cleanNote = note.trim()
            require(cleanNote.length <= 250) { "Catatan penjualan maksimal 250 karakter." }
            val safeItemName = item.name.trim().ifBlank { "Bahan Jadi" }.take(100)

            val safeSackWeight = sackWeightKg.coerceAtLeast(1).toLong()
            val availableRawItems = rawItems
                .filter { !it.isFinishedGood && it.id != item.id && it.totalWeightKg(sackWeightKg) > 0L }
            val totalRawKg = availableRawItems.sumOf { it.totalWeightKg(sackWeightKg) }
            val maxSellableKg = calculateFinishedStockKgLong(totalRawKg)
            require(totalRawKg > 0L && quantity <= maxSellableKg) {
                "Stok bahan jadi tidak mencukupi (tersedia $maxSellableKg kg dari $totalRawKg kg bahan baku)."
            }

            val userRef = db.collection("users").document(uid)
            val saleRef = userRef.collection("sales").document()
            docPath = saleRef.path

            val batch = db.batch()
            batch.set(
                saleRef,
                mapOf(
                    "userId" to uid,
                    "itemId" to item.id,
                    "itemName" to safeItemName,
                    "quantity" to quantity,
                    "unitPrice" to unitPrice,
                    "totalPrice" to totalPrice,
                    "note" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )

            var remainingToDeductKg = calculateRawNeededKgForSale(quantity, totalRawKg)
            for (rawItem in availableRawItems) {
                if (remainingToDeductKg <= 0L) break
                val currentKg = rawItem.totalWeightKg(sackWeightKg)
                val takeKg = minOf(currentKg, remainingToDeductKg)
                val newTotalKg = currentKg - takeKg
                val newSak = newTotalKg / safeSackWeight
                val newExtraKg = newTotalKg % safeSackWeight
                remainingToDeductKg -= takeKg

                val rawRef = userRef.collection("items").document(rawItem.id)
                batch.update(
                    rawRef,
                    mapOf(
                        "quantity" to newSak,
                        "extraKg" to newExtraKg,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                val rawDelta = newSak - rawItem.quantity
                val safeRawName = rawItem.name.trim().ifBlank { "Bahan Baku" }.take(100)
                val movRef = userRef.collection("movements").document()
                val movNote = if (cleanNote.isNotBlank()) {
                    "Penjualan $safeItemName ($quantity kg • $cleanNote) [-$takeKg kg bahan baku]".take(250)
                } else {
                    "Penjualan $safeItemName ($quantity kg) [-$takeKg kg bahan baku]".take(250)
                }
                batch.set(
                    movRef,
                    mapOf(
                        "userId" to uid,
                        "itemId" to rawItem.id,
                        "itemName" to safeRawName,
                        "type" to MovementType.OUT.name,
                        "delta" to rawDelta,
                        "previousQty" to rawItem.quantity,
                        "newQty" to newSak,
                        "note" to movNote,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }

            awaitOrEnqueue(batch.commit(), OperationType.CREATE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteItem(userId: String, itemId: String): Result<Unit> {
        var docPath = "users/$userId/items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(itemId.isNotBlank()) { "ID barang tidak valid." }
            val itemRef = db.collection("users").document(uid).collection("items").document(itemId)
            docPath = itemRef.path
            awaitOrEnqueue(itemRef.delete(), OperationType.DELETE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteMovement(userId: String, movementId: String): Result<Unit> {
        var docPath = "users/$userId/movements/$movementId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(movementId.isNotBlank()) { "ID mutasi tidak valid." }
            val movRef = db.collection("users").document(uid).collection("movements").document(movementId)
            docPath = movRef.path
            awaitOrEnqueue(movRef.delete(), OperationType.DELETE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteSale(userId: String, saleId: String): Result<Unit> {
        var docPath = "users/$userId/sales/$saleId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(saleId.isNotBlank()) { "ID penjualan tidak valid." }
            val saleRef = db.collection("users").document(uid).collection("sales").document(saleId)
            docPath = saleRef.path
            awaitOrEnqueue(saleRef.delete(), OperationType.DELETE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncLocalOfflineData(userId: String, localDao: LocalInventoryDao): Result<Int> {
        val basePath = "users/$userId/items"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; sinkronisasi dibatalkan." }
            val localItems = localDao.getAllItemsOnce()
            val localMovements = localDao.getAllMovementsOnce()
            val localSales = localDao.getAllSalesOnce()
            if (localItems.isEmpty() && localMovements.isEmpty() && localSales.isEmpty()) {
                return Result.success(0)
            }

            val itemsCol = db.collection("users").document(uid).collection("items")
            localItems.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { item ->
                    val ref = itemsCol.document(item.id)
                    batch.set(
                        ref,
                        mapOf(
                            "userId" to uid,
                            "name" to item.name.trim().take(100),
                            "sku" to item.sku.trim().take(40),
                            "quantity" to item.quantity.coerceIn(0L, 10_000_000L),
                            "extraKg" to item.extraKg.coerceIn(0L, 10_000_000L),
                            "minStock" to item.minStock.coerceIn(0L, 1_000_000L),
                            "price" to item.price.coerceIn(0L, 100_000_000_000L),
                            "notes" to item.notes.trim().take(300),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                batch.commit().await()
            }

            val existingItemIds = localItems.map { it.id }.toSet()
            val movementsCol = db.collection("users").document(uid).collection("movements")
            localMovements
                .filter {
                    it.itemId in existingItemIds &&
                        (it.delta != 0L || (it.type == MovementType.OUT.name && it.note.isNotBlank()))
                }
                .chunked(400)
                .forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { mov ->
                        val ref = movementsCol.document(mov.id)
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "itemId" to mov.itemId,
                                "itemName" to mov.itemName.trim().ifBlank { "Barang" }.take(100),
                                "type" to MovementType.fromRaw(mov.type).name,
                                "delta" to mov.delta,
                                "previousQty" to mov.previousQty.coerceAtLeast(0L),
                                "newQty" to mov.newQty.coerceAtLeast(0L),
                                "note" to mov.note.trim().take(250),
                                "createdAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                    batch.commit().await()
                }

            val salesCol = db.collection("users").document(uid).collection("sales")
            localSales
                .filter { it.itemId in existingItemIds && it.quantity >= 1L }
                .chunked(400)
                .forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { sale ->
                        val safeQty = sale.quantity.coerceIn(1L, 10_000_000L)
                        val safePrice = sale.unitPrice.coerceIn(0L, 100_000_000_000L)
                        val ref = salesCol.document(sale.id)
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "itemId" to sale.itemId,
                                "itemName" to sale.itemName.trim().ifBlank { "Bahan Jadi" }.take(100),
                                "quantity" to safeQty,
                                "unitPrice" to safePrice,
                                "totalPrice" to safeQty * safePrice,
                                "note" to sale.note.trim().take(250),
                                "createdAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                    batch.commit().await()
                }

            localDao.clearAll()
            Result.success(localItems.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    private suspend fun <T> awaitOrEnqueue(
        task: Task<T>,
        operationType: OperationType,
        path: String,
    ) {
        task.addOnFailureListener { error ->
            handleFirestoreError(error, operationType, path)
        }
        val isOnline = networkMonitor?.isCurrentlyOnline() ?: true
        if (!isOnline) {
            return
        }
        withTimeoutOrNull(ONLINE_WRITE_TIMEOUT_MS) {
            task.await()
        }
    }

    companion object {
        private const val ONLINE_WRITE_TIMEOUT_MS = 3500L

        private fun configurePersistentOfflineCache(db: FirebaseFirestore) {
            try {
                val settings = firestoreSettings {
                    setLocalCacheSettings(persistentCacheSettings {})
                }
                db.firestoreSettings = settings
            } catch (_: IllegalStateException) {
                // Firestore already initialized; persistent cache is active by default on Android
            }
        }
    }
}
