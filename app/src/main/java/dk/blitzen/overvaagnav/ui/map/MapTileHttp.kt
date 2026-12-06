package dk.blitzen.overvaagnav.ui.map

import dk.blitzen.overvaagnav.BuildConfig
import okhttp3.OkHttpClient
import org.maplibre.android.module.http.HttpRequestUtil
import java.util.concurrent.atomic.AtomicBoolean

/**
 * HTTP-klient til kortfliser fra OpenFreeMap. OpenFreeMap beder om en unik User-Agent, og vi sender
 * bevidst kun appnavn og version, ingen enhedsoplysninger. Ingen logning.
 */
internal object MapTileHttp {
    private val installed = AtomicBoolean(false)

    fun install() {
        if (!installed.compareAndSet(false, true)) return
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", "OvervaagNav-Android/${BuildConfig.VERSION_NAME}")
                        .build(),
                )
            }
            .build()
        HttpRequestUtil.setOkHttpClient(client)
    }
}
