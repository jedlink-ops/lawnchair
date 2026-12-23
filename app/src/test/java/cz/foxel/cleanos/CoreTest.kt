package cz.foxel.cleanos

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Napodobený telefon: balíčky, nastavení a role. */
class FakePhone(installed: Set<String>) : Shell {
    val active = installed.toMutableSet()
    val disabled = mutableSetOf<String>()
    val removed = mutableSetOf<String>()
    val stubborn = mutableSetOf<String>()
    val settings = mutableMapOf<String, String>()
    val roles = mutableMapOf<String, String>()
    val log = mutableListOf<String>()

    override suspend fun run(command: String): ShellResult {
        log += command
        val words = command.split(' ')
        val last = words.last()
        fun list(set: Set<String>, filter: String) = set.filter { it.contains(filter) }.joinToString("\n") { "package:$it" }
        return when {
            command.startsWith("pm list packages") -> {
                val filter = if (last.startsWith("-")) "" else last
                ShellResult(
                    when {
                        " -e" in command -> list(active, filter)
                        " -d" in command -> list(disabled, filter)
                        else -> list(active + disabled + removed, filter)
                    }, 0,
                )
            }
            command.startsWith("pm uninstall") ->
                if (last in stubborn) ShellResult("Failure [DELETE_FAILED_INTERNAL_ERROR]", 1)
                else { active -= last; removed += last; ShellResult("Success", 0) }
            command.startsWith("pm disable-user") -> { active -= last; disabled += last; ShellResult("", 0) }
            command.startsWith("cmd package install-existing") -> { if (removed.remove(last)) active += last; ShellResult("", 0) }
            command.startsWith("pm enable") -> { if (disabled.remove(last)) active += last; ShellResult("", 0) }
            command.startsWith("settings get") -> ShellResult(settings[words[2] + "/" + words[3]] ?: "null", 0)
            command.startsWith("settings put") -> { settings[words[2] + "/" + words[3]] = words[4].trim('\''); ShellResult("", 0) }
            command.startsWith("settings delete") -> { settings.remove(words[2] + "/" + words[3]); ShellResult("", 0) }
            command.startsWith("cmd role get-role-holders") -> ShellResult(roles[last].orEmpty(), 0)
            command.startsWith("cmd role add-role-holder") -> { roles[words[5]] = words[6]; ShellResult("", 0) }
            else -> ShellResult("", 0)
        }
    }
}

class CoreTest {
    @Test fun `kod a vystup se oddeli`() {
        assertEquals(ShellResult("ahoj\nsvete", 0), ShellText.parse("ahoj\nsvete\n__CLEANOS_KOD__0\n"))
        assertEquals(3, ShellText.parse("__CLEANOS_KOD__3").code)
        assertEquals(-1, ShellText.parse("useknuto").code)
    }

    @Test fun `pozna konec vystupu`() {
        fun ends(text: String) = ShellText.isComplete(Output().apply { write(text.toByteArray()) })
        assertFalse(ends(""))
        assertFalse(ends("text\n"))
        assertFalse(ends("x__CLEANOS_KOD__"))
        assertFalse(ends("x__CLEANOS_KOD__12"))
        assertTrue(ends("ž".repeat(500) + "__CLEANOS_KOD__12\n"))
    }

    @Test fun `nepodarene cteni neni uklizeny telefon`() {
        val broken = object : Shell {
            override suspend fun run(command: String) = ShellResult("", -3)
        }
        assertThrows(IllegalStateException::class.java) { runBlocking { Cleaner(broken).states() } }
    }

    @Test fun `do prikazu neprojde nic cizi`() {
        listOf("a; rm -rf /", "com.x && reboot", "", "com", "com.x\nreboot", "\$(id).b").forEach {
            assertThrows(IllegalArgumentException::class.java) { ShellText.pkg(it) }
        }
        assertEquals("'it'\\''s'", ShellText.quote("it's"))
    }

    @Test fun `seznam je platny a bez dulezitych casti systemu`() {
        val forbidden = listOf(
            "launcher", "android.systemui", "incallui", "telephonyui", "providers", "honeyboard", "knox", "networkstack", "wifi.", "biometrics",
            "packageinstaller", "com.android.", "com.google.", "sm.policy", "kgclient",
        )
        Catalog.items.forEach { item ->
            ShellText.pkg(item.packageName)
            forbidden.forEach { assertFalse("${item.packageName} obsahuje $it", item.packageName.contains(it)) }
            item.replacement?.let(ShellText::pkg)
            assertTrue(item.name.isNotBlank())
        }
        assertEquals(Catalog.items.size, Catalog.items.map { it.packageName }.toSet().size)
        assertTrue(Catalog.recommended.size > 35)
    }

    @Test fun `odebere a vrati`() = runBlocking {
        val bixby = Catalog.find("com.samsung.android.bixby.agent")!!
        val phone = FakePhone(setOf(bixby.packageName, "com.samsung.android.bixby.agent.dummy"))
        val cleaner = Cleaner(phone)
        assertTrue(cleaner.remove(bixby).ok)
        assertEquals(JunkState.REMOVED, cleaner.states()[bixby.packageName])
        assertTrue("podobný název zůstal", "com.samsung.android.bixby.agent.dummy" in phone.active)
        assertTrue(cleaner.restore(bixby).ok)
        assertEquals(JunkState.INSTALLED, cleaner.states()[bixby.packageName])
    }

    @Test fun `co nejde odebrat, vypne`() = runBlocking {
        val tips = Catalog.find("com.samsung.android.app.tips")!!
        val phone = FakePhone(setOf(tips.packageName)).apply { stubborn += tips.packageName }
        val change = Cleaner(phone).remove(tips)
        assertTrue(change.ok)
        assertEquals("Vypnuto", change.detail)
        assertEquals(JunkState.DISABLED, Cleaner(phone).states()[tips.packageName])
    }

    @Test fun `bez nahrady nic neodebere`() = runBlocking {
        val messages = Catalog.find("com.samsung.android.messaging")!!
        val google = "com.google.android.apps.messaging"
        val phone = FakePhone(setOf(messages.packageName))
        assertFalse(Cleaner(phone).remove(messages).ok)
        phone.active += google
        assertFalse("není výchozí", Cleaner(phone).remove(messages).ok)
        phone.roles["android.app.role.SMS"] = google
        assertTrue(Cleaner(phone).remove(messages).ok)
    }

    @Test fun `telefon a zpravy vzdy vyzaduji vychozi nahradu`() {
        listOf("com.samsung.android.dialer", "com.samsung.android.messaging").forEach {
            val item = Catalog.find(it)!!
            assertTrue(item.role != null && item.careful)
        }
        Catalog.swaps.forEach { swap -> assertTrue(swap.replacement == "com.android.chrome" || Catalog.googleApps.any { it.first == swap.replacement }) }
    }

    @Test fun `mimo seznam nic neodebere`() {
        val phone = FakePhone(setOf("com.android.systemui"))
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { Cleaner(phone).remove(Junk("com.android.systemui", "Systém", Group.EXTRAS)) }
        }
        assertTrue(phone.log.none { it.startsWith("pm uninstall") })
    }

    @Test fun `nastaveni se vrati na puvodni hodnotu`() = runBlocking {
        val phone = FakePhone(emptySet())
        phone.settings["global/window_animation_scale"] = "0.5"
        val step = Pixelizer.find("animations")
        assertEquals(false, step.isOn(phone))
        val outcome = step.apply(phone)
        assertTrue(outcome.ok)
        assertEquals(true, step.isOn(phone))
        step.undo(phone, outcome.saved)
        assertEquals("0.5", phone.settings["global/window_animation_scale"])
        assertNull("dřív nenastavené se smaže", phone.settings["global/transition_animation_scale"])
    }

    @Test fun `role se vrati puvodni aplikaci`() = runBlocking {
        val phone = FakePhone(setOf("com.android.chrome", "com.sec.android.app.sbrowser"))
        phone.roles["android.app.role.BROWSER"] = "com.sec.android.app.sbrowser"
        val step = Pixelizer.find("browser")
        val outcome = step.apply(phone)
        assertTrue(outcome.ok)
        step.undo(phone, outcome.saved)
        assertEquals("com.sec.android.app.sbrowser", phone.roles["android.app.role.BROWSER"])
        phone.active -= "com.android.chrome"
        assertNull(step.isOn(phone))
    }

    @Test fun `zaznam zavreni se precte`() {
        val sample = FoldCheck.parse(5, "mWakefulness=Awake\npolicy=DIM\nmActualBacklight=0.31\n0\ntopResumedActivity=ActivityRecord{1 u0 cz.foxel.pixel/app.lawnchair.LawnchairLauncher t2}")
        assertEquals("DIM", sample.policy)
        assertEquals("0.31", sample.brightness)
        assertEquals("poloha 0", sample.state)
        assertEquals("cz.foxel.pixel/app.lawnchair.LawnchairLauncher", sample.top)
    }
}
