package com.iporadar.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface IpoDao {
    @Query("SELECT * FROM ipos ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<IpoEntity>>

    @Query("SELECT * FROM ipos")
    suspend fun getAll(): List<IpoEntity>

    @Query("SELECT * FROM ipos WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): IpoEntity?

    @Query("SELECT * FROM ipos WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<IpoEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<IpoEntity>)

    @Query("DELETE FROM ipos")
    suspend fun clearAll()

    @Query("SELECT * FROM scan_meta WHERE `key` = 'latest' LIMIT 1")
    fun observeScanMeta(): Flow<ScanMetaEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveScanMeta(meta: ScanMetaEntity)
}
