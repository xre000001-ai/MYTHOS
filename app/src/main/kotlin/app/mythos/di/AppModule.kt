package app.mythos.di

import android.content.Context
import androidx.room.Room
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.LiveChannelDao
import app.mythos.core.database.MythosDatabase
import app.mythos.core.database.ProfileDao
import app.mythos.core.database.SourceDao
import app.mythos.core.database.WatchProgressDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MythosDatabase =
        Room.databaseBuilder(context, MythosDatabase::class.java, "mythos.db")
            .addMigrations(MythosDatabase.MIGRATION_1_2)
            .fallbackToDestructiveMigration(dropAllTables = false)
            .build()

    @Provides fun provideProfileDao(db: MythosDatabase): ProfileDao = db.profileDao()
    @Provides fun provideWatchProgressDao(db: MythosDatabase): WatchProgressDao = db.watchProgressDao()
    @Provides fun provideLibraryDao(db: MythosDatabase): LibraryDao = db.libraryDao()
    @Provides fun provideSourceDao(db: MythosDatabase): SourceDao = db.sourceDao()
    @Provides fun provideLiveChannelDao(db: MythosDatabase): LiveChannelDao = db.liveChannelDao()
}
