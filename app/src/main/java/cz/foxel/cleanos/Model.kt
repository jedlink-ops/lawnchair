package cz.foxel.cleanos

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Link { CHECKING, OFF, ON }

data class Work(val title: String, val done: Int, val total: Int, val current: String)

class Model(app: Application) : AndroidViewModel(app) {
    private val adb = Adb.get(app)
    private val cleaner = Cleaner(adb)
    private val saved = app.getSharedPreferences("saved", Context.MODE_PRIVATE)

    var link by mutableStateOf(Link.CHECKING); private set
    var work by mutableStateOf<Work?>(null); private set
    var report by mutableStateOf<List<Pair<String, Boolean>>>(emptyList())
    var reportTitle by mutableStateOf("")
    var foldLog by mutableStateOf(""); private set
    var foldLeft by mutableStateOf(0); private set
    val junk = mutableStateMapOf<String, JunkState>()
    val chosen = mutableStateListOf<String>()
    val steps = mutableStateMapOf<String, Boolean?>()
    var googleMissing by mutableStateOf<List<Pair<String, String>>>(emptyList()); private set

    /** Co už je v telefonu připravené, podle toho návod ukáže další krok. */
    var developer by mutableStateOf(false); private set
    var wifi by mutableStateOf(false); private set
    var notFound by mutableStateOf(false); private set

    init {
        look()
        if (adb.wasPaired) connect() else link = Link.OFF
        viewModelScope.launch { PairingService.paired.drop(1).collect { connect() } }
    }

    fun look() {
        val app = getApplication<Application>()
        developer = Settings.Global.getInt(app.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        val network = app.getSystemService(ConnectivityManager::class.java)
        wifi = network.getNetworkCapabilities(network.activeNetwork)?.let {
            it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        } ?: false
    }

    /** Po návratu do aplikace, u nespárovaného telefonu se jen přepočítá návod. */
    fun resume() {
        look()
        refreshGoogle()
        if (link == Link.OFF && adb.wasPaired) connect()
    }

    fun connect() = viewModelScope.launch {
        if (link == Link.CHECKING && searching) return@launch
        searching = true
        notFound = false
        link = Link.CHECKING
        try {
            link = load(runCatching { adb.connect() }.getOrDefault(false))
            notFound = link == Link.OFF
        } finally {
            searching = false
            if (link == Link.CHECKING) link = Link.OFF
        }
    }
    private var searching = false

    /** Pro testy v emulátoru: spojení na daný port. */
    fun connectPort(port: Int) = viewModelScope.launch {
        link = Link.CHECKING
        link = load(runCatching { adb.connect(port) }.getOrDefault(false))
    }

    /** Připojeno je až ve chvíli, kdy se telefon opravdu podaří přečíst. */
    private suspend fun load(connected: Boolean): Link {
        if (!connected) return Link.OFF
        return runCatching { refresh() }.fold({ Link.ON }, {
            reportTitle = "Telefon se nepodařilo přečíst"
            report = listOf(it.message.orEmpty() to false)
            Link.OFF
        })
    }

    private suspend fun refresh() {
        val states = cleaner.states()
        junk.clear()
        junk.putAll(states)
        if (chosen.isEmpty()) chosen += recommendedNow()
        chosen.retainAll { states[it] == JunkState.INSTALLED }
        Pixelizer.steps.forEach { steps[it.id] = runCatching { it.isOn(adb) }.getOrNull() }
        refreshGoogle()
    }

    fun refreshGoogle() {
        val pm = getApplication<Application>().packageManager
        googleMissing = Catalog.googleApps.filter { (name, _) -> runCatching { pm.getApplicationInfo(name, 0).enabled }.getOrDefault(false).not() }
    }

    val installed get() = Catalog.items.filter { junk[it.packageName] == JunkState.INSTALLED }
    val gone get() = Catalog.items.filter { junk[it.packageName] == JunkState.REMOVED || junk[it.packageName] == JunkState.DISABLED }

    fun toggle(name: String) {
        if (!chosen.remove(name)) chosen += name
    }

    fun toggleGroup(group: Group) {
        val names = installed.filter { it.group == group }.map { it.packageName }
        if (chosen.containsAll(names)) chosen.removeAll(names) else chosen += names - chosen.toSet()
    }

    /** Aplikace bez stažené náhrady se předem nevybírá, patří do Výměny. */
    private fun recommendedNow() = Catalog.recommended
        .filter { junk[it.packageName] == JunkState.INSTALLED && (it.replacement == null || hasReplacement(it)) }
        .map { it.packageName }

    fun chooseRecommended() {
        chosen.clear()
        chosen += recommendedNow()
    }

    private fun task(title: String, block: suspend () -> List<Pair<String, Boolean>>) {
        if (work != null) return
        work = Work(title, 0, 1, "")
        viewModelScope.launch {
            val result = runCatching { block() }.getOrElse { listOf("Přerušeno: ${it.message}" to false) }
            runCatching { refresh() }
            if (!adb.isConnected) link = Link.OFF
            work = null
            reportTitle = title
            report = result
        }
    }

    fun clean(names: List<String>) = task("Úklid") { cleanNow(names) }

    private suspend fun cleanNow(names: List<String>) = names.mapNotNull(Catalog::find).let { list ->
        list.mapIndexed { index, item ->
            work = Work("Úklid", index, list.size, item.name)
            val change = cleaner.remove(item)
            "${item.name}: ${change.detail}" to change.ok
        }
    }

    fun restore(names: List<String>) = task("Vracení aplikací") {
        names.mapNotNull(Catalog::find).let { list ->
            list.mapIndexed { index, item ->
                work = Work("Vracení aplikací", index, list.size, item.name)
                val change = cleaner.restore(item)
                "${item.name}: ${change.detail}" to change.ok
            }
        }
    }

    private suspend fun applyStep(step: Step): Pair<String, Boolean> {
        if (step.isOn(adb) == true) return "${step.title}: už bylo" to true
        val outcome = step.apply(adb)
        if (outcome.ok && !saved.contains(step.id)) saved.edit().putString(step.id, outcome.saved).apply()
        return "${step.title}: ${if (outcome.ok) "hotovo" else outcome.detail.ifEmpty { "nešlo nastavit" }}" to outcome.ok
    }

    fun setStep(step: Step, on: Boolean) = task(step.title) {
        if (on) {
            listOf(applyStep(step))
        } else {
            val ok = step.undo(adb, saved.getString(step.id, "").orEmpty())
            saved.edit().remove(step.id).apply()
            listOf("${step.title}: ${if (ok) "vráceno" else "nešlo vrátit"}" to ok)
        }
    }

    /** Vše doporučené najednou: nejdřív náhrady a výchozí aplikace, potom úklid. */
    fun makePixel(withCleaning: Boolean) = task("Přeměna na Pixel") {
        val list = Pixelizer.steps.filter { it.recommended && it.isOn(adb) != null }
        val done = list.mapIndexed { index, step ->
            work = Work("Přeměna na Pixel", index, list.size, step.title)
            applyStep(step)
        }
        done + if (withCleaning) cleanNow(chosen.toList()) else emptyList()
    }

    /** Aplikace Samsungu k výměně, které v telefonu ještě jsou. */
    val swaps get() = Catalog.swaps.filter { junk[it.packageName] == JunkState.INSTALLED }

    fun hasReplacement(item: Junk) = runCatching {
        getApplication<Application>().packageManager.getApplicationInfo(item.replacement.orEmpty(), 0).enabled
    }.getOrDefault(false)

    /** Nastaví aplikaci od Googlu jako výchozí a teprve potom odebere tu od Samsungu. */
    fun swap(list: List<Junk>) = task("Výměna aplikací") {
        list.mapIndexed { index, item ->
            work = Work("Výměna aplikací", index, list.size, item.name)
            Pixelizer.steps.filterIsInstance<RoleStep>().firstOrNull { it.packageName == item.replacement }?.let { applyStep(it) }
            val change = cleaner.remove(item)
            "${item.name}: ${if (change.ok) "máš od Googlu" else change.detail}" to change.ok
        }
    }

    fun undoAll() = task("Vrácení změn") {
        val changed = Pixelizer.steps.filter { saved.contains(it.id) }
        changed.mapIndexed { index, step ->
            work = Work("Vrácení změn", index, changed.size, step.title)
            val ok = step.undo(adb, saved.getString(step.id, "").orEmpty())
            saved.edit().remove(step.id).apply()
            "${step.title}: ${if (ok) "vráceno" else "nešlo vrátit"}" to ok
        } + gone.map { item ->
            val change = cleaner.restore(item)
            "${item.name}: ${change.detail}" to change.ok
        }
    }

    fun animations(scale: String) = task("Animace") {
        listOf("Rychlost animací ${scale}×" to Pixelizer.setAnimationSpeed(adb, scale))
    }

    fun wallpaper(paper: Paper) = task("Tapeta") {
        withContext(Dispatchers.Default) { paper.setAsWallpaper(getApplication()) }
        listOf("${paper.title}: nastaveno" to true)
    }

    fun checkFold() {
        if (foldLeft > 0) return
        foldLeft = 20
        viewModelScope.launch {
            foldLog = runCatching { FoldCheck(adb).record(20) { foldLeft = it.coerceAtLeast(1) } }.getOrElse { "Nepovedlo se: ${it.message}" }
            foldLeft = 0
        }
    }
}
