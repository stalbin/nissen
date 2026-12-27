package app.nissen

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Språkval i appen. Tom kod betyder telefonens språk.
 * Valet sparas och läggs på aktivitetens resurser i attachBaseContext.
 */
object AppLanguage {
    /** Språken med sitt eget namn, i samma ordning som i texter.json. */
    val ALL = listOf(
        "sv" to "Svenska", "en" to "English", "nb" to "Norsk bokmål", "nn" to "Norsk nynorsk",
        "da" to "Dansk", "is" to "Íslenska", "fi" to "Suomi", "de" to "Deutsch",
        "fr" to "Français", "it" to "Italiano", "es" to "Español", "pt" to "Português",
        "nl" to "Nederlands", "pl" to "Polski", "cs" to "Čeština", "hu" to "Magyar",
        "uk" to "Українська", "tr" to "Türkçe",
    )

    private fun prefs(c: Context) = c.getSharedPreferences("nissen", Context.MODE_PRIVATE)

    fun get(c: Context): String = prefs(c).getString("lang", "") ?: ""

    fun set(c: Context, code: String) {
        prefs(c).edit().putString("lang", code).commit()
    }

    fun wrap(base: Context): Context {
        val code = get(base)
        if (code.isEmpty()) return base
        val locale = Locale.forLanguageTag(code)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}
