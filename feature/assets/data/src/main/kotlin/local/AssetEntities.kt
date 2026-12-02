package com.usesecuro.feature.assets.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.usesecuro.core.model.SyncState
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

/** Offline-created rows (wallets, holdings, values) use this id prefix until the server answers. */
const val LOCAL_ID_PREFIX = "local-"

/** A holding as cached on the device. */
@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val currency: String,
    val valuationMethod: String,
    val units: BigDecimal?,
    val groupId: String?,
    val currentValue: BigDecimal?,
    val currentValuePrimary: BigDecimal?,
    val gainLoss: BigDecimal?,
    /** `YYYY-MM-DD`. */
    val purchaseDate: String?,
    val purchasePrice: BigDecimal?,
    val sellDate: String?,
    val sellPrice: BigDecimal?,
    val growthType: String?,
    val growthRate: BigDecimal?,
    val growthFrequency: String?,
    val growthStartDate: String?,
    val isArchived: Boolean,
    val position: Int,
    val ticker: String?,
    val lastPrice: BigDecimal?,
    val source: String,
    val transactionCount: Int,
    val tickerExchange: String? = null,
    /** The bank or broker connection it was imported from; `null` for a holding the user keeps. */
    val connectionId: String? = null,
    /** ISO date-time. */
    val lastPriceAt: String? = null,
    /** Securo 0.22: ISO date the sync provider's value is from; an old one means it stopped updating. */
    val providerValueDate: String? = null,
    val logoUrl: String? = null,
    val averagePrice: BigDecimal? = null,
    val totalInvested: BigDecimal? = null,
    val realizedGain: BigDecimal? = null,
    val syncState: SyncState,
    val syncError: String? = null,
    /**
     * Securo's [currentValue] and [currentValuePrimary] with every decimal it sent (units × price
     * and conversions keep six), so totals add them up before rounding, like Securo and the web.
     */
    val currentValueExact: BigDecimal? = null,
    val currentValuePrimaryExact: BigDecimal? = null,
    /** Local only: a pending create's first value (manual assets). */
    val initialValue: BigDecimal? = null,
    /** Local only: the growth rule changed, so Securo must rewrite its generated values. */
    val regenerateGrowth: Boolean = false,
) {
    val isLocalOnly: Boolean get() = id.startsWith(LOCAL_ID_PREFIX)
}

/** A wallet as cached on the device. */
@Entity(tableName = "asset_groups")
data class AssetGroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val icon: String,
    val color: String,
    val position: Int,
    val source: String,
    val institutionName: String?,
    val syncState: SyncState,
    val syncError: String? = null,
) {
    val isLocalOnly: Boolean get() = id.startsWith(LOCAL_ID_PREFIX)
}

/** One value of a holding's history. */
@Entity(tableName = "asset_values", indices = [Index("assetId")])
data class AssetValueEntity(
    @PrimaryKey val id: String,
    val assetId: String,
    val amount: BigDecimal,
    /** `YYYY-MM-DD`. */
    val date: String,
    val source: String,
    val syncState: SyncState,
) {
    val isLocalOnly: Boolean get() = id.startsWith(LOCAL_ID_PREFIX)
}

private const val PENDING = "('PENDING_CREATE', 'PENDING_UPDATE', 'PENDING_DELETE')"
private const val PENDING_ORDER =
    "CASE syncState WHEN 'PENDING_CREATE' THEN 0 WHEN 'PENDING_UPDATE' THEN 1 ELSE 2 END"

@Dao
interface AssetDao {
    // --- Holdings ---

    @Query("SELECT * FROM assets WHERE syncState != 'PENDING_DELETE' ORDER BY position, name COLLATE NOCASE")
    fun observeAssets(): Flow<List<AssetEntity>>

    @Query("SELECT * FROM assets WHERE id = :id AND syncState != 'PENDING_DELETE'")
    fun observeAsset(id: String): Flow<AssetEntity?>

    @Query("SELECT * FROM assets WHERE id = :id")
    suspend fun getAsset(id: String): AssetEntity?

    @Query("SELECT * FROM assets WHERE syncState IN $PENDING ORDER BY $PENDING_ORDER")
    suspend fun pendingAssets(): List<AssetEntity>

    @Upsert
    suspend fun upsertAsset(asset: AssetEntity)

    @Upsert
    suspend fun upsertAssets(assets: List<AssetEntity>)

    @Query("DELETE FROM assets WHERE id = :id")
    suspend fun deleteAsset(id: String)

    @Query("SELECT id FROM assets WHERE syncState != 'SYNCED'")
    suspend fun assetIdsWithLocalChanges(): List<String>

    @Query("DELETE FROM assets WHERE syncState = 'SYNCED' AND id NOT IN (:keep)")
    suspend fun deleteSyncedAssetsExcept(keep: List<String>)

    @Query("UPDATE assets SET groupId = :to WHERE groupId = :from")
    suspend fun moveAssets(from: String, to: String?)

    // --- Wallets ---

    @Query("SELECT * FROM asset_groups WHERE syncState != 'PENDING_DELETE' ORDER BY position, name COLLATE NOCASE")
    fun observeGroups(): Flow<List<AssetGroupEntity>>

    @Query("SELECT * FROM asset_groups WHERE id = :id")
    suspend fun getGroup(id: String): AssetGroupEntity?

    @Query("SELECT * FROM asset_groups WHERE syncState IN $PENDING ORDER BY $PENDING_ORDER")
    suspend fun pendingGroups(): List<AssetGroupEntity>

    @Upsert
    suspend fun upsertGroup(group: AssetGroupEntity)

    @Upsert
    suspend fun upsertGroups(groups: List<AssetGroupEntity>)

    @Query("DELETE FROM asset_groups WHERE id = :id")
    suspend fun deleteGroup(id: String)

    @Query("UPDATE asset_groups SET position = :position WHERE id = :id")
    suspend fun setGroupPosition(id: String, position: Int)

    /** The wallets in the order given; the ones left out keep their places. */
    @Transaction
    suspend fun orderGroups(ids: List<String>) {
        ids.forEachIndexed { index, id -> setGroupPosition(id, index) }
    }

    @Query("UPDATE assets SET position = :position WHERE id = :id")
    suspend fun setAssetPosition(id: String, position: Int)

    /** One wallet's holdings in the order given; the others keep their places. */
    @Transaction
    suspend fun orderAssets(ids: List<String>) {
        ids.forEachIndexed { index, id -> setAssetPosition(id, index) }
    }

    @Query("SELECT id FROM asset_groups WHERE syncState != 'SYNCED'")
    suspend fun groupIdsWithLocalChanges(): List<String>

    @Query("DELETE FROM asset_groups WHERE syncState = 'SYNCED' AND id NOT IN (:keep)")
    suspend fun deleteSyncedGroupsExcept(keep: List<String>)

    // --- Values ---

    @Query("SELECT * FROM asset_values WHERE assetId = :assetId AND syncState != 'PENDING_DELETE' ORDER BY date DESC, id DESC")
    fun observeValues(assetId: String): Flow<List<AssetValueEntity>>

    @Query("SELECT * FROM asset_values WHERE assetId = :assetId AND syncState != 'PENDING_DELETE' ORDER BY date DESC, id DESC")
    suspend fun values(assetId: String): List<AssetValueEntity>

    @Query("SELECT * FROM asset_values WHERE id = :id")
    suspend fun getValue(id: String): AssetValueEntity?

    @Query("SELECT * FROM asset_values WHERE syncState IN $PENDING ORDER BY $PENDING_ORDER")
    suspend fun pendingValues(): List<AssetValueEntity>

    @Upsert
    suspend fun upsertValue(value: AssetValueEntity)

    @Upsert
    suspend fun upsertValues(values: List<AssetValueEntity>)

    @Query("DELETE FROM asset_values WHERE id = :id")
    suspend fun deleteValue(id: String)

    @Query("DELETE FROM asset_values WHERE assetId = :assetId")
    suspend fun deleteValuesOf(assetId: String)

    @Query("UPDATE asset_values SET assetId = :to WHERE assetId = :from")
    suspend fun moveValues(from: String, to: String)

    @Query("DELETE FROM asset_values WHERE assetId = :assetId AND syncState = 'SYNCED'")
    suspend fun deleteSyncedValuesOf(assetId: String)

    // --- Server snapshots, keeping rows with changes still to push ---

    @Transaction
    suspend fun replaceWithServer(groups: List<AssetGroupEntity>, assets: List<AssetEntity>) {
        val changedGroups = groupIdsWithLocalChanges().toSet()
        deleteSyncedGroupsExcept(groups.map { it.id })
        upsertGroups(groups.filterNot { it.id in changedGroups })
        val changedAssets = assetIdsWithLocalChanges().toSet()
        deleteSyncedAssetsExcept(assets.map { it.id })
        upsertAssets(assets.filterNot { it.id in changedAssets })
    }

    @Transaction
    suspend fun replaceValuesWithServer(assetId: String, values: List<AssetValueEntity>) {
        deleteSyncedValuesOf(assetId)
        upsertValues(values)
    }

    /** A wallet created offline got its server id: its holdings follow. */
    @Transaction
    suspend fun replaceGroup(localId: String, server: AssetGroupEntity) {
        deleteGroup(localId)
        upsertGroup(server)
        moveAssets(localId, server.id)
    }

    /** A holding created offline got its server id: its values follow. */
    @Transaction
    suspend fun replaceAsset(localId: String, server: AssetEntity) {
        deleteAsset(localId)
        upsertAsset(server)
        moveValues(localId, server.id)
    }
}
