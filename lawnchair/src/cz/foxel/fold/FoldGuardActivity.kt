package cz.foxel.fold

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager

/**
 * Průhledná obrazovka, která je nad plochou jen po dobu zavírání telefonu. One UI nechá po zavření
 * svítit vnější displej u aplikací, u cizí plochy ne. Dotyky propouští na plochu pod sebou.
 */
class FoldGuardActivity : Activity(), SensorEventListener {
    private val handler = Handler(Looper.getMainLooper())
    private val close = Runnable { finish() }
    private var sensors: SensorManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        )
        sensors = getSystemService(SensorManager::class.java)
        sensors?.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)?.let {
            sensors?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME, handler)
        }
        FoldLog.add(this, "hlídač otevřen")
        // Telefon zůstal pootevřený: nezůstávat nad plochou.
        handler.postDelayed(close, HALF_OPEN_TIME)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        FoldLog.add(this, "hlídač: displej ${newConfig.smallestScreenWidthDp} dp")
        if (newConfig.smallestScreenWidthDp < 580) closeAfter(COVER_TIME)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val angle = event.values.firstOrNull() ?: return
        if (angle > OPEN_AGAIN) finish()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun closeAfter(time: Long) {
        handler.removeCallbacks(close)
        handler.postDelayed(close, time)
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        sensors?.unregisterListener(this)
        handler.removeCallbacksAndMessages(null)
        FoldLog.add(this, "hlídač zavřen")
        super.onDestroy()
    }

    companion object {
        private const val HALF_OPEN_TIME = 8_000L
        private const val COVER_TIME = 2_500L
        private const val OPEN_AGAIN = 165f

        fun start(activity: Activity) {
            try {
                activity.startActivity(
                    Intent(activity, FoldGuardActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                    ActivityOptions.makeCustomAnimation(activity, 0, 0).toBundle(),
                )
            } catch (e: Exception) {
                Log.w("FoldGuard", "start: $e")
            }
        }
    }
}

/** Posledních pár událostí při zavírání, ať jde poznat, proč displej zhasl. */
object FoldLog {
    private const val FILE = "foxel_fold_log"
    private const val KEY = "log"

    fun add(context: Context, text: String) {
        val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val time = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.ROOT).format(java.util.Date())
        val lines = read(context).lines().filter { it.isNotEmpty() }.takeLast(23) + "$time $text"
        prefs.edit().putString(KEY, lines.joinToString("\n")).apply()
    }

    fun read(context: Context): String =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()

    fun clear(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().clear().apply()
}
