package cz.foxel.search

import android.app.Activity
import android.app.ActivityOptions
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.util.Log
import android.util.SizeF
import android.view.View
import androidx.core.os.bundleOf
import androidx.core.view.descendants
import app.lawnchair.BlankActivity
import app.lawnchair.util.pendingIntent
import com.android.launcher3.qsb.QsbWidgetHostView
import java.lang.ref.WeakReference
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Skutečný vyhledávací widget aplikace Google místo pruhu nakresleného launcherem. */
object GoogleSearchBar {
    private const val GOOGLE = "com.google.android.googlequicksearchbox"
    private const val WIDGET = "com.google.android.googlequicksearchbox.SearchWidgetProvider"
    private const val HOST = 1031

    /** Zvýší se po propojení, aby se pruh překreslil. */
    val linked = MutableStateFlow(0)
    private var host: AppWidgetHost? = null
    private var shown = WeakReference<AppWidgetHostView>(null)

    private fun prefs(context: Context) = context.getSharedPreferences("foxel_search", Context.MODE_PRIVATE)

    private fun host(context: Context) = host ?: object : AppWidgetHost(context.applicationContext, HOST) {
        override fun onCreateView(context: Context, id: Int, info: AppWidgetProviderInfo?): AppWidgetHostView = QsbWidgetHostView(context)
    }.also {
        host = it
        it.startListening()
    }

    private fun provider(context: Context): AppWidgetProviderInfo? {
        val widgets = AppWidgetManager.getInstance(context).getInstalledProvidersForPackage(GOOGLE, null)
        return widgets.firstOrNull { it.provider.className == WIDGET }
            ?: widgets.firstOrNull { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_SEARCHBOX != 0 }
    }

    fun isAvailable(context: Context) = provider(context) != null

    private fun boundId(context: Context): Int? {
        val id = prefs(context).getInt("id", -1)
        val info = if (id > -1) AppWidgetManager.getInstance(context).getAppWidgetInfo(id) else null
        return id.takeIf { info != null && info.provider == provider(context)?.provider }
    }

    /** Propojí widget bez ptaní, když už to Android dřív povolil. */
    private fun bindQuietly(context: Context): Boolean {
        if (boundId(context) != null) return true
        val info = provider(context) ?: return false
        val id = host(context).allocateAppWidgetId()
        if (!AppWidgetManager.getInstance(context).bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) {
            host(context).deleteAppWidgetId(id)
            return false
        }
        prefs(context).edit().putInt("id", id).apply()
        linked.value++
        return true
    }

    suspend fun link(activity: Activity) {
        if (bindQuietly(activity)) return
        val info = provider(activity) ?: return
        val id = host(activity).allocateAppWidgetId()
        val request = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
        if (BlankActivity.startBlankActivityForResult(activity, request).resultCode == Activity.RESULT_OK) {
            prefs(activity).edit().putInt("id", id).apply()
            linked.value++
        } else {
            host(activity).deleteAppWidgetId(id)
        }
    }

    /** Na povolení se Android zeptá jen jednou, potom už jen z nastavení plochy. */
    fun onHomeShown(activity: Activity, enabled: Boolean) {
        if (!enabled || boundId(activity) != null || bindQuietly(activity)) return
        if (!isAvailable(activity) || prefs(activity).getBoolean("asked", false)) return
        prefs(activity).edit().putBoolean("asked", true).apply()
        MainScope().launch { link(activity) }
    }

    fun createView(context: Context): AppWidgetHostView? {
        val id = boundId(context) ?: return null
        return runCatching { host(context).createView(context, id, provider(context)) }
            .onFailure { Log.w("GoogleSearchBar", "widget", it) }
            .getOrNull()
            ?.also { view ->
                shown = WeakReference(view)
                view.addOnLayoutChangeListener { v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                    if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) resize(v, id)
                }
            }
    }

    enum class Tool { MIC, LENS }

    /** Spustí přesně to, co mikrofon nebo Lens ve widgetu Googlu. Vrátí false, když widget není. */
    fun open(context: Context, tool: Tool): Boolean {
        val widget = shown.get()?.takeIf { it.isAttachedToWindow && it.width > 0 } ?: return false
        val icons = widget.descendants
            .filter { it.isShown && it.pendingIntent != null && it.width in 1 until widget.width / 3 }
            .map { view -> IntArray(2).also(view::getLocationOnScreen)[0] + view.width / 2 to view }
            .filter { (x, _) -> x > IntArray(2).also(widget::getLocationOnScreen)[0] + widget.width / 2 }
            .sortedBy { it.first }
            .mapNotNull { it.second.pendingIntent }
            .distinct()
            .toList()
        // Lens je úplně vpravo a mikrofon vlevo od něj. Akci nese tlačítko i obrázek v něm, proto se opakování vynechá.
        if (icons.size != 2) {
            Log.i("GoogleSearchBar", "ikon ve widgetu: ${icons.size}")
            return false
        }
        val action = icons[if (tool == Tool.LENS) 1 else 0]
        val options = ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        return runCatching { context.startIntentSender(action.intentSender, null, 0, 0, 0, options.toBundle()) }
            .onFailure { Log.w("GoogleSearchBar", "akce", it) }
            .isSuccess
    }

    private fun resize(view: View, id: Int) {
        val density = view.resources.displayMetrics.density
        val width = (view.width / density).toInt()
        val height = (view.height / density).toInt()
        if (width <= 0 || height <= 0) return
        val size = bundleOf(
            AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH to width,
            AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH to width,
            AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT to height,
            AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT to height,
        )
        size.putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(width.toFloat(), height.toFloat())))
        view.post { AppWidgetManager.getInstance(view.context).updateAppWidgetOptions(id, size) }
    }
}
