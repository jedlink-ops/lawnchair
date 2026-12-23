package cz.foxel.cleanos

/** Jedna úprava směrem k Pixelu. */
sealed class Step(val id: String, val title: String, val about: String, val recommended: Boolean) {
    /** Je už nastavená? Null znamená, že v tomto telefonu nejde použít. */
    abstract suspend fun isOn(shell: Shell): Boolean?

    /** Zapne úpravu a vrátí údaj potřebný k vrácení. */
    abstract suspend fun apply(shell: Shell): Outcome
    abstract suspend fun undo(shell: Shell, saved: String): Boolean
}

data class Outcome(val ok: Boolean, val saved: String, val detail: String = "")

/** Změna hodnot v nastavení systému s možností vrátit původní. */
class SettingStep(
    id: String,
    title: String,
    about: String,
    recommended: Boolean,
    private val values: List<Triple<String, String, String>>,
    /** Úprava se nabídne jen tam, kde systém klíč zná. */
    private val onlyIfPresent: Boolean = false,
) : Step(id, title, about, recommended) {

    private suspend fun read(shell: Shell, space: String, key: String) = shell.run("settings get $space $key").output.trim()

    override suspend fun isOn(shell: Shell): Boolean? {
        val current = values.map { (space, key, _) -> read(shell, space, key) }
        if (onlyIfPresent && current.any { it == "null" || it.isEmpty() }) return null
        return values.indices.all { same(current[it], values[it].third) }
    }

    override suspend fun apply(shell: Shell): Outcome {
        val old = values.map { (space, key, _) -> read(shell, space, key) }.joinToString("\n")
        values.forEach { (space, key, value) -> shell.run("settings put $space $key ${ShellText.quote(value)}") }
        val ok = values.all { (space, key, value) -> same(read(shell, space, key), value) }
        return Outcome(ok, old, if (ok) "" else "Systém hodnotu nepřijal")
    }

    override suspend fun undo(shell: Shell, saved: String): Boolean {
        val old = saved.split("\n")
        values.forEachIndexed { index, (space, key, _) ->
            val value = old.getOrElse(index) { "null" }
            shell.run(if (value == "null" || value.isEmpty()) "settings delete $space $key" else "settings put $space $key ${ShellText.quote(value)}")
        }
        return true
    }

    /** 1 a 1.0 je totéž. */
    private fun same(a: String, b: String): Boolean {
        val x = a.toDoubleOrNull()
        val y = b.toDoubleOrNull()
        return if (x != null && y != null) x == y else a == b
    }
}

/** Nastaví aplikaci jako výchozí pro danou úlohu. */
class RoleStep(
    id: String,
    title: String,
    about: String,
    recommended: Boolean,
    private val role: String,
    val packageName: String,
) : Step(id, title, about, recommended) {

    private suspend fun holder(shell: Shell) =
        shell.run("cmd role get-role-holders --user 0 $role").output.split(';', '\n').map { it.trim() }.firstOrNull { it.contains('.') && !it.contains(' ') }.orEmpty()

    override suspend fun isOn(shell: Shell): Boolean? {
        if (!installed(shell, packageName)) return null
        return holder(shell) == packageName
    }

    override suspend fun apply(shell: Shell): Outcome {
        if (!installed(shell, packageName)) return Outcome(false, "", "Aplikace není v telefonu")
        val old = holder(shell)
        val result = shell.run("cmd role add-role-holder --user 0 $role $packageName 0")
        val ok = holder(shell) == packageName
        return Outcome(ok, old, if (ok) "" else result.output.take(160))
    }

    override suspend fun undo(shell: Shell, saved: String): Boolean {
        if (saved.isEmpty()) return shell.run("cmd role remove-role-holder --user 0 $role $packageName 0").ok
        return shell.run("cmd role add-role-holder --user 0 $role ${ShellText.pkg(saved)} 0").ok
    }
}

/** Úprava popsaná příkazy. */
class CommandStep(
    id: String,
    title: String,
    about: String,
    recommended: Boolean,
    private val needs: String?,
    private val check: suspend (Shell) -> Boolean,
    private val on: List<String>,
    private val off: List<String>,
) : Step(id, title, about, recommended) {

    override suspend fun isOn(shell: Shell): Boolean? =
        if (needs != null && !installed(shell, needs)) null else check(shell)

    override suspend fun apply(shell: Shell): Outcome {
        val results = on.map { shell.run(it) }
        val ok = check(shell)
        return Outcome(ok, "", if (ok) "" else results.joinToString(" ") { it.output }.trim().take(160))
    }

    override suspend fun undo(shell: Shell, saved: String): Boolean {
        off.forEach { shell.run(it) }
        return !check(shell)
    }
}

private suspend fun installed(shell: Shell, name: String) =
    name in Cleaner.parsePackages(shell.run("pm list packages --user 0 -e ${ShellText.pkg(name)}").output)

object Pixelizer {
    const val FOXEL = "cz.foxel.pixel"
    private const val GBOARD = "com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME"
    private const val DOTS = "$FOXEL/com.android.launcher3.notification.NotificationListener"

    val steps: List<Step> = listOf(
        RoleStep("home", "Foxel jako plocha", "Launcher ve stylu Pixelu místo One UI", true, "android.app.role.HOME", FOXEL),
        CommandStep(
            "foxel", "Práva pro Foxel", "Tečky oznámení, návrhy podle používání, widgety a běh bez uspávání", true, FOXEL,
            check = { shell ->
                shell.run("settings get secure enabled_notification_listeners").output.contains("$FOXEL/") &&
                    shell.run("cmd appops get --user 0 $FOXEL GET_USAGE_STATS").output.contains("allow")
            },
            on = listOf(
                "cmd notification allow_listener $DOTS 0",
                "cmd appops set --user 0 $FOXEL GET_USAGE_STATS allow",
                "appwidget grantbind --package $FOXEL --user 0",
                "cmd deviceidle whitelist +$FOXEL",
                "cmd package compile -m speed-profile -f $FOXEL",
            ),
            off = listOf(
                "cmd notification disallow_listener $DOTS 0",
                "cmd appops set --user 0 $FOXEL GET_USAGE_STATS default",
                "appwidget revokebind --package $FOXEL --user 0",
                "cmd deviceidle whitelist -$FOXEL",
            ),
        ),
        RoleStep("dialer", "Telefon od Googlu", "Volání a přehled hovorů jako na Pixelu", true, "android.app.role.DIALER", "com.google.android.dialer"),
        RoleStep("sms", "Zprávy od Googlu", "SMS a RCS", true, "android.app.role.SMS", "com.google.android.apps.messaging"),
        RoleStep("browser", "Chrome jako prohlížeč", "Odkazy se otevřou v Chromu", true, "android.app.role.BROWSER", "com.android.chrome"),
        RoleStep("assistant", "Asistent od Googlu", "Podržení bočního tlačítka nebo gesto z rohu místo Bixby", true, "android.app.role.ASSISTANT", "com.google.android.googlequicksearchbox"),
        CommandStep(
            "keyboard", "Klávesnice Gboard", "Stejná klávesnice jako na Pixelu", true, "com.google.android.inputmethod.latin",
            check = { it.run("settings get secure default_input_method").output.trim() == GBOARD },
            on = listOf("ime enable --user 0 $GBOARD", "ime set --user 0 $GBOARD"),
            off = listOf("ime reset --user 0"),
        ),
        SettingStep("autofill", "Hesla z Googlu", "Vyplňování hesel ze Správce hesel Google", false, listOf(Triple("secure", "autofill_service", "com.google.android.gms/.autofill.service.AutofillService"))),
        SettingStep("blur", "Rozmazané pozadí", "Povolí rozmazání za okny, pokud ho telefon umí", true, listOf(Triple("global", "disable_window_blurs", "0"))),
        SettingStep(
            "animations", "Rychlost animací jako Pixel", "Všechny tři rychlosti animací na 1×", true,
            listOf(Triple("global", "window_animation_scale", "1"), Triple("global", "transition_animation_scale", "1"), Triple("global", "animator_duration_scale", "1")),
        ),
        CommandStep(
            "dark", "Tmavý režim", "V celém systému", false, null,
            check = { it.run("cmd uimode night").output.contains("yes") },
            on = listOf("cmd uimode night yes"),
            off = listOf("cmd uimode night no"),
        ),
        SettingStep("edge", "Bez panelu na kraji", "Schová boční panel Edge", true, listOf(Triple("secure", "edge_enable", "0")), onlyIfPresent = true),
        SettingStep(
            "dns", "Blokování reklam", "Zapne soukromé DNS od AdGuard. Většina reklam v aplikacích a na webu zmizí", false,
            listOf(Triple("global", "private_dns_specifier", "dns.adguard-dns.com"), Triple("global", "private_dns_mode", "hostname")),
        ),
    )

    fun find(id: String) = steps.first { it.id == id }

    /** Rychlosti animací k výběru. */
    suspend fun setAnimationSpeed(shell: Shell, scale: String): Boolean {
        require(scale.toDoubleOrNull() in listOf(0.0, 0.5, 0.75, 1.0))
        listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale").forEach { shell.run("settings put global $it $scale") }
        return shell.run("settings get global window_animation_scale").output.trim().toDoubleOrNull() == scale.toDouble()
    }
}
