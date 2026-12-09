package com.example.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import java.util.Locale

/**
 * Application display language preference persisted in local DataStore.
 */
enum class AppLanguage {
    SYSTEM,
    ZH,
    EN;

    fun isEnglish(systemLocale: Locale = Locale.getDefault()): Boolean = when (this) {
        EN -> true
        ZH -> false
        SYSTEM -> !systemLocale.language.equals("zh", ignoreCase = true)
    }
}

val LocalAppLanguage = compositionLocalOf { AppLanguage.SYSTEM }
val LocalIsEnglish = compositionLocalOf { false }

/**
 * Lightweight inline bilingual helper that reacts instantaneously to Settings language changes
 * without recreating the Activity or interrupting the 3D WebGL stage.
 */
@Composable
@ReadOnlyComposable
fun tr(zh: String, en: String): String = if (LocalIsEnglish.current) en else zh
