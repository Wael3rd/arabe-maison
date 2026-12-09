package io.github.wael3rd.arabemaison.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PingEntity)

    @Query("SELECT * FROM ping ORDER BY id")
    fun observeAll(): Flow<List<PingEntity>>
}
