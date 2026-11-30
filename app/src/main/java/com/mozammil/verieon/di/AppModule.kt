package com.mozammil.verieon.di

import android.content.Context
import androidx.room.Room
import com.mozammil.verieon.data.innertube.ClientConfigProvider
import com.mozammil.verieon.data.innertube.InnerTubeClient
import com.mozammil.verieon.data.innertube.InnerTubeSearchRepository
import com.mozammil.verieon.data.innertube.RemoteClientConfig
import com.mozammil.verieon.data.innertube.SearchRepository
import com.mozammil.verieon.data.network.IpVersionDns
import com.mozammil.verieon.data.network.NetworkConfig
import com.mozammil.verieon.data.network.OctaveProxyAuthenticator
import com.mozammil.verieon.data.network.OctaveProxySelector
import com.mozammil.verieon.data.local.AiEventDao
import com.mozammil.verieon.data.local.AppDatabase
import com.mozammil.verieon.data.local.DownloadDao
import com.mozammil.verieon.data.local.HistoryDao
import com.mozammil.verieon.data.local.LikedTrackDao
import com.mozammil.verieon.data.local.LyricsDao
import com.mozammil.verieon.data.local.PlaylistDao
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.lrclib.LrcLibClient
import com.mozammil.verieon.data.lyrics.BetterLyricsProvider
import com.mozammil.verieon.data.lyrics.KuGouLyricsProvider
import com.mozammil.verieon.data.lyrics.LrcLibLyricsProvider
import com.mozammil.verieon.data.lyrics.LyricsProvider
import com.mozammil.verieon.data.lyrics.LyricsProviderChain
import com.mozammil.verieon.data.lyrics.PaxsenixProvider
import com.mozammil.verieon.data.lyrics.SimpMusicProvider
import com.mozammil.verieon.data.lyrics.UnisonProvider
import com.mozammil.verieon.data.lyrics.YouLyPlusProvider
import com.mozammil.verieon.data.lyrics.YouTubeLyricsMode
import com.mozammil.verieon.data.lyrics.YouTubeTimedTextProvider
import com.mozammil.verieon.domain.lyrics.IcuRomanizer
import com.mozammil.verieon.domain.lyrics.Romanizer
import com.mozammil.verieon.data.repository.DefaultLyricsRepository
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.data.repository.InnerTubeMusicRepository
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.LyricsRepository
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.data.repository.RoomDownloadsRepository
import com.mozammil.verieon.data.repository.RoomLibraryRepository
import com.mozammil.verieon.domain.lyrics.Translator
import com.mozammil.verieon.data.local.RecentSearchDao
import com.mozammil.verieon.data.local.TrackEqDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideNetworkConfig(): NetworkConfig = NetworkConfig()

    @Provides
    @Singleton
    fun provideOkHttpClient(
        networkConfig: NetworkConfig,
    ): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            // Slice F (R-NET / R-PROXY): the DNS filter and proxy
            // selector read the live NetworkConfig holder, so a
            // settings change applies without rebuilding the client.
            .dns(IpVersionDns(networkConfig))
            .proxySelector(OctaveProxySelector(networkConfig))
            .proxyAuthenticator(OctaveProxyAuthenticator(networkConfig))
            .build()

    @Provides
    @Singleton
    fun provideClientConfigProvider(
        impl: RemoteClientConfig,
    ): ClientConfigProvider = impl

    @Provides
    @Singleton
    fun provideInnerTubeClient(
        okHttpClient: OkHttpClient,
        preferencesStore: PreferencesStore,
        clientConfigProvider: ClientConfigProvider,
    ): InnerTubeClient =
        InnerTubeClient(okHttpClient, preferencesStore, clientConfigProvider)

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
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
            )
            .build()

    @Provides
    fun provideTrackEqDao(db: AppDatabase): TrackEqDao =
        db.trackEqDao()

    @Provides
    fun provideLyricsDao(db: AppDatabase): LyricsDao =
        db.lyricsDao()

    @Provides
    @Singleton
    fun provideLrcLibClient(okHttpClient: OkHttpClient): LrcLibClient =
        LrcLibClient(okHttpClient)

    /**
     * The lyrics provider chain (Echo §1.3/§9.9): LRCLib first,
     * then the eight added providers, in Echo's default order.
     * The chain reads the user's enabled-toggles, priority order
     * and fetch-faster setting live from DataStore on every fetch.
     */
    @Provides
    @Singleton
    fun provideLyricsProviders(
        okHttpClient: OkHttpClient,
        lrcLibClient: LrcLibClient,
        preferencesStore: PreferencesStore,
    ): List<LyricsProvider> = listOf(
        LrcLibLyricsProvider(lrcLibClient),
        KuGouLyricsProvider(okHttpClient),
        BetterLyricsProvider(
            okHttpClient,
            apiKeyProvider = {
                preferencesStore.betterLyricsApiKey.first()
            },
        ),
        PaxsenixProvider(okHttpClient),
        SimpMusicProvider(okHttpClient),
        UnisonProvider(okHttpClient),
        YouLyPlusProvider(okHttpClient),
        YouTubeTimedTextProvider(okHttpClient, YouTubeLyricsMode.TRANSCRIPT),
        YouTubeTimedTextProvider(okHttpClient, YouTubeLyricsMode.SUBTITLES),
    )

    @Provides
    @Singleton
    fun provideLyricsProviderChain(
        providers: List<@JvmSuppressWildcards LyricsProvider>,
        preferencesStore: PreferencesStore,
    ): LyricsProviderChain = LyricsProviderChain(providers, preferencesStore)

    /** On-device romanization: Android ICU, with the pure-Kotlin fallback inside. */
    @Provides
    @Singleton
    fun provideRomanizer(): Romanizer = IcuRomanizer()

    @Provides
    @Singleton
    fun provideTranslator(okHttpClient: OkHttpClient): Translator =
        Translator(okHttpClient)

    @Provides
    @Singleton
    fun provideLyricsRepository(
        impl: DefaultLyricsRepository,
    ): LyricsRepository = impl

    @Provides
    fun provideRecentSearchDao(db: AppDatabase): RecentSearchDao =
        db.recentSearchDao()

    @Provides
    fun provideLikedTrackDao(db: AppDatabase): LikedTrackDao =
        db.likedTrackDao()

    @Provides
    fun providePlaylistDao(db: AppDatabase): PlaylistDao =
        db.playlistDao()

    @Provides
    fun provideHistoryDao(db: AppDatabase): HistoryDao =
        db.historyDao()

    @Provides
    fun provideAiEventDao(db: AppDatabase): AiEventDao =
        db.aiEventDao()

    @Provides
    fun provideDownloadDao(db: AppDatabase): DownloadDao =
        db.downloadDao()

    @Provides
    @Singleton
    fun provideDownloadsRepository(
        impl: RoomDownloadsRepository,
    ): DownloadsRepository = impl

    @Provides
    @Singleton
    fun provideLibraryRepository(
        impl: RoomLibraryRepository,
    ): LibraryRepository = impl

    @Provides
    @Singleton
    fun providePreferencesStore(
        @ApplicationContext context: Context,
    ): PreferencesStore = PreferencesStore(context)
}
