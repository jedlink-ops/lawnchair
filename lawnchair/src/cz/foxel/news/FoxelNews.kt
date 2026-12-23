package cz.foxel.news

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Html
import android.util.Log
import android.util.LruCache
import android.util.Xml
import android.widget.ImageView
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import org.xmlpull.v1.XmlPullParser

class NewsArticle(val title: String, val link: String, val image: String?, val time: Long, val source: String)

class NewsSource(val id: String, val name: String, val url: String)

/** Zprávy z RSS vybraných webů pro panel vlevo od plochy. */
object FoxelNews {
    private const val TAG = "FoxelNews"
    private const val MAX_AGE = 15 * 60_000L

    val sources = listOf(
        NewsSource("irozhlas", "iROZHLAS", "https://www.irozhlas.cz/rss/irozhlas"),
        NewsSource("novinky", "Novinky.cz", "https://www.novinky.cz/rss"),
        NewsSource("seznam", "Seznam Zprávy", "https://www.seznamzpravy.cz/rss"),
        NewsSource("svetandroida", "Svět Androida", "https://www.svetandroida.cz/feed/"),
    )

    @Volatile
    var articles: List<NewsArticle> = emptyList()
        private set
    var failed = false
        private set
    private var loadedAt = 0L
    private var busy = false

    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(4)
    private val pictures = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun prefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences("foxel_news", Context.MODE_PRIVATE)

    fun isEnabled(context: Context, source: NewsSource) = prefs(context).getBoolean("src_" + source.id, true)

    fun setEnabled(context: Context, source: NewsSource, enabled: Boolean) {
        prefs(context).edit().putBoolean("src_" + source.id, enabled).apply()
        loadedAt = 0L
    }

    fun ownFeed(context: Context): String = prefs(context).getString("own", "").orEmpty()

    fun setOwnFeed(context: Context, value: String) {
        val address = value.trim().removePrefix("http://").removePrefix("https://")
        prefs(context).edit().putString("own", if (address.isEmpty()) "" else "https://$address").apply()
        loadedAt = 0L
    }

    fun refresh(context: Context, force: Boolean, done: () -> Unit) {
        val fresh = loadedAt != 0L && System.currentTimeMillis() - loadedAt < MAX_AGE
        if (busy || (fresh && !force)) return
        busy = true
        if (force) failed = false
        val active = sources.filter { isEnabled(context, it) }.toMutableList()
        val own = ownFeed(context)
        if (own.isNotEmpty()) active += NewsSource("own", (Uri.parse(own).host ?: own).removePrefix("www."), own)
        thread(name = "foxel-news") {
            val jobs = active.map { source ->
                pool.submit(
                    Callable {
                        try {
                            fetch(source.url) { parse(it, source.name) }
                        } catch (e: Exception) {
                            Log.w(TAG, "${source.name}: $e")
                            null
                        }
                    },
                )
            }
            val lists = jobs.mapNotNull { runCatching { it.get() }.getOrNull() }
            val now = System.currentTimeMillis()
            val sorted = lists.flatten().distinctBy { it.link }.sortedByDescending { minOf(it.time, now) }.take(120)
            main.post {
                busy = false
                failed = lists.isEmpty() && active.isNotEmpty()
                if (!failed) {
                    articles = sorted
                    loadedAt = now
                }
                done()
            }
        }
    }

    private fun <T> fetch(address: String, block: (InputStream) -> T): T {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 10000
        connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Foxel/2")
        try {
            return connection.inputStream.use(block)
        } finally {
            connection.disconnect()
        }
    }

    private fun parse(input: InputStream, source: String): List<NewsArticle> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)
        val out = ArrayList<NewsArticle>()
        val title = StringBuilder()
        val link = StringBuilder()
        val date = StringBuilder()
        val sznImage = StringBuilder()
        var image: String? = null
        var inItem = false
        var inSznImage = false
        var tag = ""
        while (out.size < 40) {
            when (parser.next()) {
                XmlPullParser.END_DOCUMENT -> return out

                XmlPullParser.START_TAG -> {
                    tag = parser.name
                    if (tag == "item" || tag == "entry") {
                        inItem = true
                        image = null
                        listOf(title, link, date, sznImage).forEach { it.setLength(0) }
                    }
                    if (tag == "szn:image") inSznImage = true
                    if (inItem) {
                        val url = parser.getAttributeValue(null, "url")
                        val picture = parser.getAttributeValue(null, "type").orEmpty().startsWith("image") ||
                            parser.getAttributeValue(null, "medium") == "image"
                        if (image == null && url != null &&
                            (tag == "media:thumbnail" || ((tag == "enclosure" || tag == "media:content") && picture))
                        ) {
                            image = url
                        }
                        if (tag == "link" && link.isBlank()) parser.getAttributeValue(null, "href")?.let { link.append(it) }
                    }
                }

                XmlPullParser.TEXT -> if (inItem) {
                    val text = parser.text.orEmpty()
                    when (tag) {
                        "title" -> title.append(text)
                        "link" -> link.append(text)
                        "pubDate", "published" -> date.append(text)
                        "szn:url" -> if (inSznImage) sznImage.append(text)
                    }
                }

                XmlPullParser.END_TAG -> {
                    if (parser.name == "szn:image") inSznImage = false
                    if (parser.name == "item" || parser.name == "entry") {
                        inItem = false
                        val address = link.toString().trim()
                        val picture = image ?: sznImage.toString().trim().ifEmpty { null }
                        if (address.startsWith("http") && title.isNotBlank()) {
                            out += NewsArticle(
                                title = Html.fromHtml(title.toString().trim(), Html.FROM_HTML_MODE_LEGACY).toString(),
                                link = address,
                                image = picture?.let { if (it.startsWith("//")) "https:$it" else it }
                                    ?.replace("|", "%7C")?.replace(" ", "%20"),
                                time = parseDate(date.toString().trim()),
                                source = source,
                            )
                        }
                    }
                    tag = ""
                }
            }
        }
        return out
    }

    private fun parseDate(value: String): Long {
        for (pattern in listOf("EEE, d MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss z", "yyyy-MM-dd'T'HH:mm:ssXXX")) {
            runCatching { SimpleDateFormat(pattern, Locale.US).parse(value)?.time }.getOrNull()?.let { return it }
        }
        return 0L
    }

    /** Načte obrázek zmenšený zhruba na šířku karty. */
    fun picture(address: String, view: ImageView, width: Int) {
        view.tag = address
        val cached = pictures.get(address)
        view.setImageBitmap(cached)
        if (cached != null) return
        pool.execute {
            if (view.tag != address) return@execute
            val bitmap = runCatching {
                val raw = fetch(address) { it.readBytes() }
                val options = BitmapFactory.Options()
                options.inJustDecodeBounds = true
                BitmapFactory.decodeByteArray(raw, 0, raw.size, options)
                var sample = 1
                while (options.outWidth / (sample * 2) >= width * 2 / 3) sample *= 2
                options.inJustDecodeBounds = false
                options.inSampleSize = sample
                BitmapFactory.decodeByteArray(raw, 0, raw.size, options)
            }.getOrNull() ?: return@execute
            main.post {
                pictures.put(address, bitmap)
                if (view.tag == address) {
                    view.setImageBitmap(bitmap)
                    view.alpha = 0f
                    view.animate().alpha(1f).setDuration(180).start()
                }
            }
        }
    }

    fun age(time: Long): String {
        val minutes = (System.currentTimeMillis() - time) / 60_000
        return when {
            time == 0L -> ""
            minutes < 1 -> " · teď"
            minutes < 60 -> " · před $minutes min"
            minutes < 1440 -> " · před ${minutes / 60} h"
            else -> " · " + SimpleDateFormat("d. M.", Locale("cs")).format(Date(time))
        }
    }
}
