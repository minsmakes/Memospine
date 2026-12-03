package app.pageheld

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class AtmosphereTest {
    private val runner get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = runner.targetContext

    private inline fun <T> NotebookDb.useDatabase(block: (NotebookDb) -> T): T =
        try { block(this) } finally { close() }

    @Test fun upgradeVersionSixAndFinalizeReopenedDraft() = runBlocking {
        val name = "v22-upgrade-" + uid()
        val layout = DiaryLayout(sheetIds=listOf("leaf"), lines=listOf(
            InkLine(0, -1234, .005f, listOf(NibPoint(.2f,.3f,.6f)), 2))).encode()
        fun open() = Room.databaseBuilder(ctx, NotebookDb::class.java, name)
            .addMigrations(atmosphereMigration).addCallback(libraryIntegrity).build()
        try {
            ctx.openOrCreateDatabase(name, 0, null).use { db ->
                runner.context.assets.open("memospine-v22-schema.sql").bufferedReader().useLines {
                    lines -> lines.forEach(db::execSQL)
                }
                db.execSQL("INSERT INTO LibraryBook VALUES('b','Sketchbook',1,1,1,'{}','{}','p')")
                db.execSQL("INSERT INTO Chapter VALUES('c','Journey',0,1,'b')")
                db.execSQL("INSERT INTO Page VALUES('p',7,'Before','Original','Daily Diary','Grid','Content','',NULL,NULL,'c','old.photo',1,'','Rainy',?,1,'b')", arrayOf(layout))
                db.execSQL("INSERT INTO DiaryLocation VALUES('l','p',0,'Garden',52.5,13.4,NULL,'','old.photo')")
                db.version = 6
            }
            open().useDatabase { db ->
                val notebook = Notebook(ctx, db)
                val page = db.journal().page("p")!!
                assertEquals(layout, page.notebookLayout)
                assertEquals(listOf("Content"), page.emotions())
                assertEquals("Rainy", page.weather)
                assertNull(page.weatherObserved)
                assertTrue(page.draft)
                val editor = WritingSession(page, notebook, this, initialPlaces=db.journal().locationsFor("p"))
                editor.manualWeather("Snowy", -2.0)
                editor.update(editor.page.withEmotions(listOf("Peaceful","Tired","At home")))
                delay(750)
                assertEquals(page, notebook.dao.page("p"))
                val kept = CompletableDeferred<Page>()
                editor.leave(false, keepDraft = true) { kept.complete(it) }
                assertTrue(withTimeout(5000) { kept.await() }.draft)
            }
            open().useDatabase { db ->
                val notebook = Notebook(ctx, db)
                val draft = db.journal().page("p")!!
                assertTrue(draft.draft)
                assertEquals(listOf("Peaceful","Tired","At home"), draft.emotions())
                val abandoned = WritingSession(draft, notebook, this)
                abandoned.manualWeather("Sunny", 20.0)
                abandoned.leave(false) { assertEquals(draft, it) }
                assertEquals(draft, db.journal().page("p"))
                val editor = WritingSession(draft, notebook, this, initialPlaces=db.journal().locationsFor("p"))
                val done = CompletableDeferred<Page>()
                editor.leave(true) { done.complete(it) }
                assertFalse(withTimeout(5000) { done.await() }.draft)
                val page = notebook.library.pages("b").first().single()
                assertEquals("p", page.id)
                assertEquals("Snowy", page.weather)
                assertEquals("old.photo", page.media)
                assertEquals("c", page.chapter)
                assertEquals(DiaryLayout.read(draft).lines, DiaryLayout.read(page).lines)
                assertEquals("l", db.journal().locationsFor("p").single().id)
                val cleared = page.withEmotions(emptyList()).copy(weather="", temperatureC=null)
                db.journal().save(cleared)
                assertEquals(cleared, notebook.library.pages("b").first().single())
                db.journal().removePage("p")
                assertTrue(db.journal().locationsFor("p").isEmpty())
            }
        } finally { ctx.deleteDatabase(name) }
        Unit
    }

    @Test fun historicalObservationsRejectForecastsDistantStationsAndMissingWeather() {
        val timestamp = Instant.parse("2025-11-17T11:00:00Z").toEpochMilli()
        val station = JSONObject().put("id",1).put("station_name","Berlin")
            .put("observation_type","historical").put("distance",4200)
        val row = JSONObject().put("timestamp","2025-11-17T11:00:00Z").put("source_id",1)
            .put("icon","rain").put("temperature",3.5)
        val sample = JSONObject().put("weather",JSONArray().put(row)).put("sources",JSONArray().put(station))
        val observed = BrightSky.parse(sample, timestamp)!!
        assertEquals("Rainy", observed.condition)
        assertEquals(timestamp, observed.observed)
        assertNull(BrightSky.parse(sample,timestamp + 2*3_600_000))
        station.put("observation_type","forecast")
        assertNull(BrightSky.parse(sample,timestamp))
        station.put("observation_type","current").put("distance",60000)
        assertNull(BrightSky.parse(sample,timestamp))
        station.put("distance",1000)
        row.put("fallback_source_ids",JSONObject().put("temperature",42))
        assertNull(BrightSky.parse(sample,timestamp))
        row.remove("fallback_source_ids")
        row.remove("icon")
        row.remove("temperature")
        assertNull(BrightSky.parse(sample,timestamp))
    }

    @Test fun bookMetadataSurvivesEncryptedRestoreWithBookBoundariesAndPrivacy() = runBlocking {
        val archive = java.io.File(ctx.cacheDir, uid())
        val passphrase = "book metadata test"
        try {
            val first = LibraryBook(title="Winter pages")
            val second = LibraryBook(title="Another book")
            val original = Page(bookId=first.id, title="Morning", temperatureC=-4.5,
                weather="Snowy", weatherSource="manual", entryZone="Europe/Berlin",
                hideAtmosphere=true).withEmotions(listOf("Peaceful","My winter mood"))
            Room.inMemoryDatabaseBuilder(ctx, NotebookDb::class.java).build().useDatabase { db ->
                db.library().insert(first)
                db.library().insert(second)
                db.journal().save(original)
                db.journal().save(Page(bookId=second.id, title="Summer", temperatureC=24.0))
                backup(Notebook(ctx,db),android.net.Uri.fromFile(archive),passphrase)
            }
            Room.inMemoryDatabaseBuilder(ctx, NotebookDb::class.java).build().useDatabase { db ->
                val notebook = Notebook(ctx,db)
                restore(notebook,android.net.Uri.fromFile(archive),passphrase)
                restore(notebook,android.net.Uri.fromFile(archive),passphrase)
                val restored = db.library().pages(first.id).first().single()
                assertEquals(original.id, restored.id)
                assertEquals(original.emotions(), restored.emotions())
                assertEquals(original.temperatureC, restored.temperatureC)
                assertEquals(original.weather, restored.weather)
                assertTrue(restored.hideAtmosphere)
                assertEquals(24.0, db.library().pages(second.id).first().single().temperatureC)
            }
        } finally { archive.delete() }
        Unit
    }

    @Test fun explicitlyRequestedLiveObservation() = runBlocking {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("liveWeather") == "true")
        val stamp = Instant.parse("2025-11-17T11:00:00Z").toEpochMilli()
        val snapshot = withTimeout(15000) { BrightSky.observation(52.5, 13.4, stamp) }
        assertNotNull(snapshot)
        assertEquals(stamp, snapshot!!.observed)
        assertTrue(snapshot.station.orEmpty().contains("Berlin"))
        assertEquals(4.5, snapshot.celsius)
    }

    @Test fun measuredInkTimesSurviveEditingAndReopen() {
        val line = InkLine(0, -23456, .006f, listOf(NibPoint(.1f,.2f,.85f,0),
            NibPoint(.2f,.25f,.92f,11),NibPoint(.45f,.5f,.98f,31)), INK_BALLPOINT)
        val art = DiaryLayout(lines=listOf(line))
        assertEquals(art, DiaryLayout.read(Page(notebookLayout=art.encode())))
        val frame = InkFrame(1000f,600f,7f)
        val shifted = transformInk(listOf(line), frame, androidx.compose.ui.geometry.Offset.Zero,
            androidx.compose.ui.geometry.Offset(20f,30f)).single()
        assertEquals(listOf(0,11,31), shifted.points.map { it.elapsedMs })
    }
}
