package cz.foxel.cleanos

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder

/** Spojení s laděním přímo v telefonu, stejný princip jako Shizuku. Nic neposílá mimo telefon. */
class Adb private constructor(private val context: Context) : Shell {

    private class Manager(private val key: PrivateKey, private val cert: Certificate) : AbsAdbConnectionManager() {
        init {
            setApi(Build.VERSION.SDK_INT)
            setHostAddress("127.0.0.1")
            setTimeout(12, TimeUnit.SECONDS)
        }

        override fun getPrivateKey() = key
        override fun getCertificate() = cert
        override fun getDeviceName() = "CleanOS"
    }

    private val lock = Mutex()
    private val shellLock = Mutex()
    private var shell: AdbStream? = null
    private var port = 0
    private val manager by lazy { load() }

    val isConnected get() = runCatching { manager.isConnected }.getOrDefault(false)

    /** Dokud se telefon nespároval, nemá smysl spojení hledat a rovnou se ukáže návod. */
    var wasPaired: Boolean
        get() = state.getBoolean("paired", false)
        private set(value) = state.edit().putBoolean("paired", value).apply()
    private val state = context.getSharedPreferences("adb", Context.MODE_PRIVATE)

    private val canUseSecureSettings
        get() = context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Připojí se k už spárovanému ladění. */
    suspend fun connect(grant: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            if (isConnected) return@withLock true
            if (canUseSecureSettings) {
                runCatching {
                    if (Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) != 1) {
                        Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", 1)
                        delay(1500)
                    }
                }
            }
            try {
                blocking(CONNECT_LIMIT) { manager.autoConnect(context, 6_000) }
            } catch (e: IOException) {
                Log.i(TAG, "Připojení: ${e.message}")
            }
            isConnected
        }.also {
            if (it) wasPaired = true
            if (it && grant) afterConnect()
        }
    }

    /** Připojení na známý port, používá se v testech. */
    suspend fun connect(port: Int): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!isConnected) blocking(CONNECT_LIMIT) { manager.connect("127.0.0.1", port) }
            if (isConnected) this@Adb.port = port
            isConnected
        }
    }

    suspend fun pair(port: Int, code: String): Boolean = withContext(Dispatchers.IO) {
        lock.withLock { blocking(CONNECT_LIMIT) { manager.pair("127.0.0.1", port, code) } }
            .also { if (it) wasPaired = true }
    }

    /** Po restartu telefonu se ladění přes Wi-Fi vypne. S tímto právem ho CleanOS zapne sám. */
    private suspend fun afterConnect() {
        if (!canUseSecureSettings) run("pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS")
    }

    override suspend fun run(command: String): ShellResult = withContext(Dispatchers.IO) {
        if (!isConnected && !reconnect()) return@withContext ShellResult("Není spojení s laděním", -2)
        shellLock.withLock {
            try {
                execute(command)
            } catch (e: IOException) {
                Log.i(TAG, "Příkaz: ${e.message}")
                // Spojení mohlo usnout, jednou se zkusí znovu.
                closeShell()
                runCatching { manager.disconnect() }
                if (!reconnect()) return@withLock ShellResult("Spojení se přerušilo", -2)
                try {
                    execute(command)
                } catch (e: IOException) {
                    closeShell()
                    ShellResult("Příkaz neprošel: ${e.message ?: e.javaClass.simpleName}", -3)
                }
            }
        }
    }

    /** Naposledy použitý port má přednost, jinak se port ladění najde sám. */
    private suspend fun reconnect(): Boolean =
        (port != 0 && runCatching { connect(port) }.getOrDefault(false)) || connect(grant = false)

    /**
     * Všechny příkazy jdou jedním otevřeným shellem. Samostatné spojení na každý příkaz nejde použít,
     * knihovna u krátkých příkazů nestihne zaznamenat začátek dřív než konec a ohlásí chybu.
     */
    private suspend fun execute(command: String): ShellResult {
        val open = shell?.takeUnless { it.isClosed } ?: openShell()
        return blocking(COMMAND_LIMIT) { exchange(open, command) }
    }

    /**
     * Samotné „sh“ by dostalo terminál a opisovalo by vstup i výzvu. Přes rouru je výstup čistý.
     * Hned se vyzkouší, jestli odpovídá.
     */
    private suspend fun openShell(): AdbStream = blocking(OPEN_LIMIT) {
        manager.openStream("shell:cat | sh 2>&1 | cat").also {
            if (exchange(it, "echo ahoj").output != "ahoj") throw IOException("shell neodpovídá")
            shell = it
        }
    }

    private fun exchange(stream: AdbStream, command: String): ShellResult {
        val line = (ShellText.wrap(command) + "\n").toByteArray()
        stream.write(line, 0, line.size)
        stream.flush()
        val out = Output()
        val buffer = ByteArray(64 * 1024)
        while (!ShellText.isComplete(out)) {
            val count = stream.read(buffer, 0, buffer.size)
            if (count < 0) throw IOException("shell skončil")
            out.write(buffer, 0, count)
        }
        return ShellText.parse(out.toString("UTF-8"))
    }

    /** Čekání knihovny nemá časový limit, proto se po něm vlákno přeruší. */
    private suspend fun <T> blocking(limit: Long, block: () -> T): T = try {
        withTimeout(limit) {
            runInterruptible(Dispatchers.IO) {
                try {
                    block()
                } catch (e: InterruptedException) {
                    // Knihovna takhle hlásí i to, že ladění nenašla. Jako přerušení by to tiše zastavilo celou úlohu.
                    throw IOException("ladění se v telefonu nenašlo", e)
                } catch (e: IOException) {
                    throw e
                } catch (e: Exception) {
                    throw IOException(e.message ?: e.javaClass.simpleName, e)
                }
            }
        }
    } catch (e: TimeoutCancellationException) {
        throw IOException("telefon neodpověděl včas")
    }

    private fun closeShell() {
        val old = shell ?: return
        shell = null
        runCatching { old.close() }
    }

    private fun load(): Manager {
        val keyFile = File(context.filesDir, "adb.key")
        val certFile = File(context.filesDir, "adb.crt")
        if (!keyFile.exists() || !certFile.exists()) {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }.generateKeyPair()
            val name = X500Name("CN=CleanOS")
            val day = 86_400_000L
            val now = System.currentTimeMillis()
            val holder = JcaX509v3CertificateBuilder(
                name, BigInteger.valueOf(now), Date(now - day), Date(now + 3650 * day), name, pair.public,
            ).build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private))
            keyFile.writeBytes(pair.private.encoded)
            certFile.writeBytes(holder.encoded)
        }
        val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
        val cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(certFile.readBytes()))
        return Manager(key, cert)
    }

    companion object {
        private const val TAG = "CleanOS"
        private const val COMMAND_LIMIT = 90_000L
        private const val OPEN_LIMIT = 10_000L
        private const val CONNECT_LIMIT = 20_000L

        @Volatile private var instance: Adb? = null

        fun get(context: Context): Adb = instance ?: synchronized(this) {
            instance ?: Adb(context.applicationContext).also { instance = it }
        }
    }
}
