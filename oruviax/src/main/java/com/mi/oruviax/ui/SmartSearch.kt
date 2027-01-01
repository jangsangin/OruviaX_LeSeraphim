package com.mi.oruviax.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.icu.text.Transliterator
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.mi.oruviax.seraphim.seraphimLauncherSearchTargets
import com.mi.oruviax.seraphim.seraphimSettingsSearchTargets
import com.mi.oruviax.seraphim.seraphimSearchTargets
import com.mi.oruviax.ui.navigation.Page
import com.mi.oruviax.ui.systemui.SystemUiSearch
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class SmartTarget(
    val feature: ONextBoxFeature, val title: Int, val page: Page,
    val group: Int? = null, val summary: Int? = null, val aliases: String = "", val parent: Int? = null,
    val titleArg: String? = null, val anchor: Int = title, val optionLabels: List<Int> = emptyList(),
) {
    val isScope get() = title == feature.title
    fun label(resources: Resources) = if (titleArg == null) resources.getString(title) else resources.getString(title, titleArg)
}

internal val smartTargetsByTitle by lazy {
    (scopedSearchTargets() + launcherSmartTargets + seraphimSearchTargets + seraphimLauncherSearchTargets +
        seraphimSettingsSearchTargets).associateBy { it.title }
}

private val alternateRows by lazy {
    buildMap {
        for ((row, names) in launcherAlternateTitles) for (name in names) put(name, row)
        for (target in smartTargetsByTitle.values) {
            if (target.feature != ONextBoxFeature.Desktop) target.group?.let { putIfAbsent(it, target.title) }
        }
    }
}

internal fun searchTarget(title: Int): SmartTarget? =
    smartTargetsByTitle[title] ?: smartTargetsByTitle[alternateRows[title]]

/** Build from the app's supported locales, independent of the language currently used to display the results. */
internal class SmartSearchIndex(context: Context) {
    private val vocabulary = SearchVocabulary(smartSynonyms)
    private val simplified = runCatching { Transliterator.getInstance("Traditional-Simplified") }.getOrNull()
    private val index: Map<SmartTarget, SearchFields>
    private val scopes: Map<ONextBoxFeature, SearchFields>

    init {
        val locales = AppLanguage.entries.filter { it != AppLanguage.System }.associateWith { language ->
            val config = Configuration().apply { setLocale(Locale.forLanguageTag(language.tag)) }
            context.createConfigurationContext(config).resources
        }
        val chinese = locales.getValue(AppLanguage.SimplifiedChinese)
        val pin = runCatching { Transliterator.getInstance("Han-Latin") }.getOrNull()
        val translations = mutableMapOf<Int, List<String>>()
        fun strings(id: Int) = translations.getOrPut(id) { locales.values.map { it.getString(id) }.distinct() }
        fun pinyin(phrases: List<String>) = buildSet {
            if (pin == null) return@buildSet
            for (phrase in phrases) {
                if (phrase.length !in 2..18 || phrase.none { it in '一'..'鿿' }) continue
                val words = searchText(pin.transliterate(phrase)).split(' ')
                add(words.joinToString(""))
                if (words.size >= 3) add(words.joinToString("") { it.take(1) })
            }
        }
        val entries = FeatureTile.previews.map { tile ->
            val feature = checkNotNull(tile.feature)
            SmartTarget(feature, tile.title, tile.destination, aliases = scopeSearchTerms[feature].orEmpty())
        } + smartTargetsByTitle.values + SystemUiSearch.variants
        index = entries.associateWith { target ->
            val aliases = target.aliases.split('|').filter { it.isNotBlank() }
            val alternate = launcherAlternateTitles[target.title].orEmpty() + target.optionLabels
            val labels = listOf(target.label(chinese)) + alternate.map { chinese.getString(it) }
            val extra = if (target.isScope) target.feature.packages.toList() else emptyList()
            SearchFields(
                titles = if (target.titleArg == null) strings(target.title) else locales.values.map(target::label).distinct(),
                aliases = aliases + extra + alternate.flatMap(::strings),
                descriptions = listOfNotNull(target.summary, target.group).flatMap(::strings),
                phonetic = pinyin(labels + aliases),
            )
        }
        scopes = index.entries.filter { it.key.isScope }.associate { it.key.feature to it.value }
    }

    fun search(input: String): List<SmartTarget> {
        if (input.length !in 2..128) return emptyList()
        val raw = searchText(input)
        if (raw.length < 2) return emptyList()
        val simple = if (simplified != null && raw.any { it in '一'..'鿿' }) {
            synchronized(simplified) { simplified.transliterate(raw) }
        } else raw
        val queries = vocabulary.variants(raw, simple)
        val mentioned = scopes.filterValues { fields -> queries.any(fields::mentioned) }
        val ranked = index.mapNotNull { (target, fields) ->
            val scope = if (target.isScope) null else mentioned[target.feature]
            val score = queries.maxOf { fields.score(it, scope, target.isScope) }
            // Keep translated names of preview-only tiles searchable, but never recommend
            // an empty page on the strength of a partial or approximate match.
            if (target.isScope && target.feature !in scopeSearchTerms && score < 130) return@mapNotNull null
            if (score == 0) null else target to score + (if (scope != null) 24 else 0)
        }.sortedByDescending { it.second }
        val best = ranked.firstOrNull()?.second ?: return emptyList()
        return ranked.takeWhile { it.second >= best - 32 }.map { it.first }
    }
}

// Only the immutable index survives recreation. No Context, selected UI language or user query is cached.
private object SearchCache {
    private var index: SmartSearchIndex? = null
    @Synchronized fun get(context: Context) = index ?: SmartSearchIndex(context).also { index = it }
}

@Composable
internal fun smartResults(query: String, active: Boolean): List<SmartTarget>? {
    val context = LocalContext.current.applicationContext
    val index by produceState<SmartSearchIndex?>(null, active, context) {
        if (active) value = withContext(Dispatchers.Default) { SearchCache.get(context) }
    }
    if (query.length !in 2..128) return emptyList()
    val ready = index ?: return null
    // Never display the previous query's suggestions while the next batch is in flight.
    val results by key(ready, query) {
        produceState<List<SmartTarget>?>(null) {
            value = withContext(Dispatchers.Default) { ready.search(query) }
        }
    }
    return results
}
