package com.mozammil.verieon.domain.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Playlist file parsers (fix/privacy-backup): m3u, csv, Spotify
 * export JSON. Pure functions — plain JVM tests, no Android.
 */
class PlaylistFileImportTest {

    @Test
    fun `m3u parses EXTINF artist-title and bare paths`() {
        val text = """
            #EXTM3U
            #EXTINF:231,Queen - Bohemian Rhapsody
            /music/queen - bohemian.mp3
            #EXTINF:200,Just A Title
            https://music.youtube.com/watch?v=dQw4w9WgXcQ
            plain-song.mp3
        """.trimIndent()
        val parsed = PlaylistFileImport.parseM3u(text, "Test")
        assertEquals("Test", parsed.name)
        assertEquals(3, parsed.songs.size)
        assertEquals("Bohemian Rhapsody", parsed.songs[0].title)
        assertEquals("Queen", parsed.songs[0].artist)
        assertNull(parsed.songs[0].videoId)
        assertEquals("Just A Title", parsed.songs[1].title)
        assertEquals("dQw4w9WgXcQ", parsed.songs[1].videoId)
        assertEquals("plain-song", parsed.songs[2].title)
    }

    @Test
    fun `m3u keeps a youtube shorts id without a search`() {
        val text = "#EXTINF:30,Artist - Short\nhttps://www.youtube.com/shorts/dQw4w9WgXcQ\n"
        val parsed = PlaylistFileImport.parseM3u(text, "Shorts")
        assertEquals("dQw4w9WgXcQ", parsed.songs[0].videoId)
    }

    @Test
    fun `splitArtistTitle without a dash keeps the whole title`() {
        assertEquals("" to "Lonely Song", PlaylistFileImport.splitArtistTitle("Lonely Song"))
        assertEquals("A" to "B", PlaylistFileImport.splitArtistTitle("A - B"))
    }

    @Test
    fun `csv parses a header by column name`() {
        val text = "artist,title,album\nQueen,Bohemian Rhapsody,A Night at the Opera\n"
        val parsed = PlaylistFileImport.parseCsv(text, "CSV")
        assertEquals(1, parsed.songs.size)
        assertEquals("Bohemian Rhapsody", parsed.songs[0].title)
        assertEquals("Queen", parsed.songs[0].artist)
        assertEquals("A Night at the Opera", parsed.songs[0].album)
    }

    @Test
    fun `csv handles quoted commas and positional columns`() {
        // No header: first column is the title, second the artist —
        // the quotes only stop the embedded commas splitting cells.
        val text = "\"The Sound, Of Silence\",\"Simon, Paul\"\n\"A\",\"B\"\n"
        val parsed = PlaylistFileImport.parseCsv(text, "CSV")
        assertEquals(2, parsed.songs.size)
        assertEquals("The Sound, Of Silence", parsed.songs[0].title)
        assertEquals("Simon, Paul", parsed.songs[0].artist)
        assertEquals("A", parsed.songs[1].title)
        assertEquals("B", parsed.songs[1].artist)
    }

    @Test
    fun `csv skips a blank title row`() {
        val text = "title,artist\n,No One\nReal Song,Someone\n"
        val parsed = PlaylistFileImport.parseCsv(text, "CSV")
        assertEquals(1, parsed.songs.size)
        assertEquals("Real Song", parsed.songs[0].title)
    }

    @Test
    fun `spotify export parses the real download-your-data shape`() {
        val text = """
            {"playlists": [
              {"name": "Road Trip", "items": [
                {"track": {"trackName": "Song One", "artistName": "Artist A", "albumName": "Album X"}},
                {"track": {"trackName": "Song Two", "artistName": "Artist B", "albumName": "Album Y"}}
              ]},
              {"name": "Empty List", "items": []}
            ]}
        """.trimIndent()
        val parsed = PlaylistFileImport.parseSpotifyExport(text, "Fallback")
        assertEquals(1, parsed.size) // the empty playlist is dropped
        assertEquals("Road Trip", parsed[0].name)
        assertEquals(2, parsed[0].songs.size)
        assertEquals("Song One", parsed[0].songs[0].title)
        assertEquals("Artist A", parsed[0].songs[0].artist)
        assertEquals("Album X", parsed[0].songs[0].album)
    }

    @Test
    fun `spotify export accepts a flat track list`() {
        val text = """[{"trackName": "Solo", "artistName": "One"}]"""
        val parsed = PlaylistFileImport.parseSpotifyExport(text, "Flat")
        assertEquals(1, parsed.size)
        assertEquals("Flat", parsed[0].name)
        assertEquals("Solo", parsed[0].songs[0].title)
    }

    @Test
    fun `spotify export rejects garbage`() {
        assertTrue(PlaylistFileImport.parseSpotifyExport("not json", "X").isEmpty())
        assertTrue(PlaylistFileImport.parseSpotifyExport("{}", "X").isEmpty())
    }

    @Test
    fun `extractYoutubeVideoId handles watch and youtu-be`() {
        assertEquals(
            "dQw4w9WgXcQ",
            PlaylistFileImport.extractYoutubeVideoId(
                "https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=xyz",
            ),
        )
        assertEquals(
            "dQw4w9WgXcQ",
            PlaylistFileImport.extractYoutubeVideoId("https://youtu.be/dQw4w9WgXcQ"),
        )
        assertNull(PlaylistFileImport.extractYoutubeVideoId("/music/song.mp3"))
    }
}
