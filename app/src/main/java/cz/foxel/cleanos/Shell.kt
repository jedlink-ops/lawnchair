package cz.foxel.cleanos

/** Výsledek příkazu spuštěného s právy ladění. */
data class ShellResult(val output: String, val code: Int) {
    val ok get() = code == 0 && !output.contains("Failure [") && !output.contains("Exception occurred")
}

/** Místo, kde se příkazy spouští. V testech ho nahradí náhražka. */
interface Shell {
    suspend fun run(command: String): ShellResult
}

object ShellText {
    private const val MARK = "__CLEANOS_KOD__"
    private val packageName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")

    /** Přidá na konec návratový kód, ladění ho samo neposílá. */
    fun wrap(command: String) = "{ $command ; } 2>&1; echo $MARK\$?"

    fun parse(raw: String): ShellResult {
        val at = raw.lastIndexOf(MARK)
        if (at < 0) return ShellResult(raw.trim(), -1)
        return ShellResult(raw.substring(0, at).trim(), raw.substring(at + MARK.length).trim().toIntOrNull() ?: -1)
    }

    /** Do příkazu se dostane jen skutečný název balíčku. */
    fun pkg(name: String): String {
        require(packageName.matches(name)) { "Neplatný název balíčku: $name" }
        return name
    }

    /** Hodnota nastavení v jednoduchých uvozovkách. */
    fun quote(value: String) = "'" + value.replace("'", "'\\''") + "'"
}
