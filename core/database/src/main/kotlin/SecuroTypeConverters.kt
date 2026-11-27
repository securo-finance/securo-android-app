package com.usesecuro.core.database

import androidx.room.TypeConverter
import com.usesecuro.core.model.SyncState
import java.math.BigDecimal

/**
 * Converters shared by every feature's entities. Money is stored as its exact decimal string so no
 * precision is lost to floating point.
 */
class SecuroTypeConverters {
    @TypeConverter
    fun bigDecimalToString(value: BigDecimal?): String? = value?.toPlainString()

    @TypeConverter
    fun stringToBigDecimal(value: String?): BigDecimal? = value?.let(::BigDecimal)

    @TypeConverter
    fun syncStateToString(value: SyncState?): String? = value?.name

    @TypeConverter
    fun stringToSyncState(value: String?): SyncState? = value?.let(SyncState::valueOf)
}
