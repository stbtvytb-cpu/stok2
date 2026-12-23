package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_items")
data class LocalStockItemEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sku: String,
    val quantity: Long,
    val extraKg: Long = 0L,
    val minStock: Long,
    val price: Long,
    val notes: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Entity(tableName = "local_movements")
data class LocalStockMovementEntity(
    @PrimaryKey val id: String,
    val itemId: String,
    val itemName: String,
    val type: String,
    val delta: Long,
    val previousQty: Long,
    val newQty: Long,
    val note: String,
    val createdAtMillis: Long,
)

@Entity(tableName = "local_sales")
data class LocalSaleEntity(
    @PrimaryKey val id: String,
    val itemId: String,
    val itemName: String,
    val quantity: Long,
    val unitPrice: Long,
    val totalPrice: Long,
    val note: String,
    val createdAtMillis: Long,
)

@Dao
interface LocalInventoryDao {
    @Query("SELECT * FROM local_items ORDER BY updatedAtMillis DESC")
    fun observeItems(): Flow<List<LocalStockItemEntity>>

    @Query("SELECT * FROM local_movements ORDER BY createdAtMillis DESC")
    fun observeMovements(): Flow<List<LocalStockMovementEntity>>

    @Query("SELECT * FROM local_sales ORDER BY createdAtMillis DESC")
    fun observeSales(): Flow<List<LocalSaleEntity>>

    @Query("SELECT * FROM local_items")
    suspend fun getAllItemsOnce(): List<LocalStockItemEntity>

    @Query("SELECT * FROM local_movements")
    suspend fun getAllMovementsOnce(): List<LocalStockMovementEntity>

    @Query("SELECT * FROM local_sales")
    suspend fun getAllSalesOnce(): List<LocalSaleEntity>

    @Query("SELECT COUNT(*) FROM local_items")
    fun observeItemCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: LocalStockItemEntity)

    @Update
    suspend fun updateItem(item: LocalStockItemEntity)

    @Query("SELECT * FROM local_items WHERE id = :itemId LIMIT 1")
    suspend fun getItemById(itemId: String): LocalStockItemEntity?

    @Query("DELETE FROM local_items WHERE id = :itemId")
    suspend fun deleteItemById(itemId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMovement(movement: LocalStockMovementEntity)

    @Query("DELETE FROM local_movements WHERE id = :movementId")
    suspend fun deleteMovementById(movementId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSale(sale: LocalSaleEntity)

    @Query("DELETE FROM local_sales WHERE id = :saleId")
    suspend fun deleteSaleById(saleId: String)

    @Query("DELETE FROM local_items")
    suspend fun deleteAllItems()

    @Query("DELETE FROM local_movements")
    suspend fun deleteAllMovements()

    @Query("DELETE FROM local_sales")
    suspend fun deleteAllSales()

    @Transaction
    suspend fun createItemWithMovement(
        item: LocalStockItemEntity,
        initialMovement: LocalStockMovementEntity?,
    ) {
        insertItem(item)
        if (initialMovement != null) {
            insertMovement(initialMovement)
        }
    }

    @Transaction
    suspend fun adjustStockWithMovement(
        itemId: String,
        newQty: Long,
        updatedAtMillis: Long,
        movement: LocalStockMovementEntity,
    ) {
        val current = getItemById(itemId)
            ?: throw IllegalStateException("Barang tidak ditemukan di penyimpanan lokal.")
        updateItem(current.copy(quantity = newQty, updatedAtMillis = updatedAtMillis))
        insertMovement(movement)
    }

    @Transaction
    suspend fun recordSaleTransaction(
        sale: LocalSaleEntity,
        deductedQty: Long?,
        movement: LocalStockMovementEntity?,
        updatedAtMillis: Long,
    ) {
        if (deductedQty != null) {
            val current = getItemById(sale.itemId)
            if (current != null) {
                updateItem(current.copy(quantity = deductedQty, updatedAtMillis = updatedAtMillis))
                if (movement != null) {
                    insertMovement(movement)
                }
            }
        }
        insertSale(sale)
    }

    @Transaction
    suspend fun recordSaleWithRawDeductions(
        sale: LocalSaleEntity,
        updatedRawItems: List<LocalStockItemEntity>,
        movements: List<LocalStockMovementEntity>,
    ) {
        updatedRawItems.forEach { updateItem(it) }
        movements.forEach { insertMovement(it) }
        insertSale(sale)
    }

    @Transaction
    suspend fun executeProductionTransaction(
        rawItemId: String,
        newRawSak: Long,
        newRawExtraKg: Long,
        rawMovement: LocalStockMovementEntity?,
        targetExistingItemId: String?,
        newTargetSak: Long,
        newTargetExtraKg: Long,
        newTargetEntity: LocalStockItemEntity?,
        targetMovement: LocalStockMovementEntity?,
        updatedAtMillis: Long,
    ) {
        val rawCurrent = getItemById(rawItemId)
            ?: throw IllegalStateException("Bahan baku tidak ditemukan di penyimpanan lokal.")
        updateItem(
            rawCurrent.copy(
                quantity = newRawSak,
                extraKg = newRawExtraKg,
                updatedAtMillis = updatedAtMillis,
            )
        )
        if (rawMovement != null) {
            insertMovement(rawMovement)
        }

        if (targetExistingItemId != null) {
            val targetCurrent = getItemById(targetExistingItemId)
                ?: throw IllegalStateException("Barang jadi tujuan tidak ditemukan di penyimpanan lokal.")
            updateItem(
                targetCurrent.copy(
                    quantity = newTargetSak,
                    extraKg = newTargetExtraKg,
                    updatedAtMillis = updatedAtMillis,
                )
            )
        } else if (newTargetEntity != null) {
            insertItem(newTargetEntity)
        }

        if (targetMovement != null) {
            insertMovement(targetMovement)
        }
    }

    @Transaction
    suspend fun clearAll() {
        deleteAllSales()
        deleteAllMovements()
        deleteAllItems()
    }
}

@Database(
    entities = [
        LocalStockItemEntity::class,
        LocalStockMovementEntity::class,
        LocalSaleEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class StokKuDatabase : RoomDatabase() {
    abstract fun localInventoryDao(): LocalInventoryDao

    companion object {
        @Volatile
        private var INSTANCE: StokKuDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS local_items_new (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        sku TEXT NOT NULL,
                        quantity INTEGER NOT NULL,
                        minStock INTEGER NOT NULL,
                        price INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO local_items_new (id, name, sku, quantity, minStock, price, notes, createdAtMillis, updatedAtMillis)
                    SELECT id, name, sku, quantity, minStock, price, notes, createdAtMillis, updatedAtMillis FROM local_items
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE local_items")
                db.execSQL("ALTER TABLE local_items_new RENAME TO local_items")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE local_items ADD COLUMN extraKg INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS local_sales (
                        id TEXT NOT NULL PRIMARY KEY,
                        itemId TEXT NOT NULL,
                        itemName TEXT NOT NULL,
                        quantity INTEGER NOT NULL,
                        unitPrice INTEGER NOT NULL,
                        totalPrice INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): StokKuDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StokKuDatabase::class.java,
                    "stokku_local.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
