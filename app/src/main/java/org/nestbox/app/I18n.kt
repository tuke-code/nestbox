package org.nestbox.app

/** The app's own language setting (设置 → App language / 应用语言), like all other UI. */
private fun chosenChinese(): Boolean {
    val ctx = runCatching {
        Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? android.content.Context
    }.getOrNull()
    if (ctx != null) return AppLanguageStore.effective(ctx) == AppLanguage.Chinese
    return java.util.Locale.getDefault().language.startsWith("zh")
}

/** Chinese for the app's chosen language (or a Chinese system), English otherwise. */
fun hs(zh: String, en: String): String = if (chosenChinese()) zh else en
