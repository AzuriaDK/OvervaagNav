package dk.blitzen.overvaagnav.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dk.blitzen.overvaagnav.BuildConfig
import dk.blitzen.overvaagnav.data.remote.ApiConfig
import dk.blitzen.overvaagnav.data.remote.ApiJson
import dk.blitzen.overvaagnav.data.remote.OvervaagNavApi
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideApiConfig(): ApiConfig = ApiConfig(BuildConfig.API_BASE_URL.toHttpUrl())

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        // Valhalla beregner to ruter, så rutekaldet kan tage nogle sekunder.
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            // Bevidst generisk User-Agent: ingen enhedsmodel eller Android-version sendes.
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "OvervaagNav-Android/${BuildConfig.VERSION_NAME}")
                    .build(),
            )
        }
        .apply {
            // Kun i debug-builds. Release logger intet (URL'er indeholder device_uuid).
            if (BuildConfig.DEBUG) {
                addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BASIC))
            }
        }
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, config: ApiConfig): Retrofit = Retrofit.Builder()
        .baseUrl(config.baseUrl)
        .client(client)
        .addConverterFactory(ApiJson.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideApi(retrofit: Retrofit): OvervaagNavApi = retrofit.create(OvervaagNavApi::class.java)
}
