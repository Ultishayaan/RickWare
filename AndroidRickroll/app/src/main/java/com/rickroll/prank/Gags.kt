package com.rickroll.prank

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full-screen gags that are not the usual audio/video rickroll:
 * fake update, runaway OK dialog, cracked screen, meme card, diploma,
 * fake battery toast and the "missed me?" welcome back.
 */
class Gags(private val context: Context, private val windowManager: WindowManager?) {

    private val handler = Handler(Looper.getMainLooper())
    private var active = 0

    fun isBusy(): Boolean = active > 0

    private fun canDraw(): Boolean = windowManager != null && Settings.canDrawOverlays(context)

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    private fun attach(
        view: View,
        touchable: Boolean,
        width: Int = WindowManager.LayoutParams.MATCH_PARENT,
        height: Int = WindowManager.LayoutParams.MATCH_PARENT,
        gravity: Int = Gravity.FILL
    ): Boolean {
        val wm = windowManager ?: return false
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        val params = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply { this.gravity = gravity }
        return try {
            wm.addView(view, params)
            synchronized(this) { active++ }
            true
        } catch (e: Exception) {
            Log.e(TAG, "could not add overlay", e)
            false
        }
    }

    private fun detach(view: View?) {
        val wm = windowManager ?: return
        if (view == null || view.parent == null) return
        try {
            wm.removeView(view)
        } catch (e: Exception) {
            Log.w(TAG, "could not remove overlay", e)
        }
        synchronized(this) { if (active > 0) active-- }
    }

    private fun rounded(color: Int, radiusDp: Float): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusDp * context.resources.displayMetrics.density
    }

    private fun label(text: String, size: Float, color: Int): TextView = TextView(context).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
    }

    /** 0% -> 99%, stalls for eight awkward seconds, then "100%" and rickrolls. */
    fun showFakeUpdate(onFinished: () -> Unit) {
        if (!canDraw()) {
            onFinished()
            return
        }

        val root = FrameLayout(context).apply { setBackgroundColor(0xFF101010.toInt()) }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), dp(32), dp(32), dp(32))
        }

        val percent = label("0%", 44f, Color.WHITE).apply { setPadding(0, dp(16), 0, dp(16)) }
        val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
        }

        box.addView(label("Installing system update", 24f, Color.WHITE))
        box.addView(percent)
        box.addView(bar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        box.addView(label("Do not turn off your device.", 13f, 0xFFAAAAAA.toInt()).apply {
            setPadding(0, dp(16), 0, 0)
        })
        root.addView(box, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER })

        if (!attach(root, touchable = false)) {
            onFinished()
            return
        }

        var value = 0
        val tick = object : Runnable {
            override fun run() {
                if (value < 99) {
                    value = minOf(99, value + Random.nextInt(1, 5))
                    bar.progress = value
                    percent.text = "$value%"
                    handler.postDelayed(this, if (value > 90) 420L else 150L)
                } else {
                    handler.postDelayed({
                        bar.progress = 100
                        percent.text = "100%"
                        handler.postDelayed({
                            detach(root)
                            onFinished()
                        }, 900)
                    }, 8000)
                }
            }
        }
        handler.postDelayed(tick, 400)
    }

    /** A fake error dialog whose OK button teleports for the first six taps. */
    fun showRunawayDialog() {
        if (!canDraw()) return

        val root = FrameLayout(context).apply { setBackgroundColor(0x66000000) }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(20))
            background = rounded(0xFFF5F5F5.toInt(), 16f)
        }
        card.addView(label("System Error", 22f, 0xFF202020.toInt()))
        card.addView(label("An unexpected error occurred. Tap OK to continue.", 15f, 0xFF444444.toInt()).apply {
            setPadding(0, dp(12), 0, dp(16))
            gravity = Gravity.START
        })
        val cancel = Button(context).apply { text = "Cancel" }
        card.addView(cancel)
        root.addView(card, FrameLayout.LayoutParams(dp(300), FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })

        val ok = Button(context).apply { text = "OK" }
        root.addView(ok, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))

        var closed = false
        fun close() {
            if (closed) return
            closed = true
            detach(root)
        }

        cancel.setOnClickListener { close() }

        var dodges = 0
        ok.setOnTouchListener { view, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                dodges++
                if (dodges >= 6) {
                    close()
                } else {
                    val maxX = (root.width - view.width).coerceAtLeast(dp(60))
                    val maxY = (root.height - view.height).coerceAtLeast(dp(120))
                    view.x = Random.nextInt(dp(8), maxX).toFloat()
                    view.y = Random.nextInt(dp(60), maxY).toFloat()
                }
                true
            } else {
                true
            }
        }

        if (!attach(root, touchable = true)) return
        root.post {
            ok.x = (root.width - ok.width) / 2f
            ok.y = root.height * 0.62f
        }
        handler.postDelayed({ close() }, 15000)
    }

    /** Seven jagged cracks plus its shadow for about two seconds. */
    fun showCrack() {
        if (!canDraw()) return
        try {
            val metrics = context.resources.displayMetrics
            val width = metrics.widthPixels
            val height = metrics.heightPixels
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x99000000.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 6f
            }
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xE6FFFFFF.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }

            val originX = width * (0.25f + Random.nextFloat() * 0.5f)
            val originY = height * (0.15f + Random.nextFloat() * 0.6f)

            repeat(10) {
                val path = Path().apply { moveTo(originX, originY) }
                var x = originX
                var y = originY
                var angle = Random.nextFloat() * 6.28f
                repeat(Random.nextInt(7, 15)) {
                    angle += (Random.nextFloat() - 0.5f) * 1.1f
                    val length = 18f + Random.nextFloat() * 55f
                    x += cos(angle) * length
                    y += sin(angle) * length
                    path.lineTo(x, y)
                }
                canvas.drawPath(path, shadow)
                canvas.drawPath(path, line)
            }
            canvas.drawCircle(originX, originY, 14f, shadow)
            canvas.drawCircle(originX, originY, 10f, line)

            val view = ImageView(context).apply {
                setImageBitmap(bitmap)
                scaleType = ImageView.ScaleType.FIT_XY
            }
            if (attach(view, touchable = false)) {
                handler.postDelayed({
                    detach(view)
                    bitmap.recycle()
                }, 2200)
            } else {
                bitmap.recycle()
            }
        } catch (e: Exception) {
            Log.e(TAG, "could not draw the crack", e)
        }
    }

    /** Big picture, big caption, five seconds of silence. */
    fun showMeme() {
        if (!canDraw()) return
        val root = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }
        val image = ImageView(context).apply {
            setImageResource(R.drawable.e)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(24), dp(48), dp(24), dp(48))
        }
        root.addView(image, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        root.addView(label("NEVER GONNA GIVE YOU UP", 18f, 0xFFFF3B6B.toInt()).apply {
            setPadding(0, 0, 0, dp(40))
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.BOTTOM })

        if (attach(root, touchable = false)) {
            handler.postDelayed({ detach(root) }, 5000)
        }
    }

    fun showDiploma(count: Int) {
        if (!canDraw()) return
        val root = FrameLayout(context).apply { setBackgroundColor(0x99000000.toInt()) }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(32), dp(28), dp(32))
            background = GradientDrawable().apply {
                setColor(0xFF14142B.toInt())
                cornerRadius = dp(18).toFloat()
                setStroke(dp(2), 0xFFE94560.toInt())
            }
        }

        card.addView(label("★ ★ ★", 18f, 0xFFFFD166.toInt()))
        card.addView(label("RICKROLL DIPLOMA", 20f, 0xFFE94560.toInt()).apply {
            setPadding(0, dp(8), 0, dp(8))
        })
        card.addView(label("This device has been rickrolled", 14f, 0xFFFFFFFF.toInt()))
        card.addView(label("$count times", 26f, 0xFFFFFFFF.toInt()).apply {
            setPadding(0, dp(4), 0, dp(4))
        })
        card.addView(label(android.os.Build.MODEL ?: "ViewBoard", 13f, 0xFFAAAAAA.toInt()))
        card.addView(label("Signed, Rick Astley", 13f, 0xFF8888AA.toInt()).apply {
            setPadding(0, dp(12), 0, 0)
        })

        root.addView(card, FrameLayout.LayoutParams(dp(320), FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        })

        var closed = false
        fun close() {
            if (closed) return
            closed = true
            detach(root)
        }
        root.setOnClickListener { close() }

        if (attach(root, touchable = true)) {
            handler.postDelayed({ close() }, 9000)
        }
    }

    fun showBatteryToast() {
        showToast("Battery 1% — connect charger", 0xFF202020.toInt(), 0xFFFFD166.toInt())
    }

    fun showWelcomeBack() {
        showToast("Missed me? ♥", 0xFF14142B.toInt(), 0xFFE94560.toInt())
    }

    fun showWatchdogRestored() {
        showToast("Nice try", 0xFF14142B.toInt(), 0xFFE94560.toInt())
    }

    private fun showToast(message: String, background: Int, textColor: Int) {
        if (!canDraw()) return
        val wm = windowManager ?: return
        val view = TextView(context).apply {
            text = message
            textSize = 14f
            setTextColor(textColor)
            setPadding(dp(18), dp(10), dp(18), dp(10))
            this.background = rounded(background, 40f)
            elevation = dp(8).toFloat()
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(40)
        }
        try {
            wm.addView(view, params)
        } catch (e: Exception) {
            Log.w(TAG, "could not show toast", e)
            return
        }
        handler.postDelayed({
            try {
                wm.removeView(view)
            } catch (e: Exception) {
            }
        }, 3200)
    }

    companion object {
        private const val TAG = "RickrollGags"
    }
}
