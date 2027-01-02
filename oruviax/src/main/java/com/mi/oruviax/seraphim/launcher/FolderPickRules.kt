package com.mi.oruviax.seraphim.launcher

/** What the app list of a folder offers. Pure, so that it can be tested without a launcher. */
internal object FolderPickRules {
    /** An app and where its icon is now. [K] tells apps apart, clones included. */
    class Entry<K, P>(val key: K, val label: String, val place: P)

    /** The page of an open folder with the newest of its [items], counted from 0. */
    fun lastPage(items: Int, perPage: Int): Int = if (perPage <= 0) 0 else maxOf(0, items - 1) / perPage

    /**
     * Each app once, by name. [home] comes before [drawer], because an icon that is already on the home screen is
     * moved instead of copied. Apps in [taken] (in this folder, or in an icon that cannot be moved) are left out.
     */
    fun <K, P> offer(
        home: List<Entry<K, P>>, drawer: List<Entry<K, P>>, taken: Set<K>, names: Comparator<in String>,
    ): List<Entry<K, P>> = (home + drawer)
        .filter { it.key !in taken && it.label.isNotBlank() }
        .distinctBy { it.key }
        .sortedWith { a, b -> names.compare(a.label, b.label) }
}
