package com.thebluealliance.android.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.thebluealliance.android.data.local.entity.TeamEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TeamDao {
    @Query("SELECT * FROM teams ORDER BY number ASC")
    fun observeAll(): Flow<List<TeamEntity>>

    @Query("SELECT * FROM teams WHERE key = :key")
    fun observe(key: String): Flow<TeamEntity?>

    @Query("SELECT * FROM teams WHERE key IN (:keys) ORDER BY number ASC")
    fun observeByKeys(keys: List<String>): Flow<List<TeamEntity>>

    @Query(
        "SELECT * FROM teams WHERE nickname LIKE '%' || :query || '%' OR name LIKE '%' || :query || '%' OR key LIKE '%' || :query || '%' OR CAST(number AS TEXT) = :query ORDER BY number ASC LIMIT 50",
    )
    fun search(query: String): Flow<List<TeamEntity>>

    @Query("SELECT COUNT(*) FROM teams")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(teams: List<TeamEntity>)

    @Query("DELETE FROM teams WHERE number <= :number")
    suspend fun deleteThrough(number: Int)

    /**
     * Replaces every cached team up to the highest number in [teams], which must not be empty.
     * Teams above it stay, so a list that was cut short can't remove them.
     */
    @Transaction
    suspend fun replaceThroughHighest(teams: List<TeamEntity>) {
        deleteThrough(teams.maxOf { it.number })
        insertAll(teams)
    }
}
