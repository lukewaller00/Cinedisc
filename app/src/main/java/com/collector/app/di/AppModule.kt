package com.collector.app.di

import android.content.Context
import androidx.room.Room
import com.collector.app.BuildConfig
import com.collector.app.data.local.BarcodeDao
import com.collector.app.data.local.CollectionDao
import com.collector.app.data.local.CollectorDatabase
import com.collector.app.data.local.PriceHistoryDao
import com.collector.app.data.local.ShelfDao
import com.collector.app.data.local.TagDao
import com.collector.app.data.local.TitleDao
import com.collector.app.data.remote.EbayAuthApi
import com.collector.app.data.remote.EbayBrowseApi
import com.collector.app.data.remote.OmdbApi
import com.collector.app.data.remote.TmdbApi
import com.collector.app.data.remote.UpcItemDbApi
import com.collector.app.data.settings.AndroidKeystoreSecretCrypto
import com.collector.app.data.settings.SecretCrypto
import com.collector.app.data.settings.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

private val SENSITIVE_QUERY_PARAM_REGEX = Regex("(?i)(api_key|apikey)=([^&\\s]+)")

internal fun redactSensitiveQueryParams(message: String): String =
    SENSITIVE_QUERY_PARAM_REGEX.replace(message) { mr -> "${mr.groupValues[1]}=REDACTED" }

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun secretCrypto(impl: AndroidKeystoreSecretCrypto): SecretCrypto = impl

    @Provides @Singleton
    fun json(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
    }

    @Provides @Singleton
    fun okHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor { message ->
                        HttpLoggingInterceptor.Logger.DEFAULT.log(redactSensitiveQueryParams(message))
                    }.apply {
                        redactHeader("Authorization")
                        level = HttpLoggingInterceptor.Level.BASIC
                    },
                )
            }
        }
        .build()

    /**
     * TMDB accepts either a v3 API key (query param) or a v4 "API Read Access Token" (Bearer header).
     * We support both, reading the key from settings at request time so changes apply instantly.
     */
    @Provides @Singleton @Named("tmdb")
    fun tmdbClient(base: OkHttpClient, settings: SettingsRepository): OkHttpClient =
        base.newBuilder().addInterceptor(Interceptor { chain ->
            val key = runBlocking { settings.current().tmdbApiKey }
            val req = chain.request()
            val newReq = when {
                key.isBlank() -> req
                key.startsWith("eyJ") -> req.newBuilder().header("Authorization", "Bearer $key").build()
                else -> req.newBuilder().url(req.url.newBuilder().addQueryParameter("api_key", key).build()).build()
            }
            chain.proceed(newReq)
        }).build()

    @Provides @Singleton
    fun tmdbApi(@Named("tmdb") client: OkHttpClient, json: Json): TmdbApi = Retrofit.Builder()
        .baseUrl(TmdbApi.BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(TmdbApi::class.java)

    @Provides @Singleton
    fun omdbApi(client: OkHttpClient, json: Json): OmdbApi = Retrofit.Builder()
        .baseUrl(OmdbApi.BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(OmdbApi::class.java)

    @Provides @Singleton
    fun upcApi(client: OkHttpClient, json: Json): UpcItemDbApi = Retrofit.Builder()
        .baseUrl(UpcItemDbApi.BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(UpcItemDbApi::class.java)

    @Provides @Singleton
    fun ebayAuthApi(client: OkHttpClient, json: Json): EbayAuthApi = Retrofit.Builder()
        .baseUrl(EbayAuthApi.BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(EbayAuthApi::class.java)

    @Provides @Singleton
    fun ebayBrowseApi(client: OkHttpClient, json: Json): EbayBrowseApi = Retrofit.Builder()
        .baseUrl(EbayAuthApi.BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(EbayBrowseApi::class.java)

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): CollectorDatabase =
        Room.databaseBuilder(context, CollectorDatabase::class.java, "collector.db")
            .addMigrations(
                CollectorDatabase.MIGRATION_1_2,
                CollectorDatabase.MIGRATION_2_3,
                CollectorDatabase.MIGRATION_3_4,
            )
            .build()

    @Provides fun titleDao(db: CollectorDatabase): TitleDao = db.titleDao()
    @Provides fun collectionDao(db: CollectorDatabase): CollectionDao = db.collectionDao()
    @Provides fun barcodeDao(db: CollectorDatabase): BarcodeDao = db.barcodeDao()
    @Provides fun shelfDao(db: CollectorDatabase): ShelfDao = db.shelfDao()
    @Provides fun tagDao(db: CollectorDatabase): TagDao = db.tagDao()
    @Provides fun priceHistoryDao(db: CollectorDatabase): PriceHistoryDao = db.priceHistoryDao()
}
