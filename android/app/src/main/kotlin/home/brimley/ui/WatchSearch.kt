package home.brimley.ui

import home.brimley.model.CatalogItem
import home.brimley.model.HomeMovieShelf
import java.text.Normalizer

// Search on the Watch page. Nothing on the tablet asks for typing, so the
// query is built from the page's own letter keys; this is the matching behind
// them, kept free of Compose so it can be tested.
//
// A title matches when every word of the query starts a word of the title
// ("fro" finds Frozen, "toy st" finds Toy Story), or when the query run
// together starts the title run together ("spiderman" finds Spider-Man).
// Case, accents and punctuation don't count.
object WatchSearch {
    const val LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"

    fun words(text: String): List<String> {
        val plain = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return plain.lowercase().replace("'", "").replace("’", "")
            .split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    }

    fun matches(title: String, query: String): Boolean {
        val q = words(query)
        if (q.isEmpty()) return true
        val t = words(title)
        if (q.all { qw -> t.any { it.startsWith(qw) } }) return true
        return t.joinToString("").startsWith(q.joinToString(""))
    }

    data class Results(val catalog: List<CatalogItem>, val homeMovies: List<HomeMovieShelf>) {
        val isEmpty get() = catalog.isEmpty() && homeMovies.all { it.movies.isEmpty() }
    }

    // The shelves cut down to what matches; a shelf with nothing left is dropped.
    fun filter(catalog: List<CatalogItem>, homeMovies: List<HomeMovieShelf>, query: String): Results {
        if (words(query).isEmpty()) return Results(catalog, homeMovies)
        return Results(
            catalog.filter { matches(it.title, query) },
            homeMovies.map { s -> s.copy(movies = s.movies.filter { matches(it.title, query) }) }.filter { it.movies.isNotEmpty() },
        )
    }

    // The letters that would still find something if tapped next. The rest
    // are shown hollow and do nothing, so a kid never spells their way into
    // an empty page.
    fun nextLetters(titles: List<String>, query: String): Set<Char> =
        LETTERS.filter { c -> titles.any { matches(it, query + c) } }.toSet()
}
