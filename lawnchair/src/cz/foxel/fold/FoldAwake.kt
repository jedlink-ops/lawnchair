package cz.foxel.fold

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.WindowManager

/**
 * One UI po zavření Foldu ztlumí vnější displej, když je na ploše jiný launcher než jeho vlastní.
 * Příznak okna sám nestačí: při přechodu mezi displeji okno na chvíli zmizí a systém ho pustí.
 * Proto se už během zavírání (podle úhlu pantu) vezme krátký zámek obrazovky, který na okně
 * nezávisí. Sám vyprší a pak platí běžný časový limit obrazovky.
 */
class FoldAwake(private val activity: Activity) : SensorEventListener {
    private val handler = Handler(Looper.getMainLooper())
    private val release = Runnable { activity.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    private val sensors = activity.getSystemService(SensorManager::class.java)
    private val hinge: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)
    private var resumed = false
    private var pausedAt = 0L
    private var wasOpen = false
    private var unfolded = isUnfolded(activity.resources.configuration)

    @Suppress("DEPRECATION")
    private val lock: PowerManager.WakeLock? by lazy(LazyThreadSafetyMode.NONE) {
        (activity.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
            "Foxel:fold",
        )?.apply { setReferenceCounted(false) }
    }

    private fun isUnfolded(configuration: Configuration) = configuration.smallestScreenWidthDp >= 580

    /** Plocha je vidět, nebo o popředí přišla teprve teď kvůli zavírání. */
    private fun onHome() = resumed || System.currentTimeMillis() - pausedAt < 1500

    @SuppressLint("WakelockTimeout")
    private fun keepBright() {
        try {
            lock?.acquire(FOLD_TIME)
        } catch (e: Exception) {
            Log.w("FoldAwake", "wake lock: $e")
        }
        activity.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.removeCallbacks(release)
        handler.postDelayed(release, FOLD_TIME)
    }

    fun onResume() {
        resumed = true
        if (hinge == null) FoldLog.add(activity, "snímač pantu chybí")
        if (hinge != null) {
            sensors?.unregisterListener(this)
            wasOpen = false
            sensors?.registerListener(this, hinge, SensorManager.SENSOR_DELAY_GAME, handler)
        }
    }

    fun onPause() {
        resumed = false
        pausedAt = System.currentTimeMillis()
        sensors?.unregisterListener(this)
    }

    fun onDestroy() {
        sensors?.unregisterListener(this)
        handler.removeCallbacks(release)
    }

    fun onConfiguration(configuration: Configuration) {
        val now = isUnfolded(configuration)
        if (now == unfolded) return
        unfolded = now
        FoldLog.add(activity, if (now) "rozložený" else "složený, na ploše ${onHome()}")
        if (!now && onHome()) keepBright()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val angle = event.values.firstOrNull() ?: return
        if (angle > OPEN_ANGLE) {
            wasOpen = true
        } else if (wasOpen && angle < CLOSING_ANGLE) {
            wasOpen = false
            FoldLog.add(activity, "zavírá se, úhel ${angle.toInt()}, na ploše ${onHome()}")
            if (onHome()) {
                FoldGuardActivity.start(activity)
                keepBright()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val FOLD_TIME = 6_000L
        const val OPEN_ANGLE = 160f
        const val CLOSING_ANGLE = 145f
    }
}
