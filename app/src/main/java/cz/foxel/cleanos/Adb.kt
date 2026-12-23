package cz.foxel.cleanos

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.io.ByteArrayInputStream
import java.io.File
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
    private val manager by lazy { load() }

    val isConnected get() = runCatching { manager.isConnected }.getOrDefault(false)

    private val canUseSecureSettings
        get() = context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Připojí se k už spárovanému ladění. */
    suspend fun connect(): Boolean = withContext(Dispatchers.IO) {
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
            runCatching { manager.autoConnect(context, 6_000) }
            isConnected
        }.also { if (it) afterConnect() }
    }

    /** Připojení na známý port, používá se v testech. */
    suspend fun connect(port: Int): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!isConnected) manager.connect("127.0.0.1", port)
            isConnected
        }
    }

    suspend fun pair(port: Int, code: String): Boolean = withContext(Dispatchers.IO) {
        lock.withLock { manager.pair("127.0.0.1", port, code) }
    }

    /** Po restartu telefonu se ladění přes Wi-Fi vypne. S tímto právem ho CleanOS zapne sám. */
    private suspend fun afterConnect() {
        if (!canUseSecureSettings) run("pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS")
    }

    override suspend fun run(command: String): ShellResult = withContext(Dispatchers.IO) {
        if (!isConnected && !connect()) return@withContext ShellResult("Není spojení s laděním", -2)
        try {
            execute(command)
        } catch (e: Exception) {
            // Spojení mohlo usnout, jednou se zkusí znovu.
            runCatching { manager.disconnect() }
            if (!connect()) return@withContext ShellResult("Spojení se přerušilo", -2)
            runCatching { execute(command) }.getOrElse { ShellResult(it.message.orEmpty(), -3) }
        }
    }

    private fun execute(command: String): ShellResult =
        manager.openStream("shell:" + ShellText.wrap(command)).use { stream ->
            ShellText.parse(stream.openInputStream().readAll())
        }

    /** Konec spojení ze strany telefonu hlásí knihovna výjimkou, přečtený text tím není ztracený. */
    private fun java.io.InputStream.readAll(): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        try {
            while (true) {
                val count = read(buffer)
                if (count < 0) break
                out.write(buffer, 0, count)
            }
        } catch (e: java.io.IOException) {
            if (out.size() == 0) throw e
        }
        return out.toString("UTF-8").replace("\r\n", "\n")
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
        @Volatile private var instance: Adb? = null

        fun get(context: Context): Adb = instance ?: synchronized(this) {
            instance ?: Adb(context.applicationContext).also { instance = it }
        }
    }
}
