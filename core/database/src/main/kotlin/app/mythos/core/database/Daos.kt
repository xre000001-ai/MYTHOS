package app.mythos.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY isPrimary DESC, name ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id AND isPrimary = 0")
    suspend fun deleteSecondary(id: String)
}

@Dao
interface WatchProgressDao {
    @Query("SELECT * FROM watch_progress WHERE profileId = :profileId ORDER BY updatedAtEpochMs DESC")
    fun observeHistory(profileId: String): Flow<List<WatchProgressEntity>>

    @Query(
        "SELECT * FROM watch_progress WHERE profileId = :profileId AND isWatched = 0 AND positionMs >= 15000 " +
            "ORDER BY updatedAtEpochMs DESC LIMIT :limit",
    )
    fun observeContinueWatching(profileId: String, limit: Int = 20): Flow<List<WatchProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: WatchProgressEntity)

    @Query("SELECT lastStreamUrl FROM watch_progress WHERE profileId = :profileId AND mediaId = :mediaId AND lastStreamUrl IS NOT NULL ORDER BY updatedAtEpochMs DESC LIMIT 1")
    suspend fun getLastStreamUrl(profileId: String, mediaId: String): String?

    /** One row, so saving progress does not have to collect the profile's whole history. */
    @Query(
        "SELECT * FROM watch_progress WHERE profileId = :profileId AND mediaId = :mediaId " +
            "AND episodeKey = :episodeKey LIMIT 1",
    )
    suspend fun getEntry(profileId: String, mediaId: String, episodeKey: String): WatchProgressEntity?

    @Query("DELETE FROM watch_progress WHERE profileId = :profileId AND mediaId = :mediaId AND episodeKey = :episodeKey")
    suspend fun deleteEntry(profileId: String, mediaId: String, episodeKey: String)

    @Query("DELETE FROM watch_progress WHERE profileId = :profileId")
    suspend fun clearHistory(profileId: String)
}

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_items WHERE profileId = :profileId ORDER BY addedAtEpochMs DESC")
    fun observeLibrary(profileId: String): Flow<List<LibraryItemEntity>>

    @Query("SELECT * FROM library_items WHERE profileId = :profileId AND mediaId = :mediaId LIMIT 1")
    suspend fun getItem(profileId: String, mediaId: String): LibraryItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: LibraryItemEntity)

    @Query("DELETE FROM library_items WHERE profileId = :profileId AND mediaId = :mediaId")
    suspend fun remove(profileId: String, mediaId: String)

    @Query("UPDATE library_items SET userRating = :rating WHERE profileId = :profileId AND mediaId = :mediaId")
    suspend fun setUserRating(profileId: String, mediaId: String, rating: Int)
}

@Dao
interface SourceDao {
    @Query("SELECT * FROM sources ORDER BY isPinned DESC, rowid ASC")
    fun observeSources(): Flow<List<SourceProviderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(source: SourceProviderEntity)

    @Query("UPDATE sources SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("DELETE FROM sources WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface LiveChannelDao {
    @Query("SELECT * FROM live_channels ORDER BY isFavorite DESC, groupTitle ASC, number ASC")
    fun observeAll(): Flow<List<LiveChannelEntity>>

    @Query("SELECT * FROM live_channels WHERE name LIKE '%' || :q || '%' OR groupTitle LIKE '%' || :q || '%'")
    fun search(q: String): Flow<List<LiveChannelEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(channels: List<LiveChannelEntity>)

    @Query("UPDATE live_channels SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM live_channels WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: String)
}
