package dk.blitzen.overvaagnav.domain.model

/** Resultat af et kald, der kan fejle. UI'et viser [AppError] pænt i stedet for at crashe. */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}

sealed interface AppError {
    /** Ingen forbindelse, timeout eller DNS-fejl. */
    data object Network : AppError

    /** HTTP 409. På verify betyder det, at denne enhed allerede har stemt på punktet. */
    data object Conflict : AppError

    /** HTTP 404: punktet eller favoritten findes ikke (længere). */
    data object NotFound : AppError

    /** HTTP 403: fx hvis enheden er blokeret af en moderator. */
    data object Forbidden : AppError

    /** HTTP 422 eller 400: serveren afviste input. [message] er serverens forklaring, hvis den gav en. */
    data class Invalid(val message: String?) : AppError

    /** HTTP 5xx eller andre uventede statuskoder. */
    data class Server(val code: Int) : AppError

    /** Svaret kunne ikke læses (fx ændret format på serveren). */
    data object Parse : AppError
}

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> = when (this) {
    is AppResult.Success -> AppResult.Success(transform(value))
    is AppResult.Failure -> this
}

fun <T> AppResult<T>.getOrNull(): T? = (this as? AppResult.Success)?.value
