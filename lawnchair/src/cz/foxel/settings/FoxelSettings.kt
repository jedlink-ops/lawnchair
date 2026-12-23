package cz.foxel.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.NotificationDotsPreference
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.notificationDotsEnabled
import app.lawnchair.ui.preferences.components.notificationServiceEnabled
import app.lawnchair.ui.preferences.navigation.AboutLicenses
import app.lawnchair.ui.preferences.navigation.HomeScreenGrid
import app.lawnchair.util.isDefaultLauncher
import cz.foxel.fold.FoldLog
import cz.foxel.icons.IconPacks
import cz.foxel.search.GoogleSearchBar
import cz.foxel.weather.GoogleWeather
import cz.foxel.weather.Weather
import kotlinx.coroutines.launch

/** Jediná obrazovka nastavení, krátká jako v Pixel Launcheru. */
@Composable
fun FoxelSettings(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = preferenceManager()
    val prefs2 = preferenceManager2()

    val dotsEnabled by remember { notificationDotsEnabled(context) }.collectAsStateWithLifecycle(initialValue = false)
    val homeThemed = prefs.themedIcons.getAdapter()
    val drawerThemed = prefs.drawerThemedIcons.getAdapter()
    val forceThemed = prefs.forceIconMonochrome.getAdapter()

    val scope = rememberCoroutineScope()
    val googleWeather = remember { GoogleWeather.get(context) }
    // Překreslí popis, jakmile Google počasí pošle.
    googleWeather.current.collectAsStateWithLifecycle().value
    var weatherAllowed by remember { mutableStateOf(Weather.isAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        weatherAllowed = Weather.isAllowed(context)
        onPauseOrDispose { }
    }
    var foldLog by remember { mutableStateOf(FoldLog.read(context)) }
    val iconPacks = remember {
        listOf(ListPreferenceEntry("") { "Výchozí" }) + IconPacks.installed(context).map { (name, label) ->
            ListPreferenceEntry(name) { label }
        }
    }

    PreferenceLayout(
        label = "Nastavení plochy",
        modifier = modifier,
        backArrowVisible = false,
        verticalArrangement = Arrangement.Top,
    ) {
        if (!context.isDefaultLauncher()) {
            PreferenceGroup {
                ClickablePreference(
                    label = "Nastavit jako výchozí plochu",
                    subtitle = "Bez toho nefungují zkratky aplikací ani tlačítko domů",
                    onClick = { context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) },
                )
            }
        }
        PreferenceGroup {
            NotificationDotsPreference(enabled = dotsEnabled, serviceEnabled = notificationServiceEnabled())
            SwitchPreference(
                adapter = prefs.addIconToHome.getAdapter(),
                label = "Přidávat ikony aplikací na plochu",
                description = "U nově nainstalovaných aplikací",
            )
            SwitchPreference(
                adapter = prefs2.showSuggestedAppsInDrawer.getAdapter(),
                label = "Návrhy aplikací",
                description = "Nahoře v seznamu aplikací",
            )
            SwitchPreference(
                adapter = prefs.dockSuggestions.getAdapter(),
                label = "Návrhy aplikací v doku",
                description = "Vyplní volná místa tím, co často používáte",
            )
            SwitchPreference(
                adapter = prefs.allowRotation.getAdapter(),
                label = "Povolit otáčení plochy",
            )
        }
        PreferenceGroup(heading = "Vzhled") {
            SwitchPreference(
                checked = homeThemed.state.value,
                onCheckedChange = {
                    forceThemed.onChange(it)
                    drawerThemed.onChange(it)
                    homeThemed.onChange(it)
                },
                label = "Tematické ikony",
                description = "Ikony v barvách tapety",
            )
            ListPreference(
                adapter = prefs.iconPackPackage.getAdapter(),
                entries = iconPacks,
                label = "Balíček ikon",
            )
            ClickablePreference(
                label = "Najít balíček ikon",
                subtitle = "Otevře Obchod Play s ikonami ve stylu Pixelu",
                onClick = {
                    val search = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?c=apps&q=pixel+icon+pack"))
                    runCatching { context.startActivity(search) }
                },
            )
            NavigationActionPreference(
                label = "Mřížka plochy",
                destination = HomeScreenGrid,
            )
        }
        PreferenceGroup(heading = "Obsah plochy") {
            SwitchPreference(
                adapter = prefs2.enableSmartspace.getAdapter(),
                label = "V kostce",
                description = "Datum a události nahoře na první stránce",
            )
            SwitchPreference(
                adapter = prefs2.foxelWeather.getAdapter(),
                label = "Počasí pod datem",
                description = when (googleWeather.state) {
                    GoogleWeather.State.WORKING -> "Z aplikace Google"
                    GoogleWeather.State.WAITING -> "Google zatím žádné počasí neposlal"
                    GoogleWeather.State.NOT_LINKED -> "Google ještě není propojený"
                    GoogleWeather.State.MISSING -> "Aplikace Google ho tady nenabízí, použije se záložní zdroj"
                },
            )
            if (googleWeather.state == GoogleWeather.State.NOT_LINKED) {
                ClickablePreference(
                    label = "Propojit počasí s Googlem",
                    subtitle = "Android se jednou zeptá na povolení",
                    onClick = { scope.launch { googleWeather.link(context as Activity) } },
                )
            }
            if (!weatherAllowed && googleWeather.state != GoogleWeather.State.WORKING) {
                ClickablePreference(
                    label = "Záložní počasí",
                    subtitle = "Povol polohu, když Google nic neukazuje",
                    onClick = {
                        // Systém se po odmítnutí znovu nezeptá, proto rovnou obrazovka s oprávněními.
                        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        runCatching { context.startActivity(details) }
                    },
                )
            }
            if (GoogleSearchBar.isAvailable(context)) {
                val searchWidget = prefs2.googleSearchWidget.getAdapter()
                SwitchPreference(
                    checked = searchWidget.state.value,
                    onCheckedChange = {
                        searchWidget.onChange(it)
                        if (it) scope.launch { GoogleSearchBar.link(context as Activity) }
                    },
                    label = "Vyhledávací widget Googlu",
                    description = "Vypnutý ukáže pruh ve vzhledu Pixelu",
                )
            }
            SwitchPreference(
                adapter = prefs2.enableFeed.getAdapter(),
                label = "Google Discover",
                description = "Přejetím doprava z první stránky",
            )
        }
        PreferenceGroup(heading = "Seznam aplikací a hledání") {
            SwitchPreference(
                adapter = prefs2.autoShowKeyboardInDrawer.getAdapter(),
                label = "Hned zobrazit klávesnici",
                description = "Po otevření seznamu aplikací",
            )
            SwitchPreference(
                adapter = prefs2.twoLineAllApps.getAdapter(),
                label = "Dlouhé názvy na dva řádky",
            )
            SwitchPreference(
                adapter = prefs.searchResultStartPageSuggestion.getAdapter(),
                label = "Návrhy z webu",
                description = "Hledaný text se posílá Googlu",
            )
        }
        if (foldLog.isNotEmpty()) {
            PreferenceGroup(heading = "Záznam zavírání telefonu") {
                ClickablePreference(
                    label = "Smazat záznam",
                    subtitle = foldLog,
                    onClick = {
                        FoldLog.clear(context)
                        foldLog = ""
                    },
                )
            }
        }
        PreferenceGroup {
            NavigationActionPreference(
                label = "Licence",
                destination = AboutLicenses,
                subtitle = "Foxel vychází z projektů Lawnchair a Launcher3",
            )
        }
    }
}
