package com.mozammil.octave.di

import android.content.Context
import androidx.room.Room
import com.mozammil.octave.data.innertube.InnerTubeClient
import com.mozammil.octave.data.innertube.InnerTubeSearchRepository
import com.mozammil.octave.data.innertube.SearchRepository
import com.mozammil.octave.data.local.AppDatabase
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.data.repository.InnerTubeMusicRepository
import com.mozammil.octave.data.repository.MusicRepository
import com.mozammil.octave.data.local.RecentSearchDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    fun provideInnerTubeClient(okHttpClient: OkHttpClient): InnerTubeClient =
        InnerTubeClient(okHttpClient)

    @Provides
    @Singleton
    fun provideSearchRepository(
        impl: InnerTubeSearchRepository,
    ): SearchRepository = impl

    @Provides
    @Singleton
    fun provideMusicRepository(
        impl: InnerTubeMusicRepository,
    ): MusicRepository = impl

    @Provides
    @Singleton
    fun provideAppDatabase(
        @ApplicationContext context: Context,
    ): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "octave.db")
            .build()

    @Provides
    fun provideRecentSearchDao(db: AppDatabase): RecentSearchDao =
        db.recentSearchDao()

    @Provides
    @Singleton
    fun providePreferencesStore(
        @ApplicationContext context: Context,
    ): PreferencesStore = PreferencesStore(context)
}
