package cz.foxel.news

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.R
import kotlin.math.abs

@SuppressLint("ViewConstructor", "SetTextI18n", "InlinedApi")
class NewsPanel(private val launcher: LawnchairLauncher, private val overlay: FoxelOverlay) : FrameLayout(launcher) {

    val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private val surface = system(android.R.color.system_neutral1_900, android.R.color.system_neutral1_50, 0xFF1A1C1E, 0xFFF1F0F4)
    private val card = system(android.R.color.system_neutral1_800, android.R.color.system_neutral1_10, 0xFF2F3033, 0xFFFDFBFF)
    private val pill = system(android.R.color.system_neutral2_700, android.R.color.system_accent2_100, 0xFF45474F, 0xFFDBE2F9)
    private val primary = system(android.R.color.system_neutral1_100, android.R.color.system_neutral1_900, 0xFFE3E2E6, 0xFF1A1C1E)
    private val secondary = system(android.R.color.system_neutral2_300, android.R.color.system_neutral2_600, 0xFFABABB4, 0xFF5C5E67)
    private val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private val columns = if (resources.configuration.screenWidthDp >= 580) 2 else 1
    private val list = ListView(launcher)
    private val message = text(16f, secondary)
    private val adapter = Rows()

    private val slop = ViewConfiguration.get(launcher).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var tracker: VelocityTracker? = null

    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()

    private fun system(darkId: Int, lightId: Int, darkColor: Long, lightColor: Long): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getColor(if (dark) darkId else lightId)
    } else {
        (if (dark) darkColor else lightColor).toInt()
    }

    private fun round(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun ripple(radius: Int) = RippleDrawable(ColorStateList.valueOf((primary and 0xFFFFFF) or 0x22000000), null, round(-1, radius))

    private fun text(size: Float, color: Int, bold: Boolean = false) = TextView(launcher).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(color)
        if (bold) typeface = medium
    }

    init {
        isClickable = true
        setBackgroundColor(surface)
        val column = LinearLayout(launcher).apply { orientation = LinearLayout.VERTICAL }
        val header = LinearLayout(launcher).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), 0, dp(12), 0)
        }
        header.addView(text(26f, primary).apply { text = "Novinky" }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(button("Discover") { openDiscover() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)))
        header.addView(icon(R.drawable.ic_foxel_refresh, "Obnovit") { load(true) }, LinearLayout.LayoutParams(dp(46), dp(46)))
        header.addView(icon(R.drawable.ic_foxel_tune, "Zdroje zpráv") { chooseSources() }, LinearLayout.LayoutParams(dp(46), dp(46)))
        column.addView(header, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(64)))

        list.divider = null
        list.selector = ColorDrawable(0)
        list.isVerticalScrollBarEnabled = false
        list.clipToPadding = false
        list.adapter = adapter
        column.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        message.gravity = Gravity.CENTER
        message.setPadding(dp(32), 0, dp(32), 0)
        addView(message, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        @Suppress("DEPRECATION")
        setOnApplyWindowInsetsListener { _, insets ->
            column.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop + dp(4), insets.systemWindowInsetRight, 0)
            list.setPadding(dp(12), 0, dp(12), insets.systemWindowInsetBottom + dp(20))
            insets
        }
        show()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestApplyInsets()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        place(overlay.progress)
    }

    fun place(progress: Float) {
        val full = if (width > 0) width else resources.displayMetrics.widthPixels
        translationX = -(1 - progress) * full
        visibility = if (progress > 0f) VISIBLE else INVISIBLE
    }

    fun opening() = load(false)

    private fun show() {
        adapter.notifyDataSetChanged()
        message.visibility = if (FoxelNews.articles.isEmpty()) VISIBLE else GONE
        message.text = if (FoxelNews.failed) {
            "Zprávy se nepodařilo načíst. Zkontroluj internet a zkus to znovu."
        } else {
            "Načítám zprávy…"
        }
    }

    private fun load(force: Boolean) {
        FoxelNews.refresh(launcher, force) {
            show()
            if (FoxelNews.articles.isEmpty() && !FoxelNews.failed) message.text = "Žádné zprávy. Zapni si vpravo nahoře nějaký zdroj."
            if (FoxelNews.articles.isNotEmpty() && FoxelNews.failed) toast("Zprávy se nepodařilo obnovit")
            if (force) list.setSelection(0)
        }
        if (force && FoxelNews.articles.isEmpty()) show()
    }

    private fun toast(value: String) = Toast.makeText(launcher, value, Toast.LENGTH_SHORT).show()

    private fun button(label: String, action: () -> Unit) = text(14f, primary, true).apply {
        text = label
        gravity = Gravity.CENTER
        setPadding(dp(16), 0, dp(16), 0)
        background = round(pill, 18)
        foreground = ripple(18)
        setOnClickListener { action() }
    }

    private fun icon(drawable: Int, label: String, action: () -> Unit) = ImageView(launcher).apply {
        setImageResource(drawable)
        setColorFilter(secondary, PorterDuff.Mode.SRC_IN)
        contentDescription = label
        setPadding(dp(11), dp(11), dp(11), dp(11))
        setOnClickListener { action() }
    }

    private fun start(intent: Intent) {
        try {
            launcher.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            toast("Nejde otevřít")
        }
    }

    private fun openDiscover() = start(
        launcher.packageManager.getLaunchIntentForPackage("com.google.android.googlequicksearchbox")
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")),
    )

    private fun read(article: NewsArticle) {
        // karta prohlížeče s křížkem, po zavření se vrátí do novinek
        val session = Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) }
        start(
            Intent(Intent.ACTION_VIEW, Uri.parse(article.link))
                .putExtras(session)
                .putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", surface),
        )
    }

    private fun dialog() = AlertDialog.Builder(ContextThemeWrapper(launcher, android.R.style.Theme_DeviceDefault_DayNight))

    private fun chooseSources() {
        val sources = FoxelNews.sources
        val checked = BooleanArray(sources.size) { FoxelNews.isEnabled(launcher, sources[it]) }
        dialog().setTitle("Zdroje zpráv")
            .setMultiChoiceItems(sources.map { it.name }.toTypedArray<CharSequence>(), checked) { _, i, on -> FoxelNews.setEnabled(launcher, sources[i], on) }
            .setNeutralButton("Vlastní RSS") { _, _ -> ownSource() }
            .setPositiveButton("Hotovo") { _, _ -> load(true) }
            .show()
    }

    private fun ownSource() {
        val builder = dialog()
        val input = EditText(builder.context).apply {
            setText(FoxelNews.ownFeed(launcher))
            hint = "https://…"
            isSingleLine = true
        }
        val box = FrameLayout(builder.context).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(input)
        }
        builder.setTitle("Adresa RSS kanálu").setView(box)
            .setNegativeButton("Zrušit", null)
            .setPositiveButton("Uložit") { _, _ ->
                FoxelNews.setOwnFeed(launcher, input.text.toString())
                load(true)
            }
            .show()
    }

    // zavření přejetím doleva
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> begin(event)

            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(event)
                startDragIfNeeded(event)
            }
        }
        return dragging
    }

    private fun begin(event: MotionEvent) {
        dragging = false
        downX = event.x
        downY = event.y
        tracker?.recycle()
        tracker = VelocityTracker.obtain().also { it.addMovement(event) }
    }

    private fun startDragIfNeeded(event: MotionEvent) {
        val dx = event.rawX - translationX - downX
        if (!dragging && dx < -slop && abs(dx) > abs(event.y - downY) * 1.3f) {
            dragging = true
            downX = event.rawX
            overlay.stopAnimation()
            parent.requestDisallowInterceptTouchEvent(true)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> begin(event)

            MotionEvent.ACTION_MOVE -> {
                val raw = MotionEvent.obtain(event).apply { setLocation(event.rawX, event.rawY) }
                tracker?.addMovement(raw)
                raw.recycle()
                if (dragging) overlay.update(1f + (event.rawX - downX) / width) else startDragIfNeeded(event)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    tracker?.computeCurrentVelocity(1000)
                    val speed = tracker?.xVelocity ?: 0f
                    val limit = dp(400)
                    overlay.animateTo(if (speed < -limit) 0f else if (speed > limit || overlay.progress > .6f) 1f else 0f)
                }
                dragging = false
                tracker?.recycle()
                tracker = null
            }
        }
        return true
    }

    private class Holder(val box: View, val image: ImageView, val title: TextView, val info: TextView)

    private inner class Rows : BaseAdapter() {
        override fun getCount() = (FoxelNews.articles.size + columns - 1) / columns
        override fun getItem(position: Int): Any = position
        override fun getItemId(position: Int) = position.toLong()
        override fun isEnabled(position: Int) = false

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = convertView as? LinearLayout ?: LinearLayout(launcher).also { row ->
                repeat(columns) {
                    row.addView(
                        createCard(),
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) },
                    )
                }
            }
            for (i in 0 until columns) bind(row.getChildAt(i).tag as Holder, FoxelNews.articles.getOrNull(position * columns + i))
            return row
        }

        private fun createCard(): View {
            val box = LinearLayout(launcher).apply {
                orientation = LinearLayout.VERTICAL
                background = round(card, 24)
                foreground = ripple(24)
                clipToOutline = true
            }
            val image = ImageView(launcher).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(pill)
            }
            box.addView(image, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(190)))
            val title = text(18f, primary, true).apply {
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(16), dp(14), dp(16), dp(6))
                if (columns > 1) setLines(3)
            }
            box.addView(title)
            val info = text(13f, secondary).apply { setPadding(dp(16), 0, dp(16), dp(16)) }
            box.addView(info)
            box.tag = Holder(box, image, title, info)
            return box
        }

        private fun bind(holder: Holder, article: NewsArticle?) {
            holder.box.visibility = if (article == null) INVISIBLE else VISIBLE
            if (article == null) return
            holder.title.text = article.title
            holder.info.text = article.source + FoxelNews.age(article.time)
            holder.image.alpha = 1f
            if (article.image != null) {
                holder.image.visibility = VISIBLE
                FoxelNews.picture(article.image, holder.image, resources.displayMetrics.widthPixels / columns)
            } else {
                holder.image.tag = null
                holder.image.setImageBitmap(null)
                holder.image.visibility = if (columns > 1) VISIBLE else GONE
            }
            holder.box.setOnClickListener { read(article) }
        }
    }
}
