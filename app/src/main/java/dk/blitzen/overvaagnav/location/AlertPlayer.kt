package dk.blitzen.overvaagnav.location

import android.content.Context
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.LocaleList
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dk.blitzen.overvaagnav.R
import dk.blitzen.overvaagnav.domain.model.Category
import dk.blitzen.overvaagnav.domain.model.ProximityAlert
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** Afspiller en advarsel. Interface, så nærhedsmotoren kan testes uden lyd. */
interface AlertAnnouncer {
    fun announce(alert: ProximityAlert)
}

/**
 * Talebesked på appens sprog (fx "Nummerpladescanner om 250 meter") via telefonens egen
 * tekst-til-tale. Er TTS ikke tilgængelig, afspilles et kort lydsignal i stedet. Anden lyd (musik,
 * navigation) dæmpes kortvarigt.
 */
@Singleton
class AlertPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
) : AlertAnnouncer {

    private val audioManager = ContextCompat.getSystemService(context, AudioManager::class.java)
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsFailed = false
    private var ttsLocale: Locale? = null
    private var pending: String? = null

    private val speechAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    // minSdk 26, så platformens AudioFocusRequest kan bruges direkte.
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(speechAttributes)
        .setOnAudioFocusChangeListener { }
        .build()

    @Synchronized
    override fun announce(alert: ProximityAlert) {
        val localized = localizedContext()
        val meters = (alert.distanceMeters / 50.0).roundToInt().coerceAtLeast(1) * 50
        val text = localized.getString(R.string.alert_speech, localized.getString(alert.point.category.speechRes()), meters)

        if (ttsFailed) {
            beep()
            return
        }
        val engine = tts
        if (engine == null) {
            pending = text
            initTts()
            return
        }
        if (!ttsReady) {
            pending = text
            return
        }
        speak(engine, text, localized.resources.configuration.locales[0])
    }

    private fun initTts() {
        tts = TextToSpeech(context) { status ->
            synchronized(this) {
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.setAudioAttributes(speechAttributes)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) = abandonFocus()

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) = abandonFocus()
                    })
                    pending?.let { text ->
                        pending = null
                        tts?.let { speak(it, text, localizedContext().resources.configuration.locales[0]) }
                    }
                } else {
                    ttsFailed = true
                    pending?.let { pending = null; beep() }
                }
            }
        }
    }

    private fun speak(engine: TextToSpeech, text: String, locale: Locale) {
        if (ttsLocale != locale) {
            val result = engine.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                // Sprogpakken mangler: brug lydsignal frem for forkert udtale på et andet sprog.
                beep()
                return
            }
            ttsLocale = locale
        }
        audioManager?.requestAudioFocus(focusRequest)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), UUID.randomUUID().toString())
    }

    private fun abandonFocus() {
        audioManager?.abandonAudioFocusRequest(focusRequest)
    }

    private fun beep() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 500)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, 800)
        }
    }

    /** Context med appens valgte sprog. Nødvendigt på Android 8–12, hvor en service ellers bruger systemsproget. */
    private fun localizedContext(): Context {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        if (appLocales.isEmpty) return context
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags(appLocales.toLanguageTags()))
        return context.createConfigurationContext(config)
    }
}

private fun Category.speechRes(): Int = when (this) {
    Category.ANPR -> R.string.speech_anpr
    Category.CCTV -> R.string.speech_cctv
    Category.WIFI_BT -> R.string.speech_wifi_bt
    Category.BIOMETRIC -> R.string.speech_biometric
    Category.ACOUSTIC -> R.string.speech_acoustic
}
