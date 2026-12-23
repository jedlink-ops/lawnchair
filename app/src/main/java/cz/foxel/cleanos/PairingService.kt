package cz.foxel.cleanos

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.IBinder
import android.util.Log
import io.github.muntashirakon.adb.android.AdbMdns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Hledá otevřené okno s párovacím kódem a kód si nechá napsat rovnou do oznámení. Okno v nastavení
 * se totiž zavře, jakmile člověk přejde do jiné aplikace.
 */
class PairingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var mdns: AdbMdns? = null
    private var port = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence(KEY_CODE)?.filter { it.isDigit() }?.toString()
        when {
            intent?.action == ACTION_STOP -> stopSelf()
            code != null -> pair(code)
            else -> search()
        }
        return START_NOT_STICKY
    }

    private fun search() {
        show(message("Hledám párovací okno", "V Bezdrátovém ladění klepni na „Spárovat zařízení pomocí párovacího kódu“"))
        if (mdns != null) return
        mdns = AdbMdns(this, AdbMdns.SERVICE_TYPE_TLS_PAIRING) { address, found ->
            if (address != null && found > 0) {
                port = found
                scope.launch { show(input()) }
            }
        }.also { it.start() }
    }

    private fun pair(code: String) {
        if (port == 0) return search()
        show(message("Páruji…", ""))
        scope.launch {
            val error = runCatching { Adb.get(this@PairingService).pair(port, code) }.exceptionOrNull()
            if (error != null) {
                Log.w("CleanOS", "pair", error)
                show(input("Kód nesouhlasí nebo se okno zavřelo, zkus to znovu"))
                return@launch
            }
            // Telefon ohlásí port až chvíli po spárování.
            var ok = false
            repeat(3) { if (!ok) ok = Adb.get(this@PairingService).connect() }
            paired.value += 1
            stopForeground(STOP_FOREGROUND_REMOVE)
            notifications().notify(
                DONE_ID,
                message(
                    if (ok) "CleanOS je připojený" else "Spárováno",
                    if (ok) "Klepni a pokračuj" else "Otevři CleanOS a klepni na Připojit",
                ),
            )
            stopSelf()
        }
    }

    private fun notifications() = getSystemService(NotificationManager::class.java)

    private fun show(notification: Notification) =
        startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)

    private fun builder(title: String, text: String): Notification.Builder {
        notifications().createNotificationChannel(NotificationChannel(CHANNEL, "Připojení", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
    }

    private fun message(title: String, text: String) = builder(title, text).build()

    private fun input(text: String = "Napiš šestimístný kód, který teď vidíš v nastavení"): Notification {
        val reply = PendingIntent.getService(
            this, 2, Intent(this, PairingService::class.java),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val action = Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_notification), "Zadat kód", reply)
            .addRemoteInput(RemoteInput.Builder(KEY_CODE).setLabel("Párovací kód").build())
            .build()
        return builder("Okno nalezeno", text).addAction(action).build()
    }

    override fun onTimeout(startId: Int) = stopSelf()

    override fun onDestroy() {
        runCatching { mdns?.stop() }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** Zvýší se po každém spárování, aby se obrazovka obnovila. */
        val paired = MutableStateFlow(0)
        private const val KEY_CODE = "code"
        private const val CHANNEL = "pairing"
        private const val ID = 1
        private const val DONE_ID = 2
        private const val ACTION_STOP = "stop"

        fun start(context: Context) = context.startForegroundService(Intent(context, PairingService::class.java))
        fun stop(context: Context) = context.stopService(Intent(context, PairingService::class.java))
    }
}
