package cz.foxel.cleanos

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** Zkouší skutečné příkazy ve skutečném Androidu přes stejné spojení jako v telefonu. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class PhoneTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val arguments = InstrumentationRegistry.getArguments()
    private val adb = Adb.get(context)

    @Before fun connect() {
        if (adb.isConnected || arguments.getString("code") != null) return
        assertTrue("spojení", runBlocking { adb.connect(arguments.getString("port", "5555").toInt()) })
    }

    @Test fun a_prikazy() = runBlocking {
        assertTrue(adb.run("id").output.contains("uid="))
        assertEquals(ShellResult("příliš žluťoučký", 0), adb.run("echo 'příliš žluťoučký'"))
        assertEquals(7, adb.run("(exit 7)").code)
        assertTrue("dlouhý výstup", adb.run("dumpsys package").output.length > 300_000)
        repeat(30) { assertEquals("$it", adb.run("echo $it").output) }
    }

    @Test fun b_odebrani_a_vraceni() = runBlocking {
        val installed = Cleaner.parsePackages(adb.run("pm list packages --user 0 -s -e").output)
        val name = listOf("com.google.android.apps.photos", "com.google.android.deskclock", "com.android.traceur", "com.android.egg", "com.android.printspooler").first { it in installed }
        val item = Junk(name, name, Group.EXTRAS)
        val cleaner = Cleaner(adb) { it == name }
        val removed = cleaner.remove(item)
        assertTrue(removed.toString(), removed.ok)
        assertTrue(name !in Cleaner.parsePackages(adb.run("pm list packages --user 0 -e").output))
        val back = cleaner.restore(item)
        assertTrue(back.toString(), back.ok)
    }

    @Test fun c_upravy_tam_a_zpet() = runBlocking {
        val report = StringBuilder()
        var failed = 0
        Pixelizer.steps.forEach { step ->
            val before = step.isOn(adb)
            if (before == null) {
                report.appendLine("${step.id}: nejde tu použít")
                return@forEach
            }
            val outcome = step.apply(adb)
            val on = step.isOn(adb)
            val undone = if (before) "-" else { step.undo(adb, outcome.saved); step.isOn(adb).toString() }
            val fine = outcome.ok && on == true && (before || undone == "false")
            if (!fine) failed++
            report.appendLine("${step.id}: ${if (fine) "v pořádku" else "CHYBA"} (před $before, po $on, po vrácení $undone) ${outcome.detail}")
        }
        println("VYSLEDEK\n$report")
        android.util.Log.i("CleanTest", report.toString())
        assertEquals(report.toString(), 0, failed)
    }

    @Test fun d_zaznam_a_animace() = runBlocking {
        val log = FoldCheck(adb).record(4) {}
        android.util.Log.i("CleanTest", log.take(3000))
        assertTrue(log, log.contains("Awake"))
        assertTrue(Pixelizer.setAnimationSpeed(adb, "0.5"))
        assertTrue(Pixelizer.setAnimationSpeed(adb, "1"))
    }

    @Test fun e_tapety() {
        Paper.entries.forEach { assertNotNull(it.draw(1080, 1200)) }
        Paper.LAGOON.setAsWallpaper(context)
    }

    /** Bezdrátové párování kódem, kód a port předává skript. */
    @Test fun f_parovani() = runBlocking {
        val code = arguments.getString("code")
        assumeTrue(code != null)
        assertTrue(adb.pair(arguments.getString("pairPort")!!.toInt(), code!!))
        assertTrue("připojení po spárování", adb.connect(arguments.getString("tlsPort")!!.toInt()))
        assertTrue(adb.run("id").output.contains("shell"))
    }
}
