package app.homeplay

import androidx.compose.material.icons.filled.Home
import app.homeplay.R
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.MusicNote
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.media3.exoplayer.ExoPlayer
import app.homeplay.data.Abs
import app.homeplay.data.AbsChapter
import app.homeplay.data.AbsDetail
import app.homeplay.data.AbsEpisode
import app.homeplay.data.AbsEpisodeRef
import app.homeplay.data.AbsItem
import app.homeplay.data.AbsLibrary
import app.homeplay.data.AbsSeries
import app.homeplay.data.AbsShelf
import app.homeplay.data.AbsTrack
import app.homeplay.data.Album
import app.homeplay.data.Playlist
import app.homeplay.data.Prefs
import app.homeplay.data.ServerProgress
import app.homeplay.data.Song
import app.homeplay.playback.Playback
import app.homeplay.ui.AlbumScreen
import app.homeplay.ui.BookScreen
import app.homeplay.ui.BooksHome
import app.homeplay.ui.BooksHomeData
import app.homeplay.ui.HomeplayTheme
import app.homeplay.ui.LoadCache
import app.homeplay.ui.LocalNav
import app.homeplay.ui.MiniPlayer
import app.homeplay.ui.MusicHome
import app.homeplay.ui.MusicHomeData
import app.homeplay.ui.Nav
import app.homeplay.ui.NowPlaying
import app.homeplay.ui.PodcastHomeData
import app.homeplay.ui.PodcastsHome
import app.homeplay.ui.SettingsScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.request.ImageResult
import coil.request.SuccessResult
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders the main screens with sample data and saves PNGs to build/shots, to check the design. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-night-xxhdpi")
abstract class ScreenshotTest(private val shard: Int) {
    /** The pictures are split between three classes, so they can be drawn side by side. */
    @get:Rule(order = -1)
    val split = org.junit.rules.TestRule { base, desc ->
        object : org.junit.runners.model.Statement() {
            override fun evaluate() {
                if (shard >= 0) org.junit.Assume.assumeTrue((desc.methodName.hashCode() and 0x7fffffff) % 3 == shard)
                else org.junit.Assume.assumeTrue(desc.methodName.startsWith("travel_"))
                base.evaluate()
            }
        }
    }

    @get:Rule
    val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val palette = listOf(
        0xFF8E2DE2.toInt() to 0xFF4A00E0.toInt(),
        0xFFF7971E.toInt() to 0xFFB33F00.toInt(),
        0xFF11998E.toInt() to 0xFF0B4F44.toInt(),
        0xFFEE0979.toInt() to 0xFF5B0E2D.toInt(),
        0xFF2193B0.toInt() to 0xFF0F3443.toInt(),
        0xFFC6A15B.toInt() to 0xFF3E2C12.toInt(),
        0xFF614385.toInt() to 0xFF516395.toInt(),
        0xFFE65C00.toInt() to 0xFF6B1D00.toInt(),
    )

    private fun art(key: String): Bitmap {
        val (a, b) = palette[(key.hashCode() and 0x7fffffff) % palette.size]
        val bmp = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 300f, 300f, a, b, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, 300f, 300f, p)
        val ring = Paint().apply { color = 0x33FFFFFF; style = Paint.Style.STROKE; strokeWidth = 18f; isAntiAlias = true }
        c.drawCircle(220f, 90f, 60f, ring)
        return bmp
    }

    /** A made-up person in front of a striped wall, so the bend in the photo is easy to see. */
    private fun portrait(): Bitmap {
        val bmp = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        fun fill(col: Long) = Paint().apply { color = col.toInt(); isAntiAlias = true }
        c.drawColor(0xFFB9653A.toInt())
        for (i in 0 until 12) c.drawRect(i * 50f, 0f, i * 50f + 22f, 600f, fill(0xFF9C4D2A))
        c.drawCircle(110f, 120f, 55f, fill(0xFFF2C265))
        c.drawRoundRect(110f, 430f, 490f, 760f, 120f, 120f, fill(0xFF22384F))
        c.drawRoundRect(255f, 340f, 345f, 480f, 40f, 40f, fill(0xFFC98F6B))
        c.drawOval(190f, 90f, 410f, 330f, fill(0xFF2B1B14))
        c.drawOval(205f, 130f, 395f, 395f, fill(0xFFE0A982))
        c.drawCircle(262f, 245f, 11f, fill(0xFF2B1B14)); c.drawCircle(338f, 245f, 11f, fill(0xFF2B1B14))
        c.drawRoundRect(265f, 322f, 335f, 332f, 5f, 5f, fill(0xFF8C4A3A))
        return bmp
    }

    @Before
    fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        Prefs.init(ctx)
        Prefs.ndUrl = "http://127.0.0.1:9"; Prefs.ndUser = "me"; Prefs.ndPass = "x"
        Prefs.absUrl = "http://127.0.0.1:9"; Prefs.absUser = "me"; Prefs.absPass = "x"; Prefs.absToken = "x"
        Prefs.bookLibraryId = "lib1"; Prefs.podcastLibraryId = "pod1"
        Coil.setImageLoader(
            ImageLoader.Builder(ctx).components {
                add(object : Interceptor {
                    override suspend fun intercept(chain: Interceptor.Chain): ImageResult =
                        if ("nophoto" in chain.request.data.toString()) coil.request.ErrorResult(null, chain.request, java.io.IOException("404"))
                        else if (Regex("/authors/|id=ar1&").containsMatchIn(chain.request.data.toString())) SuccessResult(BitmapDrawable(ctx.resources, portrait()), chain.request, DataSource.MEMORY)
                        else SuccessResult(BitmapDrawable(ctx.resources, art(chain.request.data.toString().substringBefore("?width").substringBefore("&size"))), chain.request, DataSource.MEMORY)
                })
            }.build()
        )
        seed()
    }

    protected val books = listOf(
        AbsItem("b1", "Project Hail Mary", "Andy Weir", 58000.0, false, libraryId = "lib1"),
        AbsItem("b2", "The Way of Kings", "Brandon Sanderson", 163000.0, false, "The Stormlight Archive #1", "lib1"),
        AbsItem("b3", "Dune", "Frank Herbert", 76000.0, false, libraryId = "lib1"),
        AbsItem("b4", "Leviathan Wakes", "James S. A. Corey", 72000.0, false, "The Expanse #1", "lib1"),
        AbsItem("b5", "Piranesi", "Susanna Clarke", 30000.0, false, libraryId = "lib1"),
        AbsItem("b6", "The Hobbit", "J. R. R. Tolkien", 40000.0, false, libraryId = "lib1"),
    )

    private val detail = AbsDetail(
        item = books[0].copy(series = ""),
        description = "<p>Ryland Grace is the sole survivor on a desperate, last-chance mission, and if he fails, humanity and the earth itself will perish.</p>",
        narrator = "Ray Porter",
        year = "2021",
        genres = listOf("Science Fiction", "Adventure", "Humor"),
        tracks = listOf(AbsTrack("1", "m4b", 58000.0, 0.0)),
        chapters = (0 until 14).map { AbsChapter(it * 4100.0, (it + 1) * 4100.0, "Chapter ${it + 1}") },
        episodes = emptyList(),
    )

    protected val albums = listOf(
        Album("a1", "Random Access Memories", "Daft Punk", "ar1", "c1", 13, 2013, "Electronic", 4500),
        Album("a2", "In Rainbows", "Radiohead", "ar2", "c2", 10, 2007, "Alternative", 2600),
        Album("a3", "Blonde", "Frank Ocean", "ar3", "c3", 17, 2016, "R&B", 3600),
        Album("a4", "Currents", "Tame Impala", "ar4", "c4", 13, 2015, "Psychedelic", 3100),
        Album("a5", "Rumours", "Fleetwood Mac", "ar5", "c5", 11, 1977, "Rock", 2400),
    )

    protected val songs = listOf(
        "Give Life Back to Music", "The Game of Love", "Giorgio by Moroder", "Within", "Instant Crush",
        "Lose Yourself to Dance", "Touch", "Get Lucky", "Beyond",
    ).mapIndexed { i, t -> Song("s$i", t, "Daft Punk", "Random Access Memories", "a1", "c1", 240 + i * 17, i + 1) }

    private fun seed() {
        Abs.progress = mapOf(
            "b1" to ServerProgress(23000.0, 0.4, 1, false),
            "b2" to ServerProgress(40000.0, 0.25, 1, false),
            "b6" to ServerProgress(40000.0, 1.0, 1, true),
        )
        Abs.details["b1"] = detail
        if (app.homeplay.data.WantToRead.items.isEmpty()) {
            app.homeplay.data.WantToRead.toggle(books[4]); app.homeplay.data.WantToRead.toggle(books[2])
        }
        LoadCache.put("music-home", MusicHomeData(albums, albums.reversed(), albums.shuffled(java.util.Random(3)), albums, listOf(Playlist("p1", "Driving", 42, "pc1", 9000), Playlist("p2", "Chill", 30, "pc2", 6000))))
        LoadCache.put("libs-book", listOf(AbsLibrary("lib1", "Audiobooks", "book")))
        LoadCache.put(
            "books-home-lib1",
            BooksHomeData(
                listOf(
                    AbsShelf("continue-listening", "Continue Listening", items = books.take(2)),
                    AbsShelf("continue-series", "Continue Series", series = listOf(AbsSeries("s1", "The Expanse", listOf(books[3])), AbsSeries("s2", "The Stormlight Archive", listOf(books[1])))),
                    AbsShelf("recently-added", "Recently Added", items = books.drop(2)),
                    AbsShelf("recommended", "Recommended", items = books.reversed()),
                ),
                listOf("Fantasy", "Science Fiction", "Thriller", "Classics", "Non-fiction"),
            ),
        )
        LoadCache.put("book-b1", detail to ServerProgress(23000.0, 0.4, 1, false))
        LoadCache.put("album-a1", songs)
        val pod = AbsItem("pc1", "The Daily Tech", "Tech Media", 0.0, true, libraryId = "pod1")
        LoadCache.put("libs-podcast", listOf(AbsLibrary("pod1", "Podcasts", "podcast")))
        LoadCache.put(
            "pod-home-pod1",
            PodcastHomeData(
                listOf(AbsShelf("continue-listening", "Continue Listening", episodes = listOf(AbsEpisodeRef(pod, AbsEpisode("e1", "Inside the new chips", "1", "mp3", 2400.0, 0))))),
                listOf(pod, pod.copy(id = "pc2", title = "History Hour"), pod.copy(id = "pc3", title = "Science Weekly")),
                listOf(
                    AbsEpisodeRef(pod.copy(id = "pc2", title = "History Hour"), AbsEpisode("e2", "The fall of Rome, part 3", "2", "mp3", 3100.0, 0)),
                    AbsEpisodeRef(pod.copy(id = "pc3", title = "Science Weekly"), AbsEpisode("e3", "Why octopuses dream", "3", "mp3", 1900.0, 0)),
                ),
            ),
        )
    }

    /** Set by the light-mode tests so their pictures don't replace the dark ones. */
    private var prefix = ""

    private fun shot(name: String, content: @Composable () -> Unit) {
        val name = prefix + name
        rule.mainClock.autoAdvance = false
        rule.setContent {
            HomeplayTheme {
                CompositionLocalProvider(LocalNav provides Nav({}, {}, true)) { content() }
            }
        }
        repeat(10) {
            rule.mainClock.advanceTimeBy(250)
            Thread.sleep(120)
        }
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bmp)) }
        val dir = File("build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    protected fun step(ms: Long, times: Int = 1) = repeat(times) { rule.mainClock.advanceTimeBy(ms); Thread.sleep(40) }

    protected fun picture(name: String) {
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bmp)) }
        File("build/shots").apply { mkdirs() }.resolve("$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    @Test fun musicHome() = shot("1_music_home") {
        Box(Modifier.fillMaxSize()) {
            MusicHome()
        }
    }

    @Test fun booksHome() = shot("2_books_home") { BooksHome() }

    @Test fun bookPage() = shot("3_book_page") { BookScreen(books[0]) }

    @Test @Config(qualifiers = "w400dp-h1500dp-night-xxhdpi") fun bookPageTall() {
        LoadCache.put("more-by-lib1-Andy Weir", app.homeplay.data.AbsAuthor("au1", "Andy Weir", 3) to listOf(
            AbsItem("b7", "The Martian", "Andy Weir", 39000.0, false, libraryId = "lib1"),
            AbsItem("b8", "Artemis", "Andy Weir", 32000.0, false, libraryId = "lib1"),
        ))
        shot("book_page_tall") { BookScreen(books[0]) }
    }

    @Test @Config(qualifiers = "w400dp-h1500dp-night-xxhdpi") fun authorPage() {
        val au = app.homeplay.data.AbsAuthor("au2", "James S. A. Corey", 4)
        LoadCache.put("author-au2", listOf(
            AbsItem("e1", "Leviathan Wakes", "James S. A. Corey", 72000.0, false, "The Expanse #1", "lib1"),
            AbsItem("e2", "Caliban's War", "James S. A. Corey", 75000.0, false, "The Expanse #2", "lib1"),
            AbsItem("e3", "Abaddon's Gate", "James S. A. Corey", 70000.0, false, "The Expanse #3", "lib1"),
            AbsItem("e4", "The Mercy of Gods", "James S. A. Corey", 60000.0, false, libraryId = "lib1"),
        ))
        app.homeplay.data.Abs.progress = mapOf("e1" to ServerProgress(72000.0, 1.0, 1, true), "e2" to ServerProgress(30000.0, 0.4, 2, false))
        shot("author_page") { app.homeplay.ui.AuthorScreen("lib1", au) }
        app.homeplay.data.Abs.progress = emptyMap()
    }

    private fun person(id: String, name: String, file: String, swipe: Float = 0f) {
        LoadCache.put("author-$id", books.map { it.copy(author = name) })
        shot(file) { app.homeplay.ui.AuthorScreen("lib1", app.homeplay.data.AbsAuthor(id, name, 6)) }
        if (swipe > 0f) {
            rule.onRoot().performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, -swipe), 200); advanceEventTime(200); up() }
            step(100, 8); picture(file)
        }
    }
    @Test fun authorNoPhoto() = person("nophoto", "Becky Chambers", "author_no_photo")
    @Test fun authorLongName() = person("au3", "Aleksandr Isayevich Solzhenitsyn", "author_long_name")
    @Test fun authorScrolled() = person("au4", "Andy Weir", "author_scrolled", 600f)
    @Test fun authorBar() = person("au4", "Andy Weir", "author_bar", 1500f)
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_author() = person("au4", "Andy Weir", "light_author")
    @Test @Config(qualifiers = "w860dp-h400dp-night-xhdpi") fun authorSideways() = person("au4", "Andy Weir", "author_sideways")
    @Test @Config(qualifiers = "w800dp-h1280dp-night-xhdpi") fun authorTablet() = person("au4", "Andy Weir", "author_tablet")
    @Test fun authorTurning() {
        person("au4", "Andy Weir", "author_turn_0")
        for (i in 1..3) { step(1900, 4 / 2); picture("author_turn_$i") }
    }

    private fun shop(asin: String, title: String, author: String, series: String = "", n: String = "", date: String = "2015-01-01") = app.homeplay.data.ShopBook(
        asin, title, "", listOf(author), series, n, "http://x/$asin.jpg", "https://x/$asin", date, 1335, 4.6, 5000, emptySet(), emptySet())

    private fun seedPicks() {
        fun pick(b: app.homeplay.data.ShopBook, why: String, on: Boolean = true, known: Boolean = false) = app.homeplay.data.BookPicks.Pick(b, why, on, known)
        LoadCache.put("picks-me-lib1", app.homeplay.data.BookPicks.Result(1, listOf("b2"), listOf(
            pick(shop("P1", "The Lies of Locke Lamora", "Scott Lynch", "Gentleman Bastard Sequence", "1"), "The Way of Kings"),
            pick(shop("P2", "The Name of the Wind", "Patrick Rothfuss", "Kingkiller Chronicle", "1"), "The Way of Kings"),
            pick(shop("P3", "Battle Mage", "Peter A. Flannery"), "The Hobbit", on = false),
            pick(shop("P4", "Skyward", "Brandon Sanderson", "The Skyward Series", "1"), "The Way of Kings", known = true),
        )))
    }

    @Test @Config(qualifiers = "w400dp-h1500dp-night-xxhdpi") fun recommended() { seedPicks(); shot("recommended") { app.homeplay.ui.RecommendedScreen("lib1") } }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_recommended() { seedPicks(); shot("light_recommended") { app.homeplay.ui.RecommendedScreen("lib1") } }

    @Test @Config(qualifiers = "w400dp-h1900dp-night-xxhdpi") fun authorMissing() {
        val au = app.homeplay.data.AbsAuthor("au9", "Robin Hobb", 1)
        val mine = listOf(AbsItem("r1", "Assassin's Apprentice", "Robin Hobb", 60000.0, false, "Farseer #1", "lib1"))
        LoadCache.put("author-au9", mine)
        val found = listOf(shop("R2", "Royal Assassin", "Robin Hobb", "The Farseer Trilogy", "2"), shop("R3", "Assassin's Quest", "Robin Hobb", "The Farseer Trilogy", "3"),
            shop("R4", "A Lone Book", "Robin Hobb"), shop("R5", "A Coming Book", "Robin Hobb", date = "2099-03-04"))
        app.homeplay.data.Shop.file("authors", "au9").writeText(org.json.JSONObject().put("at", 1).put("books", org.json.JSONArray(found.map(app.homeplay.data.Shop::toJson))).toString())
        shot("author_missing") { app.homeplay.ui.AuthorScreen("lib1", au) }
    }

    @Test fun albumPage() = shot("4_album_page") { AlbumScreen(albums[0]) }

    @Test fun podcastsHome() = shot("5_podcasts_home") { PodcastsHome() }

    @Test fun settings() = shot("6_settings") { SettingsScreen() }

    private fun family() {
        app.homeplay.data.People.all().forEach(app.homeplay.data.People::remove)
        listOf("alex", "sam", "robin").forEach { app.homeplay.data.People.add(it, "x", app.homeplay.data.People.Check("", "")) }
    }
    @Test fun people() { family(); shot("people") { app.homeplay.ui.SettingsPageScreen("people") } }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_people() { family(); shot("light_people") { app.homeplay.ui.SettingsPageScreen("people") } }
    private fun asChild() {
        family()
        app.homeplay.data.People.setPin("4821")
        app.homeplay.data.People.all().drop(2).forEach { app.homeplay.data.People.setKid(it, true) }
        val raw = RuntimeEnvironment.getApplication().baseContext
        raw.getSharedPreferences("people", 0).edit().putString("current", app.homeplay.data.People.all()[2].id).commit()
        app.homeplay.data.People.attach(raw)
    }
    @org.junit.After fun grownUpAgain() {
        val raw = RuntimeEnvironment.getApplication().baseContext
        raw.getSharedPreferences("people", 0).edit().clear().commit()
        app.homeplay.data.People.attach(raw)
    }
    @Test @Config(qualifiers = "w400dp-h1300dp-night-xhdpi") fun peopleKidsGroup() { asChild(); val k = app.homeplay.data.People.all(); grownUpAgain(); family(); app.homeplay.data.People.setPin("4821"); app.homeplay.data.People.setKid(app.homeplay.data.People.all()[2], true); check(k[2].kid); shot("people_kids_group") { app.homeplay.ui.SettingsPageScreen("people") } }
    @Test fun peopleKid() { asChild(); shot("people_kid") { app.homeplay.ui.SettingsPageScreen("people") } }
    @Test fun peopleKidSettings() { asChild(); shot("people_kid_settings") { SettingsScreen() } }
    @Test fun peopleKidApp() { asChild(); wholeApp("people_kid_app", 2) }
    @Test fun peopleHome() { family(); shot("people_home") { app.homeplay.ui.HomeScreen(app.homeplay.ui.HomeData(books = books)) } }

    @Test fun nowPlayingBook() {
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        Playback.playBook(RuntimeEnvironment.getApplication(), detail, 0.0) // no controller: no-op, but caches details
        player.setMediaItems(
            listOf(
                app.homeplay.playback.Items.build(
                    "abs:b1:1", android.net.Uri.parse("http://127.0.0.1:9/x"), detail.item.title, detail.item.author, null,
                    Abs.coverUrl("b1"),
                    androidx.core.os.bundleOf("kind" to "book", "itemId" to "b1", "startOffset" to 0.0, "total" to 58000.0),
                )
            ),
            0, 23_000_000L,
        )
        player.playWhenReady = true
        shot("7_now_playing_book") { NowPlaying(onClose = {}, player = player) }
    }

    @Test fun nowPlayingMusic() {
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        player.setMediaItems(songs.map { s ->
            app.homeplay.playback.Items.build(
                "nd:${s.id}", android.net.Uri.parse("http://127.0.0.1:9/${s.id}"), s.title, s.artist, s.album,
                "http://127.0.0.1:9/cover/c1", androidx.core.os.bundleOf("kind" to "music"),
            )
        }, 7, 95_000L)
        player.playWhenReady = true
        shot("8_now_playing_music") { NowPlaying(onClose = {}, player = player) }
    }

    /** Presses a corner of the big cover: it should lean, then settle, and never skip or close by itself. */
    @Test fun nowPlayingTilt() {
        nowPlayingMusic()
        fun press(x: Float, y: Float, name: String) {
            rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * x, height * y)) }
            step(50, 14); picture(name)
            rule.onRoot().performTouchInput { up() }
            step(50, 30)
        }
        picture("tilt_0")
        press(0.85f, 0.25f, "tilt_top_right")
        press(0.15f, 0.45f, "tilt_bottom_left")
        picture("tilt_after")
        fun px(f: String) = android.graphics.BitmapFactory.decodeFile("build/shots/$f.png").let { b -> listOf(0.2f to 0.25f, 0.8f to 0.45f).map { (x, y) -> b.getPixel((b.width * x).toInt(), (b.height * y).toInt()) } }
        org.junit.Assert.assertNotEquals(px("tilt_0"), px("tilt_bottom_left"))
    }

    @Test fun nowPlayingSwipesStillWork() {
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        player.setMediaItems(songs.map { s ->
            app.homeplay.playback.Items.build("nd:${s.id}", android.net.Uri.parse("http://127.0.0.1:9/${s.id}"), s.title, s.artist, s.album, "http://127.0.0.1:9/cover/c1", androidx.core.os.bundleOf("kind" to "music"))
        }, 3, 0L)
        var closed = false
        shot("swipes") { NowPlaying(onClose = { closed = true }, player = player) }
        fun drag(dx: Float, dy: Float) {
            rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.33f)); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(dx / 10, dy / 10), 16) }; up() }
            step(50, 10)
        }
        drag(-500f, 0f)
        org.junit.Assert.assertEquals(4, player.currentMediaItemIndex)
        drag(500f, 0f)
        org.junit.Assert.assertEquals(3, player.currentMediaItemIndex)
        org.junit.Assert.assertFalse(closed)
        drag(0f, 600f)
        org.junit.Assert.assertTrue(closed)
    }

    /** A tab's own page, as it looks with nothing to go back to. */
    private fun tab(name: String, content: @Composable () -> Unit) = shot(name) { CompositionLocalProvider(LocalNav provides Nav({}, {}, false)) { content() } }
    @Test fun glowHome() = tab("glow_home") { app.homeplay.ui.HomeScreen(app.homeplay.ui.HomeData(books = books)) }

    @Test fun glowDriftsOnlyWhilePlaying() {
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        player.playWhenReady = true
        rule.mainClock.autoAdvance = false
        rule.setContent { app.homeplay.ui.Drift(player) }
        fun drift(ms: Long): Float { val was = app.homeplay.ui.GlowClock.time; step(16, (ms / 16).toInt()); return app.homeplay.ui.GlowClock.time - was }
        drift(1500)
        val moved = drift(1000)
        org.junit.Assert.assertTrue("moved $moved", moved in 0.6f..1.2f)
        rule.runOnUiThread { player.playWhenReady = false }
        drift(3500)
        org.junit.Assert.assertEquals(0f, drift(500), 0.001f)
        app.homeplay.ui.GlowClock.time = 4f
    }

    @Test fun glowMoves() {
        app.homeplay.ui.GlowClock.time = 4f
        tab("glow_0") { MusicHome() }
        for (i in 1..2) { app.homeplay.ui.GlowClock.time += 4f; step(50, 2); picture("glow_$i") }
        rule.onRoot().performTouchInput { down(center); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(0f, -90f), 16) }; up() }
        step(100, 8); picture("glow_scrolled")
        app.homeplay.ui.GlowClock.time = 4f
    }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_glow() = tab("light_glow") { MusicHome() }
    @Test @Config(qualifiers = "w860dp-h400dp-night-xhdpi") fun glowSideways() = tab("glow_sideways") { MusicHome() }

    // ---------- Notes, bios, finish dates, playlists and the finished moment
    private val longNotes = "<p>Sam and Jo find out how the newest chips are made, and why they cost so much.</p><p>In this one: a tour of the factory, the machine the size of a bus, and what comes next.</p><ul><li>02:10 The factory</li><li>14:30 The machine</li></ul><p>More at <a href='https://example.com'>example.com</a></p>"
    private fun withListening(block: () -> Unit) {
        // Each test gets fresh storage, but the log may still be holding the last one's.
        app.homeplay.data.ListenLog::class.java.getDeclaredField("db").apply { isAccessible = true }.set(app.homeplay.data.ListenLog, null)
        val day = 86_400_000L
        for (i in 1..5) {
            val id = app.homeplay.data.ListenLog.start("book", "b1", "", "x", "", "", emptyList(), "", 0.0, 0.0)
            app.homeplay.data.ListenLog.addTime(id, 5400.0, 0.0)
            ctx().openOrCreateDatabase("listening.db", 0, null).use { it.execSQL("UPDATE plays SET started = started - ${i * day} WHERE id = '$id'") }
        }
        Prefs.setSpeedFor("b1", null, 1.5f)
        try { block() } finally { Prefs.setSpeedFor("b1", null, 1f) }
    }
    private fun ctx() = RuntimeEnvironment.getApplication()

    @Test @Config(qualifiers = "w400dp-h1150dp-night-xxhdpi") fun bookFinishDate() = withListening {
        val d = detail.copy(item = detail.item.copy(series = "The Hail Mary Files #2"), narrator = "Ray Porter, Kate Reading", inSeries = listOf(app.homeplay.data.SeriesPlace("s1", "The Hail Mary Files", "2")))
        LoadCache.put("book-b1", d to ServerProgress(23000.0, 0.4, 1, false))
        val went = mutableListOf<app.homeplay.ui.Screen>()
        shot("book_finish") { CompositionLocalProvider(LocalNav provides Nav({ went += it }, {}, true)) { BookScreen(books[0]) } }
        rule.onNode(androidx.compose.ui.test.hasText("at 1.5×", substring = true)).assertExists()
        rule.onNode(androidx.compose.ui.test.hasText("At your usual pace, you'll finish", substring = true)).assertExists()
        rule.onNode(androidx.compose.ui.test.hasText("The Hail Mary Files, book 2")).performTouchInput { down(center); up() }
        step(50, 4)
        rule.onNode(androidx.compose.ui.test.hasText("Kate Reading")).performTouchInput { down(center); up() }
        step(50, 4)
        org.junit.Assert.assertEquals(app.homeplay.ui.Screen.SeriesPage("lib1", AbsSeries("s1", "The Hail Mary Files", emptyList())), went[0])
        org.junit.Assert.assertEquals("Read by Kate Reading", (went[1] as app.homeplay.ui.Screen.BookGrid).title)
    }
    private fun playing(name: String, extras: android.os.Bundle, title: String, by: String) {
        val player = ExoPlayer.Builder(ctx()).build()
        player.setMediaItems(listOf(app.homeplay.playback.Items.build("x", android.net.Uri.parse("http://127.0.0.1:9/x"), title, by, null, "http://127.0.0.1:9/cover/c1", extras)))
        player.playWhenReady = true
        shot(name) { NowPlaying(onClose = {}, player = player) }
    }
    private fun tap(label: String) { rule.onNode(androidx.compose.ui.test.hasContentDescription(label)).performTouchInput { down(center); up() }; step(50, 4) }
    @Test fun playerAddToPlaylist() {
        playing("player_song", androidx.core.os.bundleOf("kind" to "music", app.homeplay.playback.Items.SONG to "s7"), "Get Lucky", "Daft Punk")
        tap("Add to a playlist")
        org.junit.Assert.assertEquals(listOf("s7"), app.homeplay.ui.PlaylistPicker.asking?.songs?.map { it.id })
        app.homeplay.ui.PlaylistPicker.asking = null
    }
    @Test fun playerEpisodeNotes() {
        playing("player_episode", androidx.core.os.bundleOf("kind" to "podcast", "itemId" to "pod1", app.homeplay.playback.Items.EPISODE to "e1", "total" to 1260.0), "Inside the new chips", "The Daily Tech")
        tap("Episode notes")
        org.junit.Assert.assertEquals("e1", app.homeplay.ui.EpisodeNotes.showing?.episode?.id)
        app.homeplay.ui.EpisodeNotes.showing = null
    }
    @Test fun finishedPage() = shot("finished") { app.homeplay.ui.FinishedPage(app.homeplay.ui.FinishedBook(books[1], books[3]), {}, {}) }
    @Test fun finishedLast() = shot("finished_last") { app.homeplay.ui.FinishedPage(app.homeplay.ui.FinishedBook(books[0], null), {}, {}) }
    @Test @Config(qualifiers = "w860dp-h400dp-night-xhdpi") fun finishedSideways() = shot("finished_sideways") { app.homeplay.ui.FinishedPage(app.homeplay.ui.FinishedBook(books[1], books[3]), {}, {}) }
    private val noted get() = AbsEpisode("e1", "Inside the new chips", "i1", "mp3", 1260.0, 1_790_000_000_000L, longNotes)
    private val techShow = AbsItem("pod1", "The Daily Tech", "Tech Media", 0.0, true)
    @Test fun episodeNotes() = shot("episode_notes") { Surfaced { app.homeplay.ui.EpisodeNotesBody(AbsEpisodeRef(techShow, noted)) {} } }
    @Test fun showPageNotes() {
        LoadCache.put("podcast-pod1", AbsDetail(techShow, "<p>A daily look at the tech news that matters.</p>", "", "2024", emptyList(), emptyList(), emptyList(), listOf(noted, noted.copy(id = "e2", title = "The battery breakthrough", notes = ""), noted.copy(id = "e3", title = "Who owns your data?"))))
        shot("show_page_notes") { app.homeplay.ui.PodcastScreen(techShow) }
    }
    @Test fun playlistPicker() {
        LoadCache.put("playlists", listOf(Playlist("p1", "Driving", 42, "pc1", 9000), Playlist("p2", "Chill", 1, "pc2", 6000), Playlist("p3", "Not yours", 5, "pc3", 600, mine = false)))
        shot("playlist_picker") { Surfaced { app.homeplay.ui.PlaylistPickerBody(app.homeplay.ui.PlaylistPicker.Ask("Get Lucky", songs.take(1))) {} } }
        rule.onNode(androidx.compose.ui.test.hasText("Not yours")).assertDoesNotExist()
    }
    @Test @Config(qualifiers = "w400dp-h1300dp-night-xxhdpi") fun playlistEditor() {
        playlistPage()
        rule.onNode(androidx.compose.ui.test.hasText("Edit playlist")).performTouchInput { down(center); up() }
        step(100, 6)
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Remove The Game of Love")).performTouchInput { down(center); up() }
        step(100, 6)
        rule.onNode(androidx.compose.ui.test.hasText("The Game of Love")).assertDoesNotExist()
        picture("playlist_editor")
    }
    @Test fun artistBio() {
        LoadCache.put("artist-bio-ar1", "Daft Punk were a French electronic music duo formed in 1993 in Paris by Thomas Bangalter and Guy-Manuel de Homem-Christo. They are widely regarded as one of the most influential acts in dance music history.")
        prefix = "bio_"; artistPage()
    }
    @Test fun shortcutsOffered() {
        app.homeplay.ui.Shortcuts.offer(ctx())
        val got = androidx.core.content.pm.ShortcutManagerCompat.getDynamicShortcuts(ctx()).map { it.shortLabel.toString() }
        org.junit.Assert.assertTrue("$got", "Search" in got)
        app.homeplay.ui.Shortcuts.from(android.content.Intent(app.homeplay.ui.Shortcuts.MUSIC).addFlags(android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        org.junit.Assert.assertNull(app.homeplay.ui.Shortcuts.picked)
    }
    @Test fun searchShortcutOpensSearch() {
        app.homeplay.ui.Shortcuts.from(android.content.Intent(app.homeplay.ui.Shortcuts.SEARCH))
        shot("shortcut_search") { App(player = null) }
        org.junit.Assert.assertNull(app.homeplay.ui.Shortcuts.picked)
        rule.onNode(androidx.compose.ui.test.hasText("Everything, in one place")).assertExists()
    }

    @Test fun authorStretch() {
        person("au4", "Andy Weir", "author_stretch")
        rule.onRoot().performTouchInput { down(center); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(0f, 45f), 16) } }
        step(50, 12); picture("author_stretch")
        rule.onRoot().performTouchInput { up() }
        step(50, 40); picture("author_stretch_after")
    }

    @Test fun miniPlayer() {
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        player.setMediaItems(listOf(
            app.homeplay.playback.Items.build(
                "nd:s1", android.net.Uri.parse("http://127.0.0.1:9/s1"), "Get Lucky", "Daft Punk", "RAM",
                "http://127.0.0.1:9/cover/c1", androidx.core.os.bundleOf("kind" to "music"),
            )
        ), 0, 60_000L)
        shot("9_mini_player") {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.align(Alignment.BottomCenter)) { MiniPlayer(onOpen = {}, player = player) }
            }
        }
    }

    @Test fun radioHome() {
        LoadCache.put("radio-popular", listOf(
            app.homeplay.data.Station("r1", "Planet Rock", "http://x/1", "http://127.0.0.1:9/logo1", "rock, classic rock", "GB", false),
            app.homeplay.data.Station("r2", "Absolute Radio", "http://x/2", "http://127.0.0.1:9/logo2", "pop, rock", "GB", false),
            app.homeplay.data.Station("r3", "BBC Radio 2", "http://x/3", "", "adult contemporary", "GB", true),
        ))
        app.homeplay.data.Radio.toggleFavourite(app.homeplay.data.Station("r1", "Planet Rock", "http://x/1", "http://127.0.0.1:9/logo1", "rock, classic rock", "GB", false))
        app.homeplay.data.Radio.toggleFavourite(app.homeplay.data.Station("r4", "Absolute 80s", "http://x/4", "", "80s, pop", "GB", false))
        app.homeplay.data.Radio.toggleFavourite(app.homeplay.data.Station("r5", "Kerrang!", "http://x/5", "", "rock", "GB", false))
        shot("10_radio") { app.homeplay.ui.RadioHome() }
    }

    @Test fun nowPlayingRadio() {
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        player.setMediaItems(listOf(app.homeplay.playback.Playback.stationItem(
            app.homeplay.data.Station("r1", "Planet Rock", "http://127.0.0.1:9/r", "http://127.0.0.1:9/logo", "rock", "GB", false)
        )))
        player.playWhenReady = true
        shot("11_now_playing_radio") { NowPlaying(onClose = {}, player = player) }
    }

    private fun fakeStats(): app.homeplay.data.Stats.Data {
        val rnd = java.util.Random(7)
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val plays = mutableListOf<app.homeplay.data.Play>()
        val bookList = listOf(
            Triple("b1", "Project Hail Mary", "Andy Weir"), Triple("b2", "The Way of Kings", "Brandon Sanderson"),
            Triple("b3", "Dune", "Frank Herbert"), Triple("b4", "Leviathan Wakes", "James S. A. Corey"),
        )
        val artists = listOf("Daft Punk", "Radiohead", "Fleetwood Mac", "Tame Impala", "Foo Fighters", "AC/DC")
        for (d in 0 until 400) {
            if (rnd.nextInt(10) < 2) continue
            val base = now - d * day - rnd.nextInt(10) * 3_600_000L
            val b = bookList[(d / 25) % bookList.size]
            plays += app.homeplay.data.Play("x$d", "book", b.first, "", b.second, b.third, if (b.first == "b4") "The Expanse" else "", listOf(if (d % 3 == 0) "Fantasy" else "Science Fiction"), "Ray Porter", base, base, 1200.0 + rnd.nextInt(5400), 0.0, 0.0, 50000.0, 1)
            if (d % 2 == 0) plays += app.homeplay.data.Play("p$d", "podcast", "pc1", "e$d", "Episode $d", "The Daily Tech", "The Daily Tech", listOf("Technology"), "", base - 7_200_000, base, 900.0 + rnd.nextInt(1800), 0.0, 0.0, 2400.0, 1)
            repeat(rnd.nextInt(8)) { i ->
                val a = artists[rnd.nextInt(artists.size)]
                plays += app.homeplay.data.Play("m$d-$i", "music", "s${rnd.nextInt(20)}", "", "Song ${rnd.nextInt(20)}", a, "$a Greatest", listOf("Rock"), "", base - 3_600_000 * 3, base, 200.0, 0.0, 0.0, 220.0, 1)
            }
            if (d % 4 == 0) plays += app.homeplay.data.Play("r$d", "radio", "r1", "", "Planet Rock", "Planet Rock", "", emptyList(), "", base - 3_600_000 * 5, base, 1800.0, 0.0, 0.0, 0.0, 1)
        }
        val finished = listOf(
            app.homeplay.data.Stats.Finished("b1", "", now - 5 * day), app.homeplay.data.Stats.Finished("b3", "", now - 12 * day),
            app.homeplay.data.Stats.Finished("b2", "", now - 40 * day),
        )
        return app.homeplay.data.Stats.Data(plays.sortedBy { it.started }, finished, albums.take(3).map { it.copy(playCount = 40) }, true)
    }

    @Test fun statsAll() {
        LoadCache.put("stats", fakeStats())
        shot("12_stats_all") { app.homeplay.ui.StatsScreen("all", fakeStats()) }
    }

    @Test fun statsBooks() {
        LoadCache.put("stats", fakeStats())
        shot("13_stats_books") { app.homeplay.ui.StatsScreen("book", fakeStats()) }
    }

    @Test @org.robolectric.annotation.Config(qualifiers = "w400dp-h3000dp-night-xxhdpi")
    fun statsMusicTall() = shot("14_stats_music_tall") { app.homeplay.ui.StatsScreen("music", fakeStats()) }

    @Test @org.robolectric.annotation.Config(qualifiers = "w400dp-h3600dp-night-xxhdpi")
    fun statsAllTall() = shot("15_stats_all_tall") { app.homeplay.ui.StatsScreen("all", fakeStats()) }

    @Test fun serverBanner() {
        app.homeplay.data.ServerStatus.issue = app.homeplay.data.ServerStatus.Issue("Can't reach your NAS", "Tailscale looks to be off. Open the Tailscale app and switch it on.")
        shot("server_banner") { Box(Modifier.fillMaxSize()) { app.homeplay.ui.ServerBanner {} } }
        app.homeplay.data.ServerStatus.issue = null
    }

    @Config(qualifiers = "h2600dp")
    @Test fun settingsTall() = shot("settings_tall") { SettingsScreen() }

    @Config(qualifiers = "h1400dp")
    @Test fun podcastsTall() = shot("podcasts_tall") { PodcastsHome() }

    @Config(qualifiers = "h1600dp")
    @Test fun booksTall() = shot("books_tall") { BooksHome() }

    @Test fun dailyMixes() {
        LoadCache.put("daily-mixes", listOf(
            app.homeplay.data.Mixes.Mix("mix1", "Daily Mix 1", "Daft Punk, Justice and more", "c1", songs),
            app.homeplay.data.Mixes.Mix("mix2", "Daily Mix 2", "Radiohead, Portishead and more", "c2", songs),
            app.homeplay.data.Mixes.Mix("mix3", "Daily Mix 3", "Fleetwood Mac, Eagles and more", "c5", songs),
        ))
        shot("daily_mixes") { app.homeplay.ui.MixCards(LoadCache.get("daily-mixes") as List<app.homeplay.data.Mixes.Mix>) }
    }

    @Test @org.robolectric.annotation.Config(qualifiers = "w400dp-h860dp-night-xxhdpi")
    fun yearInReview() {
        val year = app.homeplay.data.YearReview.defaultYear()
        val data = fakeStats()
        LoadCache.put("year-review-$year", app.homeplay.data.YearReview.build(data, year))
        shot("year_review") { app.homeplay.ui.YearInReviewScreen(data, year, shareable = false) }
    }

    @Test fun upNext() {
        app.homeplay.data.UpNext.clear()
        app.homeplay.data.UpNext.add(app.homeplay.data.UpNext.Entry("p1", "e1", "The Rest Is History: The Fall of Rome, Part 2", "The Rest Is History", 3500.0))
        app.homeplay.data.UpNext.add(app.homeplay.data.UpNext.Entry("p2", "e2", "Why we sleep, with an expert", "Science Weekly", 1900.0))
        app.homeplay.data.UpNext.add(app.homeplay.data.UpNext.Entry("p1", "e3", "Napoleon in Egypt", "The Rest Is History", 4100.0))
        shot("up_next") { app.homeplay.ui.UpNextScreen() }
    }

    @Test fun podcastCharts() {
        val names = listOf("The Rest Is History" to "Goalhanger", "Desert Island Discs" to "BBC Radio 4", "Football Weekly" to "The Guardian", "Science Weekly" to "The Guardian", "No Such Thing As A Fish" to "QI")
        LoadCache.put("charts-0", names.mapIndexed { i, (t, a) -> app.homeplay.data.PodcastResult(t, a, "c$i", "f$i", listOf("History"), 300 + i) })
        shot("podcast_charts") { app.homeplay.ui.PodcastSearchScreen() }
    }

    @Test fun podcastSetup() {
        LoadCache.put("abs-folders", listOf("/audiobooks", "/podcasts"))
        shot("podcast_setup") { app.homeplay.ui.PodcastSetupScreen() }
    }

    @Test fun nowPlayingPodcast() {
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        player.setMediaItems(
            listOf(
                app.homeplay.playback.Items.build(
                    "absp:p1:e1", android.net.Uri.parse("http://127.0.0.1:9/x"), "The Fall of Rome, Part 2", "The Rest Is History", null,
                    Abs.coverUrl("p1"),
                    androidx.core.os.bundleOf("kind" to "podcast", "itemId" to "p1", "episodeId" to "e1", "startOffset" to 0.0, "total" to 3500.0),
                )
            ),
            0, 600_000L,
        )
        player.playWhenReady = true
        shot("now_playing_podcast") { NowPlaying(onClose = {}, player = player) }
    }

    @Test fun settingsOffline() = shot("settings_offline") { app.homeplay.ui.SettingsPageScreen("offline") }
    @Test fun settingsSound() = shot("settings_sound") { app.homeplay.ui.SettingsPageScreen("sound") }

    @Test @org.robolectric.annotation.Config(qualifiers = "w400dp-h1500dp-night-xxhdpi")
    fun musicHomeTall() {
        LoadCache.put("daily-mixes", listOf(
            app.homeplay.data.Mixes.Mix("mix1", "Daily Mix 1", "Daft Punk, Justice and more", "c1", songs),
            app.homeplay.data.Mixes.Mix("mix2", "Daily Mix 2", "Radiohead, Portishead and more", "c2", songs),
            app.homeplay.data.Mixes.Mix("mix3", "Daily Mix 3", "Fleetwood Mac and more", "c5", songs),
        ))
        shot("music_home_tall") { MusicHome() }
    }

    @Test @org.robolectric.annotation.Config(qualifiers = "w400dp-h1500dp-night-xxhdpi")
    fun booksHomeTall() = shot("books_home_tall") { BooksHome() }

    @Test @org.robolectric.annotation.Config(qualifiers = "w400dp-h1500dp-night-xxhdpi")
    fun podcastsHomeTall() = shot("podcasts_home_tall") { PodcastsHome() }

    @Test fun bottomChrome() {
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        player.setMediaItems(listOf(
            app.homeplay.playback.Items.build(
                "nd:s1", android.net.Uri.parse("http://127.0.0.1:9/s1"), "Get Lucky", "Daft Punk", "RAM",
                "http://127.0.0.1:9/cover/c1", androidx.core.os.bundleOf("kind" to "music"),
            )
        ), 0, 60_000L)
        shot("bottom_chrome") {
            Box(Modifier.fillMaxSize()) {
                MusicHome()
                androidx.compose.foundation.layout.Column(Modifier.align(Alignment.BottomCenter)) {
                    MiniPlayer(onOpen = {}, player = player)
                    app.homeplay.ui.GlassTabBar(
                        app.homeplay.ui.AudiumTabs,
                        selected = 0,
                    ) {}
                }
            }
        }
    }

    /** Every tab chosen in turn, so each icon is seen both as an outline and filled in. */
    @Test fun tabIcons() = shot("tab_icons") {
        androidx.compose.foundation.layout.Column {
            repeat(5) { app.homeplay.ui.GlassTabBar(app.homeplay.ui.AudiumTabs, selected = it) {} }
            app.homeplay.ui.SideTabs(app.homeplay.ui.AudiumTabs, selected = 3) {}
        }
    }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_tabIcons() { prefix = "light_"; tabIcons() }

    @Test fun showPage() {
        val show = AbsItem("pod1", "The Daily Tech", "Tech Media", 0.0, true)
        val now = System.currentTimeMillis()
        LoadCache.put("podcast-pod1", AbsDetail(
            show, "<p>A daily look at the tech news that matters, in under twenty minutes.</p>", "", "2024", emptyList(), emptyList(), emptyList(),
            listOf(
                AbsEpisode("e1", "Inside the new chips", "i1", "mp3", 1260.0, now - 86_400_000L),
                AbsEpisode("e2", "The battery breakthrough", "i2", "mp3", 1500.0, now - 3 * 86_400_000L),
                AbsEpisode("e3", "Who owns your data?", "i3", "mp3", 1100.0, now - 5 * 86_400_000L),
            ),
        ))
        app.homeplay.data.Abs.progress = mapOf(
            app.homeplay.data.Abs.progressKey("pod1", "e2") to app.homeplay.data.ServerProgress(600.0, 0.4, now, false),
            app.homeplay.data.Abs.progressKey("pod1", "e3") to app.homeplay.data.ServerProgress(1100.0, 1.0, now, true),
        )
        shot("show_page") { app.homeplay.ui.PodcastScreen(show) }
        app.homeplay.data.Abs.progress = emptyMap()
    }

    @Test fun genresList() {
        LoadCache.put("genres", listOf(
            app.homeplay.data.Genre("Rock", 42, 42 * 10), app.homeplay.data.Genre("Electronic", 18, 18 * 10), app.homeplay.data.Genre("Jazz", 9, 9 * 10),
            app.homeplay.data.Genre("Hip-Hop", 23, 23 * 10), app.homeplay.data.Genre("Classical", 6, 6 * 10), app.homeplay.data.Genre("Indie", 31, 31 * 10),
        ))
        shot("genres") { app.homeplay.ui.GenresScreen() }
    }

    @Test fun lovedSongsList() {
        shot("songs_list") {
            androidx.compose.foundation.layout.Column {
                songs.take(6).forEachIndexed { i, s -> app.homeplay.ui.SongRow(s, index = null, playing = i == 1) {} }
            }
        }
    }

    @Test fun playerSheets() {
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        player.setMediaItems(songs.take(6).map { so ->
            app.homeplay.playback.Items.build(
                "nd:${so.id}", android.net.Uri.parse("http://127.0.0.1:9/${so.id}"), so.title, so.artist, so.album,
                "http://127.0.0.1:9/cover/${so.coverArt}", androidx.core.os.bundleOf("kind" to "music"),
            )
        }, 0, 0L)
        player.playWhenReady = true
        shot("player_sheets") {
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer)
            ) {
                androidx.compose.foundation.layout.Spacer(Modifier.height(20.dp))
                app.homeplay.ui.QueueSheet(player) {}
            }
        }
    }

    @Test fun speedSheet() {
        shot("speed_sheet") {
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer)
            ) {
                androidx.compose.foundation.layout.Spacer(Modifier.height(20.dp))
                app.homeplay.ui.ChoiceGrid("Playback speed", "1.25×", "Remembered for this book", listOf("0.8×", "0.9×", "1×", "1.1×", "1.2×", "1.25×", "1.3×", "1.5×", "1.75×", "2×"), 5) {}
                androidx.compose.foundation.layout.Spacer(Modifier.height(40.dp))
                app.homeplay.ui.ChoiceGrid("Sleep timer", "Off", "Fades out gently at the end.", listOf("Off", "15 min", "30 min", "45 min", "1 hour", "Chapter end", "2 chapters", "3 chapters"), 0) {}
            }
        }
    }

    @Test fun searchPage() {
        shot("search_page") {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) {
                androidx.compose.foundation.layout.Spacer(Modifier.height(30.dp))
                app.homeplay.ui.SearchField("daft", {}, "Books, podcasts, music, radio")
                androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    app.homeplay.ui.Chip("All", true) {}
                    app.homeplay.ui.Chip("Music  14", false) {}
                    app.homeplay.ui.Chip("Radio  3", false) {}
                }
                app.homeplay.ui.TopResultPreview("ARTIST", "Daft Punk", "Artist", "http://127.0.0.1:9/cover/ar1", true)
                app.homeplay.ui.SearchStart(listOf("Project Hail Mary", "Planet Rock", "Foo Fighters"), {}, {})
            }
        }
    }

    @Test fun searchEmpty() {
        shot("search_empty") {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) {
                androidx.compose.foundation.layout.Spacer(Modifier.height(30.dp))
                app.homeplay.ui.SearchField("", {}, "Books, podcasts, music, radio")
                app.homeplay.ui.SearchStart(emptyList(), {}, {})
            }
        }
    }

    @Test fun newEpisodes() {
        val now = System.currentTimeMillis()
        val a = AbsItem("pod1", "The Daily Tech", "Tech Media", 0.0, true)
        val b = AbsItem("pod2", "The Rest Is History", "Goalhanger", 0.0, true)
        val c = AbsItem("pod3", "Science Weekly", "The Guardian", 0.0, true)
        LoadCache.put("new-eps-lib1", listOf(
            app.homeplay.data.AbsEpisodeRef(a, AbsEpisode("e1", "Inside the new chips", "i1", "mp3", 1260.0, now - 3_600_000L)),
            app.homeplay.data.AbsEpisodeRef(b, AbsEpisode("e9", "The Fall of Rome, Part 2", "i9", "mp3", 3500.0, now - 2 * 86_400_000L)),
            app.homeplay.data.AbsEpisodeRef(c, AbsEpisode("e7", "Why we sleep, with an expert", "i7", "mp3", 1900.0, now - 4 * 86_400_000L)),
            app.homeplay.data.AbsEpisodeRef(b, AbsEpisode("e8", "Napoleon in Egypt", "i8", "mp3", 4100.0, now - 12 * 86_400_000L)),
        ))
        app.homeplay.data.Abs.progress = mapOf(app.homeplay.data.Abs.progressKey("pod2", "e9") to app.homeplay.data.ServerProgress(900.0, 0.26, now, false))
        shot("new_episodes") { app.homeplay.ui.NewEpisodesScreen("lib1") }
        app.homeplay.data.Abs.progress = emptyMap()
    }

    @Test @Config(qualifiers = "w400dp-h1500dp-night-xxhdpi") fun seriesPage() {
        val ex = listOf(
            AbsItem("e1", "Leviathan Wakes", "James S. A. Corey", 72000.0, false, "The Expanse #1", "lib1"),
            AbsItem("e2", "Caliban's War", "James S. A. Corey", 75000.0, false, "The Expanse #2", "lib1"),
            AbsItem("e3", "Abaddon's Gate", "James S. A. Corey", 70000.0, false, "The Expanse #3", "lib1"),
            AbsItem("e4", "Cibola Burn", "James S. A. Corey", 74000.0, false, "The Expanse #4", "lib1"),
            AbsItem("e5", "Nemesis Games", "James S. A. Corey", 68000.0, false, "The Expanse #5", "lib1"),
        )
        val se = AbsSeries("s1", "The Expanse", ex)
        LoadCache.put("series-books-s1", ex)
        app.homeplay.data.Abs.progress = mapOf("e1" to ServerProgress(72000.0, 1.0, 1, true), "e2" to ServerProgress(30000.0, 0.4, 2, false))
        shot("series_page") { app.homeplay.ui.SeriesScreen("lib1", se) }
        app.homeplay.data.Abs.progress = emptyMap()
    }

    @Test @Config(qualifiers = "w400dp-h1500dp-night-xxhdpi") fun bookGenre() {
        val se = AbsSeries("s1", "The Expanse", books)
        LoadCache.put("series-lib1", listOf(se, AbsSeries("s2", "The Stormlight Archive", listOf(books[1], books[2], books[4])), AbsSeries("s3", "Discworld", listOf(books[5])), AbsSeries("s4", "Dune", listOf(books[2], books[0]))))
        LoadCache.put("grid-lib1-genres.x-media.metadata.title-false", books)
        shot("series_list") {
            androidx.compose.foundation.layout.Column {
                app.homeplay.ui.BookGridScreen(app.homeplay.ui.Screen.BookGrid("Science Fiction", "lib1", "genres.x", "media.metadata.title", false))
            }
        }
        app.homeplay.data.Abs.progress = emptyMap()
    }

    @Test fun seriesGrid() {
        LoadCache.put("series-lib1", listOf(
            AbsSeries("s1", "The Expanse", listOf(books[3], books[0], books[2])), AbsSeries("s2", "The Stormlight Archive", listOf(books[1], books[2], books[4])),
            AbsSeries("s3", "Discworld", listOf(books[5])), AbsSeries("s4", "Dune", listOf(books[2], books[0])),
        ))
        shot("series_grid") { app.homeplay.ui.SeriesListScreen("lib1") }
    }

    @Test fun musicGenre() {
        LoadCache.put("genre-Electronic", albums)
        shot("music_genre") { app.homeplay.ui.GenreAlbumsScreen("Electronic") }
    }

    @Test @Config(qualifiers = "w400dp-h1500dp-night-xxhdpi") fun artistPage() {
        val ar = app.homeplay.data.Artist("ar1", "Daft Punk", 4, "ar1")
        val al = listOf(
            app.homeplay.data.Album("a1", "Random Access Memories", "Daft Punk", "ar1", "a1", 13, 2013, "Electronic", 4500),
            app.homeplay.data.Album("a2", "Discovery", "Daft Punk", "ar1", "a2", 14, 2001, "Electronic", 3600),
            app.homeplay.data.Album("a3", "Homework", "Daft Punk", "ar1", "a3", 16, 1997, "Electronic", 4400),
            app.homeplay.data.Album("a4", "Get Lucky", "Daft Punk", "ar1", "a4", 2, 2013, "Electronic", 600),
        )
        LoadCache.put("artist-ar1", app.homeplay.ui.ArtistData(al, songs.take(7)))
        shot("artist_page") { app.homeplay.ui.ArtistScreen(ar) }
    }

    @Test @Config(qualifiers = "w400dp-h1500dp-night-xxhdpi") fun playlistPage() {
        val pl = app.homeplay.data.Playlist("p1", "Driving", 42, "pc1", 9000)
        LoadCache.put("playlist-p1", songs)
        shot("playlist_page") { app.homeplay.ui.PlaylistScreen(pl) }
    }

    @Test fun playlistsGrid() {
        LoadCache.put("playlists", listOf(app.homeplay.data.Playlist("p1", "Driving", 42, "pc1", 9000), app.homeplay.data.Playlist("p2", "Chill", 30, "pc2", 6000), app.homeplay.data.Playlist("p3", "Gym", 25, "pc3", 5400)))
        shot("playlists_grid") { app.homeplay.ui.PlaylistsScreen() }
    }

    @Test fun lyricsView() {
        val lines = listOf(
            80_000L to "Like the legend of the phoenix", 86_000L to "All ends with beginnings", 91_000L to "What keeps the planet spinning",
            97_000L to "The force from the beginning", 103_000L to "", 108_000L to "We've come too far", 113_000L to "To give up who we are",
            118_000L to "So let's raise the bar", 123_000L to "And our cups to the stars",
        ).map { (ms, t) -> app.homeplay.data.LyricLine(ms, t) }
        app.homeplay.data.LyricsSource.prime("s7", app.homeplay.data.Lyrics(true, lines, "Navidrome"))
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        player.setMediaItems(songs.map { s ->
            app.homeplay.playback.Items.build(
                "nd:${s.id}", android.net.Uri.parse("http://127.0.0.1:9/${s.id}"), s.title, s.artist, s.album,
                "http://127.0.0.1:9/cover/c1", androidx.core.os.bundleOf("kind" to "music", app.homeplay.playback.Items.SONG to s.id),
            )
        }, 7, 94_000L)
        player.playWhenReady = true
        shot("lyrics_view") { NowPlaying(onClose = {}, player = player, startWithLyrics = true) }
    }

    @Test @Config(qualifiers = "w400dp-h1500dp-night-xxhdpi") fun albumPageTall() {
        LoadCache.put("artist-albums-ar1", albums.take(1) + listOf(
            Album("a7", "Discovery", "Daft Punk", "ar1", "c4", 14, 2001, "Electronic", 3600),
            Album("a8", "Homework", "Daft Punk", "ar1", "c5", 16, 1997, "Electronic", 4400),
        ))
        shot("album_page_tall") { AlbumScreen(albums[0]) }
    }

    @Test fun settingsServers() {
        app.homeplay.data.Prefs.absUrl = "http://arrakis:13378"; app.homeplay.data.Prefs.absUser = "james"
        shot("settings_servers") { app.homeplay.ui.SettingsPageScreen("servers") }
    }

    @Test fun errorState() = shot("error_state") {
        app.homeplay.ui.ScreenScaffold(title = "Books") {
            item { app.homeplay.ui.Loader<String>("fail-x", load = { throw java.net.UnknownHostException("Unable to resolve host \"arrakis\": No address associated with hostname") }) { } }
        }
    }

    @Test @Config(qualifiers = "w400dp-h1100dp-night-xxhdpi") fun downloadsPage() {
        val gb = 1024L * 1024 * 1024
        val r = app.homeplay.ui.StorageReport(
            books = listOf(
                Triple(app.homeplay.data.AbsItem("b1", "Project Hail Mary", "Andy Weir", 58000.0, false), 12, (1.4 * gb).toLong()),
                Triple(app.homeplay.data.AbsItem("b2", "The Thursday Murder Club", "Richard Osman", 40000.0, false), 1, (620L * 1024 * 1024)),
            ),
            shows = listOf(Triple(app.homeplay.data.AbsItem("p1", "The Rest Is History", "Goalhanger", 0.0, true), 5, 410L * 1024 * 1024)),
            keptSongs = 214, keptBytes = (1.9 * gb).toLong(), aheadBytes = 780L * 1024 * 1024, freeBytes = 41L * gb,
        )
        shot("downloads_page") { app.homeplay.ui.DownloadsScreen(preview = r) }
    }

    @Test fun goalCard() {
        val today = java.time.LocalDate.now()
        val mins = listOf(42.0, 31.0, 5.0, 36.0, 48.0, 33.0, 18.0)
        val w = app.homeplay.data.Goal.Week((6 downTo 0).map { today.minusDays(it.toLong()) }.zip(mins), 18.0, 3)
        shot("goal_card") { androidx.compose.foundation.layout.Column { androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(40.dp)); app.homeplay.ui.GoalCard(preview = w) } }
    }

    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_musicHome() { prefix = "light_"; musicHome() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_booksHome() { prefix = "light_"; booksHome() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_bookPage() { prefix = "light_"; bookPage() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_albumPage() { prefix = "light_"; albumPage() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_podcastsHome() { prefix = "light_"; podcastsHome() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_settings() { prefix = "light_"; settings() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_statsAll() { prefix = "light_"; statsAll() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_searchPage() { prefix = "light_"; searchPage() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_artistPage() { prefix = "light_"; artistPage() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_radioHome() { prefix = "light_"; radioHome() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_downloadsPage() { prefix = "light_"; downloadsPage() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_bottomChrome() { prefix = "light_"; bottomChrome() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_miniPlayer() { prefix = "light_"; miniPlayer() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_settingsServers() { prefix = "light_"; settingsServers() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_showPage() { prefix = "light_"; showPage() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_upNext() { prefix = "light_"; upNext() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_newEpisodes() { prefix = "light_"; newEpisodes() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_errorState() { prefix = "light_"; errorState() }
    @Test fun appearancePage() = shot("appearance_page") { app.homeplay.ui.SettingsPageScreen("appearance") }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_appearancePage() { prefix = "light_"; appearancePage() }
    @Test @Config(qualifiers = "w400dp-h860dp-notnight-xxhdpi") fun light_goalCard() { prefix = "light_"; goalCard() }
    @Test fun appIcon() {
        val ctx = RuntimeEnvironment.getApplication()
        val px = 432
        val out = Bitmap.createBitmap(px * 3 + 80, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(android.graphics.Color.rgb(60, 62, 70))
        fun layers(x: Int, mask: android.graphics.Path?) {
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val bc = Canvas(b)
            listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground).forEach { id ->
                androidx.core.content.ContextCompat.getDrawable(ctx, id)!!.apply { setBounds(0, 0, px, px); draw(bc) }
            }
            c.save(); c.translate(x.toFloat(), 0f)
            if (mask != null) c.clipPath(mask)
            c.drawBitmap(b, 0f, 0f, null); c.restore()
        }
        val circle = android.graphics.Path().apply { addCircle(px / 2f, px / 2f, px / 2f * 66f / 108f * 1.5f, android.graphics.Path.Direction.CW) }
        val rounded = android.graphics.Path().apply { addRoundRect(android.graphics.RectF(px * 0.09f, px * 0.09f, px * 0.91f, px * 0.91f), px * 0.22f, px * 0.22f, android.graphics.Path.Direction.CW) }
        layers(0, circle)
        layers(px + 40, rounded)
        // Loading screen: the mark on black.
        val s = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val sc = Canvas(s); sc.drawColor(android.graphics.Color.rgb(15, 16, 20))
        androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.splash_mark)!!.apply { setBounds(0, 0, px, px); draw(sc) }
        c.drawBitmap(s, (px * 2 + 80).toFloat(), 0f, null)
        val dir = File("build/shots").apply { mkdirs() }
        File(dir, "app_icon.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test @Config(qualifiers = "w400dp-h1600dp-night-xxhdpi") fun homeTall() {
        val book = app.homeplay.data.AbsItem("b1", "Project Hail Mary", "Andy Weir", 58000.0, false)
        val book2 = app.homeplay.data.AbsItem("b2", "The Way of Kings", "Brandon Sanderson", 160000.0, false)
        val show = app.homeplay.data.AbsItem("p1", "The Rest Is History", "Goalhanger", 0.0, true)
        val eps = listOf("The Fall of Rome, Part 2" to 3500.0, "Napoleon in Egypt" to 4100.0, "The Tudors" to 2900.0).mapIndexed { i, (t, d) ->
            app.homeplay.data.AbsEpisodeRef(show, app.homeplay.data.AbsEpisode("e$i", t, "i$i", "mp3", d, 0L))
        }
        Abs.progress = mapOf("b1" to app.homeplay.data.ServerProgress(22000.0, 0.39, 0L, false))
        val mix = app.homeplay.data.Mixes.Mix("m1", "Daily Mix 1", "Daft Punk, Justice and more", "c1", songs)
        val now = java.time.LocalDateTime.now()
        val plays = (1..10).map { d ->
            val at = now.minusDays(d.toLong()).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            app.homeplay.data.Play("x$d", "podcast", "p1", "", "t", "c", "", emptyList(), "", at, 0L, 2400.0, 0.0, 0.0, 0.0, 0)
        }
        val d = app.homeplay.ui.HomeData(
            book = book, books = listOf(book, book2), episodes = eps, podcastLibrary = "lp",
            mixes = listOf(mix, mix.copy(id = "m2", title = "Daily Mix 2", coverArt = "c2")), rediscover = albums,
            station = app.homeplay.data.Station("r1", "Planet Rock", "http://x/1", "http://127.0.0.1:9/logo1", "rock", "GB", false),
            order = app.homeplay.data.HomeOrder.compute(plays),
            goal = app.homeplay.data.Goal.week(plays + plays.map { it.copy(started = System.currentTimeMillis() - 60_000, seconds = 1080.0) }, 30),
            weekSeconds = 6 * 3600.0 + 1200,
        )
        val last = app.homeplay.ui.LastPlayed("music", "Get Lucky", "Daft Punk", "http://127.0.0.1:9/cover/c1", null, null)
        shot("home_tall") { app.homeplay.ui.HomeScreen(preview = d, previewLast = last) }
    }
    @Test fun reportProblem() {
        app.homeplay.data.EventLog.init(RuntimeEnvironment.getApplication())
        app.homeplay.data.EventLog.clear()
        listOf("Audium in the background", "Connection lost", "Waiting for audio from the server (no data for 5s)",
            "Playback stopped: ERROR_CODE_IO_NETWORK_CONNECTION_FAILED SocketTimeoutException timeout", "Reconnecting in 2s (try 1)",
            "Connection available", "Trying again (connection back)", "Audio flowing again after 41s", "Audium opened").forEach { app.homeplay.data.EventLog.add(it) }
        shot("report_problem") { app.homeplay.ui.ReportProblemScreen() }
    }

    @Test fun backgroundCard() = shot("background_card") {
        androidx.compose.foundation.layout.Column { androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(40.dp)); app.homeplay.ui.BackgroundCard(preview = true) }
    }
    @Test @Config(qualifiers = "w400dp-h1100dp-night-xxhdpi") fun discover() {
        val now = System.currentTimeMillis()
        fun t(a: String, title: String, seed: String, st: app.homeplay.data.Discover.State, n: Int, keep: String = "") =
            app.homeplay.data.Discover.Trial(a, n, n, title, "http://127.0.0.1:9/cover/c$n", seed, now, st, "s$n", 0, keep)

        val d = app.homeplay.data.Discover.Data(
            trials = listOf(
                t("Justice", "D.A.N.C.E.", "Daft Punk", app.homeplay.data.Discover.State.READY, 1),
                t("Phoenix", "Lisztomania", "Tame Impala", app.homeplay.data.Discover.State.READY, 2),
                t("Khruangbin", "Time (You and I)", "Tame Impala", app.homeplay.data.Discover.State.READY, 3),
                t("MGMT", "Electric Feel", "Daft Punk", app.homeplay.data.Discover.State.KEEPING, 4, "Oracular Spectacular"),
                t("Cassius", "Feeling for You", "Daft Punk", app.homeplay.data.Discover.State.FETCHING, 5),
                t("Parcels", "Tieduprightnow", "Daft Punk", app.homeplay.data.Discover.State.FETCHING, 6),
            ),
            kept = 4,
        )
        app.homeplay.data.Discover.data.value = d
        shot("discover") {
            androidx.compose.foundation.layout.Column {
                app.homeplay.ui.DiscoverCard(preview = true)
                app.homeplay.ui.DiscoverScreen(preview = d)
            }
        }
    }

    // Large text and a narrow screen, where words are most likely to be cut off.
    private fun tight() { prefix = "tight_"; RuntimeEnvironment.setFontScale(1.3f) }
    @Test @Config(qualifiers = "w340dp-h1500dp-night-xhdpi") fun tight_booksHome() { tight(); booksHomeTall() }
    @Test @Config(qualifiers = "w340dp-h1500dp-night-xhdpi") fun tight_podcastsHome() { tight(); podcastsHome() }
    @Test @Config(qualifiers = "w340dp-h1500dp-night-xhdpi") fun tight_settings() { tight(); settings() }
    @Test @Config(qualifiers = "w340dp-h1500dp-night-xhdpi") fun tight_stats() { tight(); statsAll() }
    @Test @Config(qualifiers = "w340dp-h1500dp-night-xhdpi") fun tight_albumPage() { tight(); albumPage() }

    // Placeholder shapes while a page loads.
    @Test fun skeletons() = shot("skeletons") {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
            app.homeplay.ui.ScreenScaffold("Music") { item { app.homeplay.ui.SkeletonPage(app.homeplay.ui.Skeleton.SHELVES) } }
        }
    }
    @Test fun skeletonsRows() = shot("skeletons_rows") { app.homeplay.ui.ScreenScaffold("New Episodes") { item { app.homeplay.ui.SkeletonPage(app.homeplay.ui.Skeleton.ROWS) } } }

    // A phone held sideways, and a tablet.
    @Test @Config(qualifiers = "w860dp-h392dp-land-night-xhdpi") fun side_music() { prefix = "side_"; nowPlayingMusic() }
    @Test @Config(qualifiers = "w860dp-h392dp-land-night-xhdpi") fun side_book() { prefix = "side_"; nowPlayingBook() }
    @Test @Config(qualifiers = "w860dp-h392dp-land-night-xhdpi") fun side_podcast() { prefix = "side_"; nowPlayingPodcast() }
    @Test @Config(qualifiers = "w860dp-h392dp-land-night-xhdpi") fun side_radio() { prefix = "side_"; nowPlayingRadio() }
    @Test @Config(qualifiers = "w860dp-h392dp-land-night-xhdpi") fun side_album() { prefix = "side_"; albumPage() }
    @Test @Config(qualifiers = "w860dp-h392dp-land-night-xhdpi") fun side_stats() { prefix = "side_"; statsAll() }
    private fun wholeApp(name: String, tab: Int) {
        Prefs.startOnHome = false; Prefs.lastTab = tab
        val player = ExoPlayer.Builder(RuntimeEnvironment.getApplication()).build()
        player.setMediaItem(app.homeplay.playback.Items.build("nd:s1", android.net.Uri.parse("http://127.0.0.1:9/s1"), "Get Lucky", "Daft Punk", "RAM", "http://127.0.0.1:9/cover/c1", androidx.core.os.bundleOf("kind" to "music")))
        shot(name) { App(player) }
    }
    @Test @Config(qualifiers = "w860dp-h392dp-land-night-xhdpi") fun side_app() = wholeApp("side_app", 1)
    @Test @Config(qualifiers = "w1200dp-h800dp-land-night-hdpi") fun tablet_app() = wholeApp("tablet_app", 1)
    @Test @Config(qualifiers = "w800dp-h1200dp-night-hdpi") fun tablet_player() { prefix = "tablet_"; nowPlayingMusic() }
    @Test @Config(qualifiers = "w400dp-h1300dp-night-xhdpi") fun radioTall() { prefix = "tall_"; radioHome() }
    @Test @Config(qualifiers = "w400dp-h1300dp-notnight-xhdpi") fun light_radioTall() { prefix = "light_tall_"; radioHome() }

    @Test fun places() {
        val now = System.currentTimeMillis()
        app.homeplay.data.PlaceHistory.played("b1", 21_000.0, 23_400.0, now - 90_000_000, now - 87_000_000, asleep = true)
        app.homeplay.data.PlaceHistory.jumped("b1", 23_400.0, 21_900.0, now - 9_000_000)
        app.homeplay.data.PlaceHistory.played("b1", 21_900.0, 23_000.0, now - 8_990_000, now - 7_800_000)
        val snap = app.homeplay.ui.Snap("m", "Project Hail Mary", "Andy Weir", null, true, false, 0, 0, "book", "b1", 1f, false, 0, false, false, 23_000.0, 58_000.0)
        shot("places") { Surfaced { app.homeplay.ui.PlacesSheet(snap, detail.chapters) {} } }
    }
    @Test fun undoJump() {
        app.homeplay.playback.JumpLog.clear()
        app.homeplay.playback.JumpLog.add("b1", 21_000.0, 23_000.0)
        prefix = "undo_"
        nowPlayingBook()
    }
    @Composable private fun Surfaced(content: @Composable () -> Unit) =
        androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxSize()) { androidx.compose.foundation.layout.Column { content() } }

    @Test @Config(qualifiers = "w400dp-h1700dp-night-xxhdpi") fun seriesMissing() {
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "missing").mkdirs()
        java.io.File(RuntimeEnvironment.getApplication().filesDir, "missing/s1.json").writeText("""{"at":1,"books":[
            {"asin":"a","title":"Babylon's Ashes","author":"","number":"6","release":"2016-12-06","cover":"http://127.0.0.1:9/m1","link":""},
            {"asin":"b","title":"A Brand New One","author":"","number":"10","release":"2099-03-04","cover":"http://127.0.0.1:9/m2","link":""}]}""")
        prefix = "missing_"
        seriesPage()
    }
    private val lists get() = listOf(
        app.homeplay.data.AbsCollection("c1", "Space Operas", "Big ships, long journeys.", books.take(4), false),
        app.homeplay.data.AbsCollection("p1", "Holiday Listening", "", books.drop(2), true),
        app.homeplay.data.AbsCollection("p2", "For the Car", "", books.take(1), true),
    )
    @Test fun collections() { LoadCache.put("collections-lib1", lists); shot("collections") { app.homeplay.ui.CollectionsScreen("lib1") } }
    @Test fun collectionPage() { LoadCache.put("collections-lib1", lists); shot("collection_page") { app.homeplay.ui.CollectionScreen(app.homeplay.ui.Screen.CollectionPage("lib1", "cc1", "Space Operas")) } }
    @Test fun collectionPicker() { LoadCache.put("collections-lib1", lists); shot("collection_picker") { Surfaced { app.homeplay.ui.CollectionPickerBody(books[4].copy(libraryId = "lib1")) } } }
    @Test fun widgets() {
        val ctx = RuntimeEnvironment.getApplication()
        val art = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also { Canvas(it).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 300f, 300f, 0xFF8E2DE2.toInt(), 0xFF4A00E0.toInt(), Shader.TileMode.CLAMP) }) }
        val s = app.homeplay.playback.PlayerWidget.State("Project Hail Mary", "Chapter 6", "x", true, 400, true, false, app.homeplay.playback.PlayerWidget.tint(art))
        val cover = app.homeplay.playback.PlayerWidget.rounded(art, 216)
        shot("widgets") {
            androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                for ((layout, w, h) in listOf(Triple(R.layout.widget_wide, 360, 76), Triple(R.layout.widget_big, 360, 180), Triple(R.layout.widget_small, 160, 160)))
                    for (state in if (layout == R.layout.widget_wide) listOf(s, s.copy(title = "Get Lucky", sub = "Daft Punk", spoken = false, playing = false), null) else listOf(s))
                        androidx.compose.ui.viewinterop.AndroidView({ app.homeplay.playback.PlayerWidget.views(ctx, layout, state, if (state == null) null else cover).apply(it, android.widget.FrameLayout(it)) }, Modifier.size(w.dp, h.dp))
            }
        }
    }
}

class ScreenshotTestA : ScreenshotTest(0)
class ScreenshotTestB : ScreenshotTest(1)
class ScreenshotTestC : ScreenshotTest(2)
