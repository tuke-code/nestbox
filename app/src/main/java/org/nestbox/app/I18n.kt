package org.nestbox.app

/** Chinese for a Chinese phone, English otherwise (the hover menu's own strings). */
fun hs(zh: String, en: String): String =
    if (java.util.Locale.getDefault().language.startsWith("zh")) zh else en
