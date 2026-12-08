package com.lhacenmed.chessreview.capture

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.content.edit
import com.lhacenmed.chessreview.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** The floating button over other apps. A tap reads the position on screen into the app; it never shows anything about it,
 *  only whether it was saved. It can be dragged anywhere and settles against the nearer edge. */
@SuppressLint("ClickableViewAccessibility") // a tap is reported through performClick
class FloatingButton(private val context: Context, private val onTap: () -> Unit) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val prefs = context.getSharedPreferences("floating-button", Context.MODE_PRIVATE)
    private val density = context.resources.displayMetrics.density
    private val size = dp(52)
    private val edge = dp(8)

    private val icon = ImageView(context).apply {
        setImageResource(R.drawable.ic_capture)
        scaleType = ImageView.ScaleType.CENTER
    }
    private val view = FrameLayout(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xFF232325.toInt())
            setStroke(dp(1), 0xFF3A3A3D.toInt())
        }
        elevation = dp(6).toFloat()
        contentDescription = "Save the position on screen"
        addView(icon, FrameLayout.LayoutParams(size, size))
        setOnClickListener { onTap() }
    }
    private val params = WindowManager.LayoutParams(
        size, size,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = prefs.getInt("x", screenWidth() - size - edge)
        y = prefs.getInt("y", context.resources.displayMetrics.heightPixels / 3)
    }
    private var pulse: ObjectAnimator? = null

    init {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var start = Triple(0f, 0f, 0 to 0)
        var dragging = false
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    start = Triple(event.rawX, event.rawY, params.x to params.y)
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val (dx, dy) = event.rawX - start.first to event.rawY - start.second
                    if (abs(dx) > slop || abs(dy) > slop) dragging = true
                    if (dragging) {
                        params.x = start.third.first + dx.roundToInt()
                        params.y = start.third.second + dy.roundToInt()
                        windowManager.updateViewLayout(view, params)
                    }
                }
                MotionEvent.ACTION_UP -> if (dragging) settle() else view.performClick()
            }
            true
        }
    }

    fun show() {
        windowManager.addView(view, params)
    }

    fun remove() {
        pulse?.cancel()
        if (view.isAttachedToWindow) windowManager.removeView(view)
    }

    /** Hidden while the screen is captured, so it is not in the picture. */
    fun setHidden(hidden: Boolean) {
        view.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        if (hidden) pulse?.pause() else pulse?.resume() // a hidden pulse would still redraw the screen it waits on
    }

    fun working() {
        view.isEnabled = false
        pulse = ObjectAnimator.ofFloat(icon, View.ALPHA, 1f, 0.35f).apply {
            duration = 450
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    /** Shows a check mark or an error mark for a moment, then the usual icon. */
    fun finished(saved: Boolean) {
        pulse?.cancel()
        icon.alpha = 1f
        icon.setImageResource(if (saved) R.drawable.ic_check else R.drawable.ic_error)
        view.postDelayed({
            icon.setImageResource(R.drawable.ic_capture)
            view.isEnabled = true
        }, 900)
    }

    private fun settle() {
        val target = if (params.x + size / 2 < screenWidth() / 2) edge else screenWidth() - size - edge
        ValueAnimator.ofInt(params.x, target).apply {
            duration = 160
            addUpdateListener {
                params.x = it.animatedValue as Int
                if (view.isAttachedToWindow) windowManager.updateViewLayout(view, params)
            }
            start()
        }
        params.y = params.y.coerceIn(0, context.resources.displayMetrics.heightPixels - size)
        prefs.edit { putInt("x", target).putInt("y", params.y) }
    }

    private fun screenWidth() = context.resources.displayMetrics.widthPixels

    private fun dp(value: Int) = (value * density).roundToInt()
}
