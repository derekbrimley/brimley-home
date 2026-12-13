package home.brimley.ui

import home.brimley.model.CatalogItem
import home.brimley.model.HomeMovie
import home.brimley.model.HomeMovieShelf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchSearchTest {
    private fun item(title: String, shelf: String = "movies") = CatalogItem(title, shelf, title, "disney", "Disney+")

    @Test fun startOfAnyWordMatches() {
        assertTrue(WatchSearch.matches("Frozen II", "fro"))
        assertTrue(WatchSearch.matches("The Lion King", "lion"))
        assertTrue(WatchSearch.matches("The Lion King", "KI"))
        assertFalse(WatchSearch.matches("The Lion King", "ion"))
    }

    @Test fun everyWordOfTheQueryHasToMatch() {
        assertTrue(WatchSearch.matches("Toy Story 3", "toy st"))
        assertTrue(WatchSearch.matches("Toy Story 3", "story toy"))
        assertFalse(WatchSearch.matches("Toy Story 3", "toy cars"))
    }

    @Test fun punctuationAccentsAndSpacesDontCount() {
        assertTrue(WatchSearch.matches("Spider-Man: Into the Spider-Verse", "spiderman"))
        assertTrue(WatchSearch.matches("Pokémon", "pokemon"))
        assertTrue(WatchSearch.matches("Bluey's Big Play", "blueys"))
        assertTrue(WatchSearch.matches("Anything", "   "))
    }

    @Test fun filterKeepsShelfOrderAndDropsEmptyHomeMovieShelves() {
        val catalog = listOf(item("Bluey", "shows"), item("Moana"), item("Blue's Clues", "shows"))
        val movies = listOf(
            HomeMovieShelf("Holland", listOf(HomeMovie("a", "Blueberry picking", "v"))),
            HomeMovieShelf("Zo", listOf(HomeMovie("b", "First steps", "v"))),
        )
        val r = WatchSearch.filter(catalog, movies, "blue")
        assertEquals(listOf("Bluey", "Blue's Clues"), r.catalog.map { it.title })
        assertEquals(listOf("Holland"), r.homeMovies.map { it.name })
        assertFalse(r.isEmpty)
        assertTrue(WatchSearch.filter(catalog, movies, "xyz").isEmpty)
    }

    @Test fun onlyLettersThatStillFindSomethingAreOffered() {
        val titles = listOf("Bluey", "Bambi", "Moana")
        assertEquals(setOf('B', 'M'), WatchSearch.nextLetters(titles, ""))
        assertEquals(setOf('A', 'L'), WatchSearch.nextLetters(titles, "b"))
        assertEquals(setOf('M'), WatchSearch.nextLetters(titles, "ba"))
        // After a space the next word has to start a word of the same title
        // (B, P), or carry on the title run together ("bluey s" → Bluey's).
        assertEquals(setOf('B', 'P', 'S'), WatchSearch.nextLetters(listOf("Bluey's Big Play", "Moana"), "bluey "))
    }
}
