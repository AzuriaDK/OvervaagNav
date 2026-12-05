package dk.blitzen.overvaagnav.data.local

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import dk.blitzen.overvaagnav.domain.model.AppLanguage
import dk.blitzen.overvaagnav.domain.repository.LanguageRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bruger AppCompats per-app-sprog: på Android 13+ via systemets LocaleManager, på 8–12 gemt af
 * `AppLocalesMetadataHolderService` (se manifestet). Aktiviteten genskabes automatisk ved skift.
 */
@Singleton
class AppCompatLanguageRepository @Inject constructor() : LanguageRepository {

    override fun current(): AppLanguage? {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return null
        return AppLanguage.fromTag(locales[0]?.toLanguageTag())
    }

    override fun set(language: AppLanguage?) {
        val locales = language?.let { LocaleListCompat.forLanguageTags(it.tag) }
            ?: LocaleListCompat.getEmptyLocaleList()
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
