package cz.foxel.cleanos

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

enum class Tab(val title: String, val icon: ImageVector) {
    HOME("Přehled", Icons.Outlined.Home),
    CLEAN("Úklid", Icons.Outlined.CleaningServices),
    SWAP("Výměna", Icons.Outlined.SwapHoriz),
    PIXEL("Pixel", Icons.Outlined.AutoAwesome),
    TOOLS("Nástroje", Icons.Outlined.Build),
}

@Composable
fun CleanApp(model: Model, start: Tab) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    var tab by rememberSaveable { mutableStateOf(start) }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        val wide = maxWidth >= 600.dp
        if (model.link != Link.ON) {
            ConnectScreen(model)
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                bottomBar = {
                    if (!wide) {
                        Column {
                            if (tab == Tab.CLEAN) RemoveBar(model)
                            NavigationBar {
                                Tab.entries.forEach {
                                    NavigationBarItem(tab == it, { tab = it }, { Icon(it.icon, null) }, label = { Text(it.title) })
                                }
                            }
                        }
                    }
                },
            ) { space ->
                Row(Modifier.fillMaxSize().padding(if (wide) PaddingValues(0.dp) else space)) {
                    if (wide) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            Spacer(Modifier.weight(1f))
                            Tab.entries.forEach {
                                NavigationRailItem(tab == it, { tab = it }, { Icon(it.icon, null) }, label = { Text(it.title) }, modifier = Modifier.padding(vertical = 6.dp))
                            }
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState()).then(if (wide) Modifier.statusBarsPadding() else Modifier).padding(horizontal = if (wide) 28.dp else 20.dp),
                        ) {
                            when (tab) {
                                Tab.HOME -> HomeTab(model, wide) { tab = it }
                                Tab.CLEAN -> CleanTab(model, wide)
                                Tab.SWAP -> SwapTab(model, wide)
                                Tab.PIXEL -> PixelTab(model, wide)
                                Tab.TOOLS -> ToolsTab(model)
                            }
                            Spacer(Modifier.height(32.dp))
                        }
                        if (wide && tab == Tab.CLEAN) RemoveBar(model)
                    }
                }
            }
        }
        model.work?.let { WorkDialog(it) }
        if (model.report.isNotEmpty() && model.work == null) ReportDialog(model)
    }
}

// Připojení ---------------------------------------------------------------------------------------

@Composable
private fun ConnectScreen(model: Model) {
    val context = LocalContext.current
    var manual by rememberSaveable { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        // Bez oznámení není kam kód napsat, zbývá ruční zadání.
        if (allowed) PairingService.start(context) else manual = true
        openWirelessDebugging(context)
    }
    val step = when {
        !model.developer -> 1
        !model.wifi -> 2
        else -> 3
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 36.dp)) {
            Text("CleanOS", style = MaterialTheme.typography.displayMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                "Aby aplikace mohla mazat věci od Samsungu, musíš jí to v telefonu jednou povolit. Zabere to asi dvě minuty.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))
            if (model.link == Link.CHECKING) {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                        Spacer(Modifier.width(18.dp))
                        Column {
                            Text("Připojuji se", style = MaterialTheme.typography.titleMedium)
                            Text("Nic nedělej, za chvilku to bude.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                return@Column
            }
            if (model.notFound) {
                Panel {
                    Text("Nepodařilo se připojit", style = MaterialTheme.typography.titleMedium)
                    Text("Zkontroluj, že je zapnuté Bezdrátové ladění, nebo telefon spáruj znovu podle návodu.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Numbered(1, step, "Zapni možnosti pro vývojáře") {
                Lines(
                    "Klepni na tlačítko dole.",
                    "Otevři Informace o softwaru.",
                    "Sedmkrát rychle klepni na Číslo sestavení a potvrď svým PINem.",
                    "Vrať se sem.",
                )
                Button({ context.open(Settings.ACTION_DEVICE_INFO_SETTINGS) }, Modifier.height(52.dp)) { Text("Otevřít informace o telefonu") }
            }
            Numbered(2, step, "Připoj se k Wi-Fi") {
                Lines("Stačí jakákoli Wi-Fi. Data nikam neodcházejí, telefon se připojuje sám k sobě.")
                Button({ context.open(Settings.ACTION_WIFI_SETTINGS) }, Modifier.height(52.dp)) { Text("Otevřít Wi-Fi") }
            }
            Numbered(3, step, "Spáruj CleanOS s telefonem") {
                Lines(
                    "Klepni na tlačítko dole a povol oznámení.",
                    "V nastavení najdi Bezdrátové ladění, zapni ho a klepni na jeho název.",
                    "Klepni na párování pomocí kódu. Ukáže se šest číslic, to okno nech otevřené.",
                    "Stáhni lištu shora, u oznámení CleanOS klepni na Zadat kód a číslice opiš.",
                )
                Button({ askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }, Modifier.height(52.dp)) { Text("Začít párovat") }
                Text(
                    "Když je Bezdrátové ladění šedé, vypni v nastavení Zabezpečení a soukromí položku Auto Blocker.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (step == 3) {
                TextButton({ model.connect() }, Modifier.fillMaxWidth()) { Text("Už mám spárováno, připojit") }
                TextButton({ manual = !manual }, Modifier.fillMaxWidth()) { Text("Oznámení nepřišlo, zadat kód ručně") }
                AnimatedVisibility(manual) { ManualPairing(model) }
            }
        }
    }
}

@Composable
private fun ManualPairing(model: Model) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var port by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Panel {
        Text("Otevři CleanOS a nastavení vedle sebe na rozdělené obrazovce, ať okno s kódem zůstane otevřené.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, Modifier.fillMaxWidth(), label = { Text("Šestimístný kód") }, singleLine = true)
        OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, Modifier.fillMaxWidth(), label = { Text("Číslo za dvojtečkou v okně s kódem") }, singleLine = true)
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(12.dp))
        Button(
            {
                scope.launch {
                    error = ""
                    busy = true
                    val done = runCatching { Adb.get(context).pair(port.toInt(), code) }.getOrDefault(false)
                    busy = false
                    if (done) model.connect() else error = "Nespárovalo se. Zkontroluj kód i číslo portu, okno musí zůstat otevřené."
                }
            },
            enabled = !busy && port.length >= 4 && code.length == 6,
        ) { Text(if (busy) "Páruji" else "Spárovat") }
    }
}

/** Hotový krok má fajfku, aktuální je rozbalený a na další teprve dojde. */
@Composable
private fun Numbered(number: Int, current: Int, title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val active = number == current
    Row(Modifier.padding(bottom = 26.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (active) colors.primary else colors.surfaceContainerHigh), Alignment.Center) {
            if (number < current) {
                Icon(Icons.Rounded.Check, "Hotovo", tint = colors.primary)
            } else {
                Text("$number", style = MaterialTheme.typography.titleMedium, color = if (active) colors.onPrimary else colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.padding(top = 5.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = if (active) colors.onSurface else colors.onSurfaceVariant)
            if (active) content()
        }
    }
}

@Composable
private fun Lines(vararg lines: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lines.forEachIndexed { index, line ->
            Row {
                if (lines.size > 1) Text("${'a' + index})", Modifier.width(26.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                Text(line, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

// Přehled -----------------------------------------------------------------------------------------

@Composable
private fun HomeTab(model: Model, wide: Boolean, go: (Tab) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    val usable = Pixelizer.steps.filter { it.recommended && model.steps[it.id] != null }
    val done = usable.count { model.steps[it.id] == true }
    val useless = Catalog.recommended.count { model.junk[it.packageName] == JunkState.INSTALLED }
    Title("Telefon jako Pixel", "Připojeno k ladění")
    TwoColumns(wide, {
        Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxWidth().padding(26.dp)) {
                Text("$done z ${usable.size}", style = MaterialTheme.typography.displayMedium)
                Text("úprav směrem k Pixelu je hotových", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(18.dp))
                LinearProgressIndicator({ if (usable.isEmpty()) 0f else done / usable.size.toFloat() }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(22.dp))
                Button({ confirm = true }, Modifier.fillMaxWidth().height(56.dp)) { Text("Udělat z telefonu Pixel", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }, {
        Panel(Modifier.clickable { go(Tab.CLEAN) }) {
            Text("$useless", style = MaterialTheme.typography.displayMedium)
            Text(if (useless == 0) "zbytečností, telefon je uklizený" else "zbytečných aplikací jde odebrat", style = MaterialTheme.typography.bodyLarge)
        }
        if (model.swaps.isNotEmpty()) {
            Panel(Modifier.clickable { go(Tab.SWAP) }) {
                Text("${model.swaps.size}", style = MaterialTheme.typography.displayMedium)
                Text("aplikací Samsungu jde vyměnit za ty od Googlu", style = MaterialTheme.typography.bodyLarge)
            }
        }
    })
    if (confirm) {
        var clean by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Udělat z telefonu Pixel?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    usable.filter { model.steps[it.id] == false }.forEach { Text("• ${it.title}", Modifier.padding(vertical = 3.dp)) }
                    Row(Modifier.fillMaxWidth().clickable { clean = !clean }.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(clean, { clean = it })
                        Text("Odebrat i ${model.chosen.size} vybraných aplikací")
                    }
                    Text("Všechno jde vrátit v Nástrojích.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { Button({ confirm = false; model.makePixel(clean) }) { Text("Udělat") } },
            dismissButton = { TextButton({ confirm = false }) { Text("Zrušit") } },
        )
    }
}

@Composable
private fun GoogleApps(model: Model) {
    val context = LocalContext.current
    model.googleMissing.forEach { (name, title) ->
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { context.play(name) }.padding(vertical = 12.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Icon(Icons.Rounded.Download, "Nainstalovat $title", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

// Úklid -------------------------------------------------------------------------------------------

@Composable
private fun CleanTab(model: Model, wide: Boolean) {
    var removed by rememberSaveable { mutableStateOf(false) }
    Title("Úklid", "Předem je vybrané jen to, co k ničemu nepotřebuješ")
    SingleChoiceSegmentedButtonRow(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
        SegmentedButton(!removed, { removed = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("V telefonu") }
        SegmentedButton(removed, { removed = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Odebrané ${model.gone.size}") }
    }
    Spacer(Modifier.height(16.dp))
    if (removed) {
        if (model.gone.isEmpty()) {
            Text("Zatím jsi nic neodebral.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Panel {
                model.gone.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium)
                            Text(if (model.junk[item.packageName] == JunkState.DISABLED) "Vypnuto" else "Odebráno", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton({ model.restore(listOf(item.packageName)) }) { Text("Vrátit") }
                    }
                }
            }
            FilledTonalButton({ model.restore(model.gone.map { it.packageName }) }) { Text("Vrátit všechny") }
        }
        return
    }
    val groups = Group.entries.filter { group -> model.installed.any { it.group == group } }
    if (groups.isEmpty()) {
        Panel { Text("Hotovo, žádný balast tu není.", style = MaterialTheme.typography.titleLarge) }
        return
    }
    TwoColumns(
        wide,
        { groups.filterIndexed { i, _ -> !wide || i % 2 == 0 }.forEach { GroupCard(model, it) } },
        { groups.filterIndexed { i, _ -> wide && i % 2 == 1 }.forEach { GroupCard(model, it) } },
    )
}

@Composable
private fun GroupCard(model: Model, group: Group) {
    var open by rememberSaveable(group) { mutableStateOf(false) }
    val items = model.installed.filter { it.group == group }
    val picked = items.count { it.packageName in model.chosen }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "sipka")
    Panel(Modifier.animateContentSize()) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(group.title, style = MaterialTheme.typography.titleLarge)
                Text(group.hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Vybráno $picked z ${items.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
            }
            Icon(Icons.Outlined.KeyboardArrowDown, if (open) "Sbalit" else "Rozbalit", Modifier.rotate(turn))
        }
        if (open) {
            TextButton({ model.toggleGroup(group) }) { Text(if (picked == items.size) "Zrušit výběr" else "Vybrat vše") }
            items.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { model.toggle(item.packageName) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(item.packageName in model.chosen, { model.toggle(item.packageName) })
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        if (item.note.isNotEmpty()) Text(item.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoveBar(model: Model) {
    var confirm by remember { mutableStateOf(false) }
    if (model.chosen.isEmpty()) return
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ model.chooseRecommended() }) { Text("Doporučené") }
            Spacer(Modifier.weight(1f))
            Button({ confirm = true }, Modifier.height(52.dp)) { Text("Odebrat ${model.chosen.size}", style = MaterialTheme.typography.titleMedium) }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Odebrat ${model.chosen.size} aplikací?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Kdykoli je vrátíš v záložce Odebrané.", Modifier.padding(bottom = 10.dp))
                    model.chosen.mapNotNull(Catalog::find).forEach { Text("• ${it.name}") }
                }
            },
            confirmButton = { Button({ confirm = false; model.clean(model.chosen.toList()) }) { Text("Odebrat") } },
            dismissButton = { TextButton({ confirm = false }) { Text("Zrušit") } },
        )
    }
}

// Výměna ------------------------------------------------------------------------------------------

@Composable
private fun SwapTab(model: Model, wide: Boolean) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf<List<Junk>?>(null) }
    // Po návratu z Obchodu Play se seznam přepočítá.
    val missing = model.googleMissing.map { it.first }.toSet()
    val ready = model.swaps.filter { it.replacement !in missing && model.hasReplacement(it) }
    val waiting = model.swaps - ready.toSet()
    Title("Výměna aplikací", "Stáhni aplikaci od Googlu a tu od Samsungu pak odeber")
    if (model.swaps.isEmpty()) {
        Panel { Text("Všechno už máš od Googlu.", style = MaterialTheme.typography.titleLarge) }
        return
    }
    Row(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        waiting.firstOrNull()?.let { next ->
            Button({ context.play(next.replacement!!) }, Modifier.height(52.dp)) { Text("Stáhnout další: ${next.name}") }
        }
        if (ready.size > 1) FilledTonalButton({ confirm = ready }, Modifier.height(52.dp)) { Text("Vyměnit ${ready.size}") }
    }
    val card: @Composable (Junk) -> Unit = { item -> SwapRow(item, item in ready, { context.play(item.replacement!!) }) { confirm = listOf(item) } }
    val ordered = ready + waiting
    TwoColumns(
        wide,
        { Panel { ordered.filterIndexed { i, _ -> !wide || i % 2 == 0 }.forEach { card(it) } } },
        { if (wide && ordered.size > 1) Panel { ordered.filterIndexed { i, _ -> i % 2 == 1 }.forEach { card(it) } } },
    )
    confirm?.let { list ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (list.size == 1) "Vyměnit ${list[0].name}?" else "Vyměnit ${list.size} aplikací?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Aplikace od Googlu bude výchozí a ta od Samsungu se odebere. Jde to vrátit v Úklidu.")
                    list.filter { it.note.isNotEmpty() }.forEach { Text("${it.name}: ${it.note}", Modifier.padding(top = 10.dp)) }
                }
            },
            confirmButton = { Button({ confirm = null; model.swap(list) }) { Text("Vyměnit") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Zrušit") } },
        )
    }
}

@Composable
private fun SwapRow(item: Junk, ready: Boolean, download: () -> Unit, swap: () -> Unit) {
    val google = Catalog.googleApps.firstOrNull { it.first == item.replacement }?.second ?: "Chrome"
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(item.name, style = MaterialTheme.typography.titleMedium)
            Text(
                if (ready) "$google od Googlu máš, můžeš vyměnit" else "Náhrada: $google od Googlu",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (ready) Button(swap) { Text("Vyměnit") } else FilledTonalButton(download) { Text("Stáhnout") }
    }
}

// Pixel -------------------------------------------------------------------------------------------

@Composable
private fun PixelTab(model: Model, wide: Boolean) {
    Title("Pixel", "Každou úpravu jde vypnutím vrátit")
    TwoColumns(wide, {
        Panel {
            Pixelizer.steps.forEach { step ->
                val on = model.steps[step.id]
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 14.dp)) {
                        Text(step.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (on == null) unavailable(step) else step.about,
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(on == true, { model.setStep(step, it) }, enabled = on != null)
                }
            }
        }
    }, {
        Panel {
            Text("Tapety", style = MaterialTheme.typography.titleLarge)
            Text("Klepnutím nastavíš plochu i zamykací obrazovku", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Paper.entries.forEach { paper ->
                    val picture = remember(paper) { paper.draw(270, 360).asImageBitmap() }
                    Column(Modifier.clip(MaterialTheme.shapes.medium).clickable { model.wallpaper(paper) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(picture, "Tapeta ${paper.title}", Modifier.size(108.dp, 144.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
                        Text(paper.title, Modifier.padding(8.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        if (model.googleMissing.isNotEmpty()) {
            Panel {
                Text("Stáhnout z Obchodu Play", style = MaterialTheme.typography.titleLarge)
                GoogleApps(model)
            }
        }
        val context = LocalContext.current
        Panel {
            Text("Písmo", style = MaterialTheme.typography.titleLarge)
            Text("Samsung v celém systému dovolí jen písma ze svého obchodu. Foxel a aplikace Googlu mají písmo Googlu vlastní.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ context.open(Settings.ACTION_DISPLAY_SETTINGS) }) { Text("Nastavení displeje") }
        }
    })
}

private fun unavailable(step: Step) = if (step is RoleStep) "Nejdřív nainstaluj aplikaci" else "V tomhle telefonu není k dispozici"

// Nástroje ----------------------------------------------------------------------------------------

@Composable
private fun ToolsTab(model: Model) {
    val context = LocalContext.current
    var undo by remember { mutableStateOf(false) }
    Title("Nástroje", "")
    Column(Modifier.widthIn(max = 720.dp)) {
        Panel {
            Text("Proč zhasíná vnější displej", style = MaterialTheme.typography.titleLarge)
            Text("Klepni na Spustit, přejdi na plochu a do 20 sekund telefon zavři. Záznam mi pak pošli.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    {
                        model.checkFold()
                        context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    },
                    enabled = model.foldLeft == 0,
                ) { Text(if (model.foldLeft > 0) "Sleduji, ${model.foldLeft} s" else "Spustit") }
                if (model.foldLog.isNotEmpty()) FilledTonalButton({ context.share(model.foldLog) }) { Text("Poslat záznam") }
            }
            if (model.foldLog.isNotEmpty()) {
                Text(model.foldLog.take(1500), Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        }
        Panel {
            Text("Rychlost animací", style = MaterialTheme.typography.titleLarge)
            Text("Pixel má 1×. Menší číslo je rychlejší.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("1", "0.75", "0.5").forEach { FilledTonalButton({ model.animations(it) }) { Text(it.replace('.', ',') + "×") } }
            }
        }
        Panel {
            Text("Vrátit všechno", style = MaterialTheme.typography.titleLarge)
            Text("Obnoví odebrané aplikace i původní nastavení.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            FilledTonalButton({ undo = true }) { Text("Vrátit telefon do původního stavu") }
        }
    }
    if (undo) {
        AlertDialog(
            onDismissRequest = { undo = false },
            title = { Text("Vrátit všechny změny?") },
            text = { Text("Vrátí se ${model.gone.size} aplikací a nastavení, která CleanOS změnil.") },
            confirmButton = { Button({ undo = false; model.undoAll() }) { Text("Vrátit") } },
            dismissButton = { TextButton({ undo = false }) { Text("Zrušit") } },
        )
    }
}

// Společné ----------------------------------------------------------------------------------------

@Composable
private fun Title(title: String, text: String) {
    Spacer(Modifier.height(28.dp))
    Text(title, style = MaterialTheme.typography.headlineMedium)
    if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(MaterialTheme.shapes.large).then(modifier),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer), shape = MaterialTheme.shapes.large,
    ) { Column(Modifier.fillMaxWidth().padding(22.dp), content = content) }
}

/** Na rozloženém displeji dva sloupce, na vnějším jeden pod druhým. */
@Composable
private fun TwoColumns(wide: Boolean, first: @Composable () -> Unit, second: @Composable () -> Unit) {
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) { first() }
            Column(Modifier.weight(1f)) { second() }
        }
    } else {
        Column {
            first()
            Spacer(Modifier.height(14.dp))
            second()
        }
    }
}

@Composable
private fun WorkDialog(work: Work) = AlertDialog(
    onDismissRequest = {},
    confirmButton = {},
    title = { Text(work.title) },
    text = {
        Column {
            Text(work.current.ifEmpty { "Chvilku strpení" })
            Spacer(Modifier.height(18.dp))
            LinearProgressIndicator({ work.done / work.total.coerceAtLeast(1).toFloat() }, Modifier.fillMaxWidth())
        }
    },
)

@Composable
private fun ReportDialog(model: Model) {
    val failed = model.report.count { !it.second }
    AlertDialog(
        onDismissRequest = { model.report = emptyList() },
        title = { Text(if (failed == 0) "Hotovo" else "Hotovo, $failed se nepovedlo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                model.report.sortedBy { it.second }.forEach { (text, ok) ->
                    Row(Modifier.padding(vertical = 5.dp)) {
                        Icon(
                            if (ok) Icons.Rounded.Check else Icons.Rounded.Close, if (ok) "V pořádku" else "Chyba", Modifier.size(20.dp),
                            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                        Text(text, Modifier.padding(start = 10.dp))
                    }
                }
            }
        },
        confirmButton = { Button({ model.report = emptyList() }) { Text("OK") } },
    )
}

private fun openWirelessDebugging(context: Context) {
    val key = "toggle_adb_wireless"
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .putExtra(":settings:fragment_args_key", key)
                .putExtra(":settings:show_fragment_args", android.os.Bundle().apply { putString(":settings:fragment_args_key", key) })
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun Context.open(action: String) {
    runCatching { startActivity(Intent(action).apply { if (this@open !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) }
}

private fun Context.play(name: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$name"))) }
}

private fun Context.share(text: String) {
    runCatching { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Poslat záznam")) }
}
