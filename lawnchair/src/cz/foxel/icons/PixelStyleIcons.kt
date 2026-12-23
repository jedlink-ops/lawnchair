package cz.foxel.icons

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.drawable.Drawable
import com.android.launcher3.R

/**
 * Ikony pro aplikace Samsungu, aby ladily s aplikacemi od Googlu. Když je v telefonu obdobná
 * aplikace od Googlu, vezme se její skutečná ikona. Jinak plochý symbol z otevřené sady
 * Material Icons (Apache 2.0).
 */
object PixelStyleIcons {
    private const val VERSION = 3

    private val icons = mapOf(
        "com.android.settings" to R.mipmap.fx_settings,
        "com.samsung.android.dialer" to R.mipmap.fx_phone,
        "com.samsung.android.app.contacts" to R.mipmap.fx_contacts,
        "com.samsung.android.contacts" to R.mipmap.fx_contacts,
        "com.samsung.android.messaging" to R.mipmap.fx_messages,
        "com.sec.android.app.camera" to R.mipmap.fx_camera,
        "com.sec.android.gallery3d" to R.mipmap.fx_gallery,
        "com.sec.android.app.myfiles" to R.mipmap.fx_files,
        "com.sec.android.app.clockpackage" to R.mipmap.fx_clock,
        "com.samsung.android.calendar" to R.mipmap.fx_calendar,
        "com.sec.android.app.popupcalculator" to R.mipmap.fx_calculator,
        "com.samsung.android.app.notes" to R.mipmap.fx_notes,
        "com.sec.android.app.voicenote" to R.mipmap.fx_recorder,
        "com.sec.android.app.sbrowser" to R.mipmap.fx_internet,
        "com.sec.android.app.shealth" to R.mipmap.fx_health,
        "com.samsung.android.game.gamehome" to R.mipmap.fx_games,
        "com.samsung.android.app.find" to R.mipmap.fx_find,
        "com.samsung.android.oneconnect.find" to R.mipmap.fx_find,
        "com.sec.android.app.samsungapps" to R.mipmap.fx_store,
        "com.samsung.android.oneconnect" to R.mipmap.fx_home,
        "com.samsung.android.voc" to R.mipmap.fx_members,
        "com.samsung.android.app.reminder" to R.mipmap.fx_reminder,
        "com.samsung.android.app.tips" to R.mipmap.fx_tips,
    )

    fun get(context: Context, packageName: String): Drawable? =
        icons[packageName]?.let { context.getDrawable(it) }

    private val google = mapOf(
        "com.samsung.android.dialer" to "com.google.android.dialer",
        "com.samsung.android.app.contacts" to "com.google.android.contacts",
        "com.samsung.android.contacts" to "com.google.android.contacts",
        "com.samsung.android.messaging" to "com.google.android.apps.messaging",
        "com.samsung.android.calendar" to "com.google.android.calendar",
        "com.sec.android.app.clockpackage" to "com.google.android.deskclock",
        "com.sec.android.app.popupcalculator" to "com.google.android.calculator",
        "com.sec.android.app.myfiles" to "com.google.android.apps.nbu.files",
        "com.sec.android.app.voicenote" to "com.google.android.apps.recorder",
        "com.samsung.android.app.find" to "com.google.android.apps.adm",
    )

    /** Hlavní obrazovka obdobné aplikace od Googlu, pokud je v telefonu. */
    fun googleApp(context: Context, packageName: String): ActivityInfo? {
        val name = google[packageName] ?: return null
        val pm = context.packageManager
        return pm.getLaunchIntentForPackage(name)?.resolveActivityInfo(pm, 0)
    }

    /** Změní se, když přibude nebo zmizí aplikace od Googlu, aby se ikona načetla znovu. */
    fun state(context: Context, packageName: String?): String =
        "$VERSION" + if (packageName != null && googleApp(context, packageName) != null) "g" else ""
}
