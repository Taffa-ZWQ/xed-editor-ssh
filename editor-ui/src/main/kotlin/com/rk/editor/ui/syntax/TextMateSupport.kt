package com.rk.editor.ui.syntax

import android.content.Context
import android.content.res.AssetManager
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver
import java.io.ByteArrayInputStream
import org.eclipse.tm4e.core.internal.theme.Theme
import org.eclipse.tm4e.core.registry.IThemeSource

/**
 * Lazily wires up TextMate grammars and themes from `assets/textmate`.
 *
 * [ensureLoaded] performs file IO and regex compilation, so it must run on a background thread. Every failure degrades to
 * plain text instead of crashing.
 */
internal object TextMateSupport {
    private const val GRAMMAR_INDEX: String = "textmate/languages.json"
    private const val DARK_THEME_FILE: String = "textmate/vscode-dark-plus.json"
    private const val LIGHT_THEME_FILE: String = "textmate/vscode-light-plus.json"

    private val lock = Any()

    @Volatile private var loaded: Boolean = false

    private var darkTheme: ThemeModel? = null
    private var lightTheme: ThemeModel? = null

    /** Loads grammars and both themes once. Returns false when anything failed. */
    fun ensureLoaded(context: Context): Boolean {
        if (loaded) return true

        synchronized(lock) {
            if (loaded) return true

            val ok =
                runCatching {
                        val assets = context.applicationContext.assets
                        FileProviderRegistry.getInstance().addFileProvider(AssetsFileResolver(assets))
                        GrammarRegistry.getInstance().loadGrammars(GRAMMAR_INDEX)
                        darkTheme = readTheme(assets, DARK_THEME_FILE)
                        lightTheme = readTheme(assets, LIGHT_THEME_FILE)
                        true
                    }
                    .getOrDefault(false)

            loaded = ok
            return ok
        }
    }

    /**
     * Makes [dark] the active TextMate theme and returns it.
     *
     * The returned [Theme] is what token colours are resolved against, so callers must hand it to their colour scheme.
     */
    fun applyTheme(dark: Boolean): Theme? {
        if (!loaded) return null
        val model = (if (dark) darkTheme else lightTheme) ?: return null
        runCatching { ThemeRegistry.getInstance().setTheme(model) }
        return runCatching { model.theme }.getOrNull()
    }

    /** Builds a language for [scope], or null when the grammar is missing. */
    fun createLanguage(scope: String): TextMateLanguage? =
        runCatching { TextMateLanguage.create(scope, false) }.getOrNull()

    private fun readTheme(assets: AssetManager, fileName: String): ThemeModel {
        val bytes = assets.open(fileName).use { it.readBytes() }
        val baseName = fileName.substringAfterLast('/')
        val source = IThemeSource.fromInputStream(ByteArrayInputStream(bytes), baseName, null)
        val model = ThemeModel(source)
        ThemeRegistry.getInstance().loadTheme(model, false)
        return model
    }
}
