package cz.foxel.icons

import android.content.Context
import android.content.Intent

/** Balíčky ikon nainstalované v telefonu. */
object IconPacks {
    private val intents = listOf(
        Intent("com.novalauncher.THEME"),
        Intent("org.adw.launcher.THEMES"),
        Intent("org.adw.launcher.icons.ACTION_PICK_ICON"),
        Intent(Intent.ACTION_MAIN).addCategory("com.anddoes.launcher.THEME"),
    )

    /** Dvojice balíček a název, podle abecedy. */
    fun installed(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        return intents
            .flatMap { pm.queryIntentActivities(it, 0) }
            .distinctBy { it.activityInfo.packageName }
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .sortedBy { it.second.lowercase() }
    }
}
