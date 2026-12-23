package cz.foxel.cleanos

import java.io.ByteArrayOutputStream

/** Výsledek příkazu spuštěného s právy ladění. */
data class ShellResult(val output: String, val code: Int) {
    val ok get() = code == 0 && !output.contains("Failure [") && !output.contains("Exception occurred")
}

/** Místo, kde se příkazy spouští. V testech ho nahradí náhražka. */
interface Shell {
    suspend fun run(command: String): ShellResult

    /** Pro čtení stavu. Když čtení selže, ohlásí se chyba, aby se prázdný výsledek nebral jako pravda. */
    suspend fun read(command: String): String {
        val result = run(command)
        check(result.code == 0) { result.output.ifBlank { "Příkaz skončil kódem ${result.code}" }.take(200) }
        return result.output
    }
}

/** Výstup, ze kterého jde levně přečíst konec. */
class Output : ByteArrayOutputStream() {
    fun tail(): String = (count - 40).coerceAtLeast(0).let { String(buf, it, count - it, Charsets.ISO_8859_1) }
}

object ShellText {
    private const val MARK = "__CLEANOS_KOD__"
    private val packageName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")

    private val end = Regex(Regex.escape(MARK) + "\\d+\\s*$")

    /** Příkaz běží ve vlastním shellu, takže ten společný nemůže rozbít. Na konec přidá návratový kód. */
    fun wrap(command: String) = "sh -c ${quote(command)} </dev/null 2>&1; echo $MARK\$?"

    /** Jestli už přišel celý výstup včetně návratového kódu. */
    fun isComplete(out: Output): Boolean = out.tail().let { it.endsWith("\n") && end.containsMatchIn(it) }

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
