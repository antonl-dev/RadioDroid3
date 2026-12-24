package io.github.antonldev.radiodroid3.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface StationDirectoryDao {
    @Query("SELECT COUNT(*) FROM directory_stations")
    fun countSync(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertBatch(items: List<DirectoryStationEntity>)

    @Query("DELETE FROM directory_stations")
    fun clearAll()

    @Query(
        """
        SELECT * FROM directory_stations
        WHERE (:showBroken = 1 OR (working = 1 AND sslError = 0))
          AND (:nameLike = '' OR LOWER(name) LIKE '%' || LOWER(:nameLike) || '%')
        ORDER BY clickCount DESC
        LIMIT :limit
        """
    )
    fun searchByName(nameLike: String, showBroken: Boolean, limit: Int = 500): List<DirectoryStationEntity>

    @Query(
        """
        SELECT * FROM directory_stations
        WHERE (:showBroken = 1 OR (working = 1 AND sslError = 0))
          AND (',' || LOWER(REPLACE(tagsAll, ', ', ',')) || ',') LIKE '%,' || LOWER(:tagExact) || ',%'
          AND (:nameLike = '' OR LOWER(name) LIKE '%' || LOWER(:nameLike) || '%')
        ORDER BY clickCount DESC
        LIMIT :limit
        """
    )
    fun searchByTag(
        tagExact: String,
        nameLike: String,
        showBroken: Boolean,
        limit: Int = 500
    ): List<DirectoryStationEntity>

    @Query(
        """
        SELECT * FROM directory_stations
        WHERE (:showBroken = 1 OR (working = 1 AND sslError = 0))
          AND LOWER(countryCode) = LOWER(:countryCode)
          AND (:nameLike = '' OR LOWER(name) LIKE '%' || LOWER(:nameLike) || '%')
        ORDER BY clickCount DESC
        LIMIT :limit
        """
    )
    fun searchByCountry(
        countryCode: String,
        nameLike: String,
        showBroken: Boolean,
        limit: Int = 500
    ): List<DirectoryStationEntity>

    @Query(
        """
        SELECT * FROM directory_stations
        WHERE (:showBroken = 1 OR (working = 1 AND sslError = 0))
          AND (
              LOWER(language) = LOWER(:language)
              OR (',' || LOWER(REPLACE(language, ', ', ',')) || ',') LIKE '%,' || LOWER(:language) || ',%'
          )
          AND (:nameLike = '' OR LOWER(name) LIKE '%' || LOWER(:nameLike) || '%')
        ORDER BY clickCount DESC
        LIMIT :limit
        """
    )
    fun searchByLanguage(
        language: String,
        nameLike: String,
        showBroken: Boolean,
        limit: Int = 500
    ): List<DirectoryStationEntity>
}
