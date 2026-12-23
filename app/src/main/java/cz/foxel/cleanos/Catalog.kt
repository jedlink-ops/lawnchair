package cz.foxel.cleanos

enum class Group(val title: String, val hint: String) {
    ADS("Reklamy a sledování", "Sbírání zvyklostí, doporučování a nabídky"),
    BIXBY("Bixby", "Asistent od Samsungu, místo něj je Gemini"),
    PARTNERS("Přibalené aplikace", "Facebook, Microsoft, Netflix a další"),
    EXTRAS("Doplňky Samsungu", "Většinou nevyužité funkce navíc"),
    REPLACED("Má náhradu od Googlu", "Odebere se, jen když je náhrada v telefonu"),
    SERVICES("Služby Samsungu", "Odeber jen to, co nepoužíváš"),
}

/**
 * Aplikace, kterou jde odebrat. Nic mimo tento seznam CleanOS neodebere.
 *
 * @param careful není předem vybraná, protože ji někdo může používat
 * @param replacement balíček, který musí být v telefonu, jinak odebrání není dovolené
 * @param role výchozí role, kterou musí mít náhrada
 */
data class Junk(
    val packageName: String,
    val name: String,
    val group: Group,
    val note: String = "",
    val careful: Boolean = false,
    val replacement: String? = null,
    val role: String? = null,
)

object Catalog {
    val items = listOf(
        // Reklamy a sledování
        Junk("com.samsung.android.rubin.app", "Služba přizpůsobení", Group.ADS, "Sleduje používání telefonu kvůli reklamám"),
        Junk("com.samsung.android.dqagent", "Hlášení kvality", Group.ADS, "Posílá Samsungu údaje o telefonu"),
        Junk("com.samsung.android.app.omcagent", "Doporučené aplikace", Group.ADS, "Nabízí a stahuje další aplikace"),
        Junk("com.aura.oobe.samsung.gl", "AppCloud", Group.ADS, "Instaluje reklamní aplikace"),
        Junk("com.aura.oobe.samsung", "AppCloud", Group.ADS, "Instaluje reklamní aplikace"),
        Junk("com.samsung.android.app.spage", "Samsung News", Group.ADS, "Zprávy vlevo od plochy One UI"),
        Junk("com.samsung.android.app.news", "Samsung News", Group.ADS),
        Junk("com.samsung.sree", "Global Goals", Group.ADS),
        Junk("com.samsung.android.mdx.quickboard", "Panel médií", Group.ADS, careful = true),

        // Bixby
        Junk("com.samsung.android.bixby.agent", "Bixby", Group.BIXBY),
        Junk("com.samsung.android.bixby.wakeup", "Probuzení hlasem Bixby", Group.BIXBY),
        Junk("com.samsung.android.bixbyvision.framework", "Bixby Vision", Group.BIXBY),
        Junk("com.samsung.android.visionintelligence", "Bixby Vision", Group.BIXBY),
        Junk("com.samsung.android.app.settings.bixby", "Bixby v nastavení", Group.BIXBY),
        Junk("com.samsung.systemui.bixby2", "Bixby v systému", Group.BIXBY),
        Junk("com.samsung.android.bixby.ondevice.eses", "Jazyk Bixby", Group.BIXBY),

        // Přibalené
        Junk("com.facebook.katana", "Facebook", Group.PARTNERS, "Předinstalovaná verze", careful = true),
        Junk("com.facebook.services", "Facebook Services", Group.PARTNERS, "Běží na pozadí i bez Facebooku"),
        Junk("com.facebook.system", "Facebook App Installer", Group.PARTNERS, "Běží na pozadí i bez Facebooku"),
        Junk("com.facebook.appmanager", "Facebook App Manager", Group.PARTNERS, "Běží na pozadí i bez Facebooku"),
        Junk("com.microsoft.skydrive", "OneDrive", Group.PARTNERS, "Zálohuje galerii Samsungu", careful = true),
        Junk("com.microsoft.office.officehubrow", "Microsoft 365", Group.PARTNERS),
        Junk("com.microsoft.appmanager", "Propojení s Windows", Group.PARTNERS, careful = true),
        Junk("com.linkedin.android", "LinkedIn", Group.PARTNERS),
        Junk("com.netflix.mediaclient", "Netflix", Group.PARTNERS, careful = true),
        Junk("com.netflix.partner.activation", "Netflix aktivace", Group.PARTNERS),
        Junk("com.spotify.music", "Spotify", Group.PARTNERS, careful = true),

        // Doplňky
        Junk("com.samsung.android.arzone", "AR Zóna", Group.EXTRAS),
        Junk("com.samsung.android.ardrawing", "AR Kreslení", Group.EXTRAS),
        Junk("com.samsung.android.aremoji", "AR Emoji", Group.EXTRAS),
        Junk("com.samsung.android.aremojieditor", "Editor AR Emoji", Group.EXTRAS),
        Junk("com.sec.android.mimage.avatarstickers", "Nálepky AR Emoji", Group.EXTRAS),
        Junk("com.sec.android.autodoodle.service", "AutoDoodle", Group.EXTRAS),
        Junk("com.samsung.android.livestickers", "Živé nálepky", Group.EXTRAS),
        Junk("com.samsung.android.app.tips", "Tipy", Group.EXTRAS),
        Junk("com.samsung.android.app.sharelive", "Quick Share od Samsungu", Group.EXTRAS, "Odesílání souborů na jiné Samsungy", careful = true),
        Junk("com.samsung.android.app.camera.sticker.facearavatar.preload", "Nálepky do fotoaparátu", Group.EXTRAS),
        Junk("com.samsung.storyservice", "Příběhy v galerii", Group.EXTRAS),
        Junk("com.sec.android.easyMover.Agent", "Smart Switch na pozadí", Group.EXTRAS),
        Junk("com.sec.android.app.kidshome", "Dětský režim", Group.EXTRAS),
        Junk("com.samsung.android.kidsinstaller", "Instalátor dětského režimu", Group.EXTRAS),
        Junk("com.samsung.android.game.gamehome", "Gaming Hub", Group.EXTRAS),
        Junk("com.samsung.android.game.gametools", "Herní panel", Group.EXTRAS),
        Junk("com.samsung.android.game.gos", "Game Optimizing Service", Group.EXTRAS, "Omezuje výkon her"),
        Junk("com.sec.android.app.magnifier", "Lupa", Group.EXTRAS, careful = true),
        Junk("com.samsung.android.voc", "Samsung Members", Group.EXTRAS),
        Junk("com.samsung.ecomm.global", "Samsung Shop", Group.EXTRAS),
        Junk("com.samsung.android.tvplus", "Samsung TV Plus", Group.EXTRAS),
        Junk("com.sec.android.app.dexonpc", "DeX pro počítač", Group.EXTRAS),
        Junk("com.samsung.android.app.watchmanagerstub", "Nabídka hodinek", Group.EXTRAS),

        // Záznamník od Googlu jde stáhnout jen na Pixelu, proto se nenabízí k výměně.
        Junk("com.sec.android.app.voicenote", "Hlasový záznamník", Group.EXTRAS, "Google ten svůj dává jen na Pixely, tenhle si radši nech", careful = true),

        // S náhradou
        Junk("com.samsung.android.dialer", "Telefon", Group.REPLACED, "Obrazovka hovoru od Samsungu zůstává v systému", careful = true, replacement = "com.google.android.dialer", role = "android.app.role.DIALER"),
        Junk("com.samsung.android.app.contacts", "Kontakty", Group.REPLACED, "Kontakty uložené jen v telefonu nejdřív přesuň do Googlu. Zmizí i nouzové kontakty na zamykací obrazovce", careful = true, replacement = "com.google.android.contacts"),
        Junk("com.sec.android.app.sbrowser", "Samsung Internet", Group.REPLACED, replacement = "com.android.chrome"),
        Junk("com.samsung.android.calendar", "Kalendář", Group.REPLACED, "Události z účtu Google zůstanou", replacement = "com.google.android.calendar"),
        Junk("com.sec.android.app.popupcalculator", "Kalkulačka", Group.REPLACED, replacement = "com.google.android.calculator"),
        Junk("com.sec.android.app.clockpackage", "Hodiny", Group.REPLACED, "Nastavené budíky se nepřenesou", careful = true, replacement = "com.google.android.deskclock"),
        Junk("com.sec.android.app.myfiles", "Moje soubory", Group.REPLACED, replacement = "com.google.android.apps.nbu.files"),
        Junk("com.sec.android.gallery3d", "Galerie", Group.REPLACED, "Fotky v telefonu zůstanou", careful = true, replacement = "com.google.android.apps.photos"),
        Junk("com.samsung.android.app.notes", "Samsung Notes", Group.REPLACED, "Poznámky si pro jistotu nejdřív zálohuj", careful = true, replacement = "com.google.android.keep"),
        Junk("com.samsung.android.messaging", "Zprávy", Group.REPLACED, "SMS zůstanou v telefonu, Zprávy od Googlu si je načtou", careful = true, replacement = "com.google.android.apps.messaging", role = "android.app.role.SMS"),
        Junk("com.sec.android.daemonapp", "Počasí", Group.REPLACED, careful = true, replacement = "com.google.android.googlequicksearchbox"),

        Junk("com.samsung.android.app.reminder", "Připomínky", Group.REPLACED, careful = true, replacement = "com.google.android.apps.tasks"),
        Junk("com.samsung.android.spay", "Samsung Wallet", Group.REPLACED, "Karty a věrnostní kartičky přidáš znovu v Peněžence", careful = true, replacement = "com.google.android.apps.walletnfcrel"),
        Junk("com.samsung.android.oneconnect", "SmartThings", Group.REPLACED, "Nech ji, pokud máš doma spotřebiče Samsung", careful = true, replacement = "com.google.android.apps.chromecast.app"),
        Junk("com.sec.android.app.shealth", "Samsung Health", Group.REPLACED, "Naměřené údaje se samy nepřenesou", careful = true, replacement = "com.fitbit.FitbitMobile"),
        Junk("com.samsung.android.app.find", "Samsung Find", Group.REPLACED, careful = true, replacement = "com.google.android.apps.adm"),
        Junk("com.samsung.android.video", "Přehrávač videa", Group.REPLACED, "Videa přehrají Fotky", careful = true, replacement = "com.google.android.apps.photos"),

        // Služby
        Junk("com.sec.android.app.samsungapps", "Galaxy Store", Group.SERVICES, "Aktualizuje aplikace Samsungu", careful = true),
        Junk("com.samsung.android.scloud", "Samsung Cloud", Group.SERVICES, careful = true),
        Junk("com.samsung.android.spayfw", "Samsung Pay na pozadí", Group.SERVICES, careful = true),
        Junk("com.samsung.android.samsungpass", "Samsung Pass", Group.SERVICES, "Uložená hesla Samsungu", careful = true),
        Junk("com.samsung.android.samsungpassautofill", "Vyplňování hesel Samsung Pass", Group.SERVICES, careful = true),
        Junk("com.samsung.android.beaconmanager", "SmartThings na pozadí", Group.SERVICES, careful = true),
        Junk("com.samsung.android.themestore", "Obchod s motivy", Group.SERVICES, careful = true),
        Junk("com.samsung.android.smartswitchassistant", "Pomocník Smart Switch", Group.SERVICES, careful = true),
        Junk("com.sec.android.easyMover", "Smart Switch", Group.SERVICES, "Přenos ze starého telefonu", careful = true),
    ).distinctBy { it.packageName }

    /** Vše, co je bezpečné a k ničemu potřeba není. */
    val recommended = items.filterNot { it.careful }

    fun find(packageName: String) = items.firstOrNull { it.packageName == packageName }

    /** Aplikace Samsungu, které mají přímou náhradu od Googlu. */
    val swaps = items.filter { it.replacement != null }

    /** Aplikace od Googlu, které na Pixelu jsou a v Obchodu Play jde stáhnout. */
    val googleApps = listOf(
        "com.google.android.dialer" to "Telefon",
        "com.google.android.contacts" to "Kontakty",
        "com.google.android.apps.messaging" to "Zprávy",
        "com.google.android.inputmethod.latin" to "Gboard",
        "com.google.android.deskclock" to "Hodiny",
        "com.google.android.calendar" to "Kalendář",
        "com.google.android.calculator" to "Kalkulačka",
        "com.google.android.apps.photos" to "Fotky",
        "com.google.android.apps.nbu.files" to "Files",
        "com.google.android.keep" to "Keep",
        "com.google.android.apps.tasks" to "Úkoly",
        "com.google.android.apps.walletnfcrel" to "Peněženka",
        "com.google.android.apps.chromecast.app" to "Home",
        "com.fitbit.FitbitMobile" to "Google Health",
        "com.google.android.apps.adm" to "Najdi",
        "com.google.android.apps.wallpaper" to "Tapety",
        "com.google.android.apps.maps" to "Mapy",
        "com.google.android.apps.bard" to "Gemini",
        "com.google.android.googlequicksearchbox" to "Google",
    )
}
