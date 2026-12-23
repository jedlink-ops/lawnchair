package cz.foxel.weather

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.descendants
import app.lawnchair.BlankActivity
import app.lawnchair.HeadlessWidgetsManager
import app.lawnchair.util.pendingIntent
import kotlin.math.abs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart

data class GoogleNow(val temperature: String, val icon: Bitmap?, val open: PendingIntent?)

/**
 * Počasí z oficiálního widgetu „V kostce“ aplikace Google. Widget běží skrytě a teplota s ikonou
 * se z něj přečtou, takže plocha ukazuje totéž co Pixel. Android chce propojení jednou potvrdit.
 */
class GoogleWeather private constructor(private val context: Context) {
    enum class State { MISSING, NOT_LINKED, WAITING, WORKING }

    private val restart = MutableStateFlow(0)
    val current = MutableStateFlow<GoogleNow?>(null)

    private val widget: HeadlessWidgetsManager.Widget? by lazy {
        AppWidgetManager.getInstance(context).getInstalledProvidersForPackage(GOOGLE, null)
            .firstOrNull { it.provider.className == WIDGET }
            ?.let { HeadlessWidgetsManager.INSTANCE.get(context).getWidget(it, "smartspaceWidgetId") }
    }

    val state: State
        get() = when {
            widget == null -> State.MISSING
            widget?.isBound != true -> State.NOT_LINKED
            current.value == null -> State.WAITING
            else -> State.WORKING
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    val updates: Flow<GoogleNow?> = restart.flatMapLatest {
        val linked = widget?.takeIf { it.isBound }
        if (linked == null) {
            flowOf(null)
        } else {
            linked.updates.map(::read).catch {
                Log.i(TAG, "widget Google: $it")
                emit(null)
            }.onStart { emit(null) }
        }
    }.onEach { current.value = it }

    /** Zobrazí systémové potvrzení, že Foxel smí použít widget Googlu. */
    suspend fun link(activity: Activity) {
        val target = widget ?: return
        if (!target.isBound) {
            target.bind()
            if (!target.isBound) BlankActivity.startBlankActivityForResult(activity, target.getBindIntent())
        }
        restart.value++
    }

    private fun read(root: AppWidgetHostView): GoogleNow? {
        val texts = root.descendants.filterIsInstance<TextView>().filter { shown(it, root) }.toList()
        val label = texts.lastOrNull { TEMPERATURE.containsMatchIn(it.text) }
        if (label == null) {
            Log.i(TAG, "widget Google bez teploty, textů ${texts.size}")
            return null
        }
        var around = label.parent as? ViewGroup
        var picture: ImageView? = null
        var open: PendingIntent? = label.pendingIntent
        while (around != null) {
            if (picture == null) {
                picture = around.descendants.filterIsInstance<ImageView>().firstOrNull { shown(it, root) && isIcon(it) }
            }
            if (open == null) open = around.pendingIntent
            if (around === root) break
            around = around.parent as? ViewGroup
        }
        return GoogleNow(TEMPERATURE.find(label.text)!!.value.trim(), picture?.let(::draw), open)
    }

    private fun shown(view: View, root: View): Boolean {
        var step: View? = view
        while (step != null) {
            if (step.visibility != View.VISIBLE) return false
            if (step === root) return true
            step = step.parent as? View
        }
        return true
    }

    /** Pozadí widgetu bývá také obrázek, ikona je ale čtvercová. */
    private fun isIcon(view: ImageView): Boolean {
        val drawable = view.drawable ?: return false
        val width = drawable.intrinsicWidth
        return width > 0 && abs(width - drawable.intrinsicHeight) <= width / 10
    }

    private fun draw(view: ImageView): Bitmap {
        val drawable = view.drawable
        val size = drawable.intrinsicWidth.coerceIn(48, 192)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val old = drawable.copyBounds()
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(bitmap))
        drawable.bounds = old
        return bitmap
    }

    companion object {
        private const val TAG = "FoxelPocasi"
        private const val GOOGLE = "com.google.android.googlequicksearchbox"
        private const val WIDGET = "com.google.android.apps.gsa.staticplugins.smartspace.widget.SmartspaceWidgetProvider"

        /** Teplota včetně mínusu, který Google píše i jako delší pomlčku. */
        val TEMPERATURE = Regex("[-\u2212\u2013]?\\d{1,3}\\s?°\\s?[CF]?")

        @Volatile private var instance: GoogleWeather? = null

        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: GoogleWeather(context.applicationContext).also { instance = it }
        }
    }
}
