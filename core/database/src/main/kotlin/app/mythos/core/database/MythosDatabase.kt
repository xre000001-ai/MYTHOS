package app.mythos.core.database

import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val avatarColorHex: Long,
    val isPrimary: Boolean,
    val pinHash: String?,
    val biometricEnabled: Boolean,
    val customBackdropUrl: String?,
)

@Entity(tableName = "watch_progress", primaryKeys = ["profileId", "mediaId", "episodeKey"])
data class WatchProgressEntity(
    val profileId: String,
    val mediaId: String,
    val episodeKey: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtEpochMs: Long,
    val isWatched: Boolean,
    val lastStreamUrl: String?,
    val genreTag: String,
)

@Entity(tableName = "library_items", primaryKeys = ["profileId", "mediaId"])
data class LibraryItemEntity(
    val profileId: String,
    val mediaId: String,
    val title: String,
    val kind: String,
    val posterUrl: String?,
    val year: Int,
    val rating: Float,
    val userRating: Int?,
    val addedAtEpochMs: Long,
    val backdropUrl: String? = null,
)

@Entity(tableName = "sources")
data class SourceProviderEntity(
    @PrimaryKey val id: String,
    val type: String,
    val name: String,
    val baseUrl: String,
    val username: String?,
    val authTokenRef: String?,
    val isPinned: Boolean,
    val enabled: Boolean,
)

@Entity(tableName = "live_channels")
data class LiveChannelEntity(
    @PrimaryKey val id: String,
    val sourceId: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String?,
    val groupTitle: String,
    val tvgId: String?,
    val number: Int,
    val isFavorite: Boolean,
)

@Database(
    entities = [
        ProfileEntity::class,
        WatchProgressEntity::class,
        LibraryItemEntity::class,
        SourceProviderEntity::class,
        LiveChannelEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class MythosDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun libraryDao(): LibraryDao
    abstract fun sourceDao(): SourceDao
    abstract fun liveChannelDao(): LiveChannelDao

    companion object {
        /** Non-destructive migration preserving 100% of user addons, library, profiles & progress. */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE library_items ADD COLUMN backdropUrl TEXT")
            }
        }
    }
}
