package cz.foxel.search

import android.provider.Settings
import app.lawnchair.search.algorithms.data.SettingInfo
import java.text.Normalizer
import java.util.Locale

/** Nastavení telefonu, která jde najít v seznamu aplikací. Hledá se bez ohledu na háčky a čárky. */
object SystemSettings {
    private val marks = Regex("\\p{Mn}+")

    private class Entry(val name: String, val action: String, keywords: String) {
        val title = fold(name)
        val words = "$title ${fold(keywords)}".split(' ', '-').filter { it.isNotEmpty() }
    }

    private val entries = listOf(
        Entry("Wi-Fi", Settings.ACTION_WIFI_SETTINGS, "wifi internet síť bezdrátová"),
        Entry("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS, "sluchátka párování zařízení"),
        Entry("Displej", Settings.ACTION_DISPLAY_SETTINGS, "jas obrazovka tmavý režim časový limit"),
        Entry("Zvuk a vibrace", Settings.ACTION_SOUND_SETTINGS, "hlasitost vyzvánění tón"),
        Entry("Baterie", Intents.BATTERY, "nabíjení úspora energie spotřeba"),
        Entry("Úložiště", Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "paměť místo soubory"),
        Entry("Aplikace", Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS, "odinstalovat správa"),
        Entry("Výchozí aplikace", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, "launcher prohlížeč plocha"),
        Entry("Výchozí plocha", Settings.ACTION_HOME_SETTINGS, "launcher domovská obrazovka"),
        Entry("Oznámení", Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS, "notifikace upozornění"),
        Entry("Nerušit", Intents.ZEN, "ticho režim"),
        Entry("Poloha", Settings.ACTION_LOCATION_SOURCE_SETTINGS, "gps umístění"),
        Entry("Zabezpečení", Settings.ACTION_SECURITY_SETTINGS, "zámek otisk prst heslo pin"),
        Entry("Soukromí", Settings.ACTION_PRIVACY_SETTINGS, "oprávnění kamera mikrofon"),
        Entry("Datum a čas", Settings.ACTION_DATE_SETTINGS, "hodiny časové pásmo"),
        Entry("Jazyk", Settings.ACTION_LOCALE_SETTINGS, "čeština řeč"),
        Entry("Klávesnice", Settings.ACTION_INPUT_METHOD_SETTINGS, "gboard psaní"),
        Entry("Usnadnění", Settings.ACTION_ACCESSIBILITY_SETTINGS, "přístupnost zvětšení"),
        Entry("Mobilní data a SIM", Settings.ACTION_NETWORK_OPERATOR_SETTINGS, "operátor síť"),
        Entry("Spotřeba dat", Settings.ACTION_DATA_USAGE_SETTINGS, "internet limit"),
        Entry("Režim Letadlo", Settings.ACTION_AIRPLANE_MODE_SETTINGS, "let"),
        Entry("NFC a platby", Settings.ACTION_NFC_SETTINGS, "placení karta bezkontaktní"),
        Entry("VPN", Settings.ACTION_VPN_SETTINGS, "síť"),
        Entry("Tisk", Settings.ACTION_PRINT_SETTINGS, "tiskárna"),
        Entry("Účty", Settings.ACTION_SYNC_SETTINGS, "synchronizace google"),
        Entry("Informace o telefonu", Settings.ACTION_DEVICE_INFO_SETTINGS, "verze android model aktualizace"),
        Entry("Možnosti pro vývojáře", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "ladění usb developer"),
    )

    /** Nejdřív shody od začátku názvu, potom shody v ostatních slovech. */
    fun find(query: String, max: Int): List<SettingInfo> {
        val text = fold(query)
        if (text.length < 2 || max <= 0) return emptyList()
        val parts = text.split(' ', '-').filter { it.isNotEmpty() }
        return entries
            .filter { entry -> parts.all { part -> entry.words.any { it.startsWith(part) } } }
            .sortedBy { if (it.title.startsWith(text)) 0 else 1 }
            .take(max)
            .map { SettingInfo(id = it.action, name = it.name, action = it.action) }
    }

    private fun fold(text: String) = Normalizer.normalize(text.trim(), Normalizer.Form.NFD)
        .replace(marks, "")
        .lowercase(Locale.ROOT)

    private object Intents {
        const val BATTERY = "android.intent.action.POWER_USAGE_SUMMARY"
        const val ZEN = "android.settings.ZEN_MODE_SETTINGS"
    }
}
