package cz.foxel.cleanos

enum class JunkState { INSTALLED, DISABLED, REMOVED, MISSING }

/** Proč aplikaci teď odebrat nejde. */
sealed interface Obstacle {
    data class NeedsApp(val packageName: String) : Obstacle
    data class NeedsRole(val packageName: String, val role: String) : Obstacle
}

data class Change(val junk: Junk, val ok: Boolean, val detail: String)

/** Odebírání a vracení aplikací. Nic nemaže natrvalo, aplikace zůstává v systémové části telefonu. */
class Cleaner(
    private val shell: Shell,
    private val allowed: (String) -> Boolean = { Catalog.find(it) != null },
) {

    /** Stav všech položek seznamu podle balíčků v telefonu. */
    suspend fun states(): Map<String, JunkState> {
        val active = packages("pm list packages --user 0 -e")
        val disabled = packages("pm list packages --user 0 -d")
        val known = packages("pm list packages --user 0 -u")
        return Catalog.items.associate {
            val name = it.packageName
            name to when (name) {
                in active -> JunkState.INSTALLED
                in disabled -> JunkState.DISABLED
                in known -> JunkState.REMOVED
                else -> JunkState.MISSING
            }
        }
    }

    suspend fun obstacle(junk: Junk): Obstacle? {
        val replacement = junk.replacement ?: return null
        if (replacement !in packages("pm list packages --user 0 -e ${ShellText.pkg(replacement)}")) {
            return Obstacle.NeedsApp(replacement)
        }
        val role = junk.role ?: return null
        val holders = shell.run("cmd role get-role-holders --user 0 $role").output.split(';', '\n').map { it.trim() }
        return if (replacement in holders) null else Obstacle.NeedsRole(replacement, role)
    }

    suspend fun remove(junk: Junk): Change {
        require(allowed(junk.packageName)) { "Mimo seznam" }
        when (val obstacle = obstacle(junk)) {
            is Obstacle.NeedsApp -> return Change(junk, false, "Nejdřív nainstaluj náhradu od Googlu")
            is Obstacle.NeedsRole -> return Change(junk, false, "Nejdřív nastav aplikaci od Googlu jako výchozí")
            null -> Unit
        }
        val name = ShellText.pkg(junk.packageName)
        shell.run("am force-stop --user 0 $name")
        val removed = shell.run("pm uninstall -k --user 0 $name")
        if (!isActive(name)) return Change(junk, true, "Odebráno")
        // Některé aplikace Samsung odebrat nedovolí, vypnout ano.
        val disabled = shell.run("pm disable-user --user 0 $name")
        if (!isActive(name)) return Change(junk, true, "Vypnuto")
        return Change(junk, false, (removed.output + " " + disabled.output).trim().take(160).ifEmpty { "Systém to nedovolil" })
    }

    suspend fun restore(junk: Junk): Change {
        val name = ShellText.pkg(junk.packageName)
        shell.run("cmd package install-existing --user 0 $name")
        val result = shell.run("pm enable --user 0 $name")
        val ok = isActive(name)
        return Change(junk, ok, if (ok) "Vráceno" else result.output.take(160))
    }

    private suspend fun isActive(name: String) = name in packages("pm list packages --user 0 -e $name")

    /** Hledaný text v „pm list packages“ je jen část názvu, proto se vrací celé názvy k porovnání. */
    private suspend fun packages(command: String): Set<String> = parsePackages(shell.run(command).output)

    companion object {
        fun parsePackages(output: String): Set<String> =
            output.lineSequence().map { it.trim() }.filter { it.startsWith("package:") }.map { it.removePrefix("package:") }.toSet()
    }
}
