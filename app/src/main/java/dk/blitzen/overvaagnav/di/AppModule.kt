package dk.blitzen.overvaagnav.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dk.blitzen.overvaagnav.data.local.AppCompatLanguageRepository
import dk.blitzen.overvaagnav.data.local.DataStoreSettingsRepository
import dk.blitzen.overvaagnav.data.local.DeviceIdStore
import dk.blitzen.overvaagnav.data.repository.FavoritesRepositoryImpl
import dk.blitzen.overvaagnav.data.repository.GeocodingRepositoryImpl
import dk.blitzen.overvaagnav.domain.repository.GeocodingRepository
import dk.blitzen.overvaagnav.domain.repository.LocationRepository
import dk.blitzen.overvaagnav.domain.repository.ProximityMonitor
import dk.blitzen.overvaagnav.location.AlertAnnouncer
import dk.blitzen.overvaagnav.location.AlertPlayer
import dk.blitzen.overvaagnav.location.PlatformLocationRepository
import dk.blitzen.overvaagnav.location.ProximityMonitorImpl
import dk.blitzen.overvaagnav.data.repository.PointsRepositoryImpl
import dk.blitzen.overvaagnav.data.repository.RouteRepositoryImpl
import dk.blitzen.overvaagnav.domain.repository.DeviceIdRepository
import dk.blitzen.overvaagnav.domain.repository.FavoritesRepository
import dk.blitzen.overvaagnav.domain.repository.LanguageRepository
import dk.blitzen.overvaagnav.domain.repository.PointsRepository
import dk.blitzen.overvaagnav.domain.repository.RouteRepository
import dk.blitzen.overvaagnav.domain.repository.SettingsRepository
import javax.inject.Singleton

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "overvaagnav")

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.appDataStore
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindDeviceIdRepository(impl: DeviceIdStore): DeviceIdRepository

    @Binds
    abstract fun bindLanguageRepository(impl: AppCompatLanguageRepository): LanguageRepository

    @Binds
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    abstract fun bindPointsRepository(impl: PointsRepositoryImpl): PointsRepository

    @Binds
    abstract fun bindRouteRepository(impl: RouteRepositoryImpl): RouteRepository

    @Binds
    abstract fun bindFavoritesRepository(impl: FavoritesRepositoryImpl): FavoritesRepository

    @Binds
    abstract fun bindGeocodingRepository(impl: GeocodingRepositoryImpl): GeocodingRepository

    @Binds
    abstract fun bindLocationRepository(impl: PlatformLocationRepository): LocationRepository

    @Binds
    abstract fun bindProximityMonitor(impl: ProximityMonitorImpl): ProximityMonitor

    @Binds
    abstract fun bindAlertAnnouncer(impl: AlertPlayer): AlertAnnouncer
}
