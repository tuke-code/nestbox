package org.nestbox.app

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import java.util.Locale

/** Language of Nestbox's own interface. */
enum class AppLanguage { System, Chinese, English }

/** Stores the app language in its own shared preferences (not per virtual phone). */
object AppLanguageStore {
    private const val PREFS = "app-settings"
    private const val KEY = "language"

    fun get(context: Context): AppLanguage {
        val value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return runCatching { AppLanguage.valueOf(value.orEmpty()) }.getOrDefault(AppLanguage.System)
    }

    fun set(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, language.name).apply()
    }

    /** The concrete language in use: System resolves to Chinese or English. */
    fun effective(context: Context): AppLanguage {
        val chosen = get(context)
        if (chosen != AppLanguage.System) return chosen
        return if (Resources.getSystem().configuration.locales[0].language.startsWith("zh")) {
            AppLanguage.Chinese
        } else {
            AppLanguage.English
        }
    }

    /** The context's resources in the chosen language; follow-system is left as Android made it. */
    fun wrap(context: Context): Context {
        val locale = when (get(context)) {
            AppLanguage.System -> return context
            AppLanguage.Chinese -> Locale.SIMPLIFIED_CHINESE
            AppLanguage.English -> Locale.ENGLISH
        }
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        return context.createConfigurationContext(configuration)
    }

    /** True when an Activity made before the language changed needs to be recreated. */
    fun needsRecreate(context: Context): Boolean {
        val actual = context.resources.configuration.locales[0].language
        val expected = when (get(context)) {
            AppLanguage.System -> Resources.getSystem().configuration.locales[0].language
            AppLanguage.Chinese -> "zh"
            AppLanguage.English -> "en"
        }
        return actual != expected
    }
}

fun Context.appLocalized(): Context = AppLanguageStore.wrap(this)

fun Context.appString(@StringRes id: Int, vararg args: Any): String = appLocalized().getString(id, *args)

/** An Activity from before a language change rebuilds itself once it is resumed again. */
fun Activity.recreateIfLanguageChanged(): Boolean {
    if (!AppLanguageStore.needsRecreate(this)) return false
    recreate()
    return true
}
