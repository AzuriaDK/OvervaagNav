package dk.blitzen.overvaagnav.domain.repository

import dk.blitzen.overvaagnav.domain.model.AppLanguage

/** Per-app-sprog. `null` betyder, at appen følger systemets sprog. */
interface LanguageRepository {
    fun current(): AppLanguage?
    fun set(language: AppLanguage?)
}
