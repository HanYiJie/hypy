package com.kingzcheung.xime.service

import android.content.Context
import android.graphics.Paint
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout

/** IME 根容器：边缘手势排除、鼠标悬停、触摸取消；听写区域追踪已删除。 */
class VoiceKeyboardContainer(
    context: Context,
    private val uiStateProvider: () -> InputUIState,
    private val onUiStateChanged: (InputUIState) -> Unit,
    private val onPerformVibration: (View) -> Unit,
    private val onPerformUndo: () -> Unit,
    private val onPerformSearch: () -> Unit,
    private val onTouchCancel: () -> Unit = {},
    private val acceptTouchDown: (Long) -> Boolean = { true },
    private val allowPreviewTouch: (MotionEvent) -> Boolean = { true },
    /** 手指按下（不是手柄模拟的那一下）：手柄模式退出、焦点框消失。 */
    private val onFingerDown: () -> Unit = {},
) : FrameLayout(context) {

    private var discardTouchGesture = false
    private var primaryMouseDown = false

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0f
    }

    private var edgeExclusion: KeyboardEdgeExclusion? = null

    /** 按键区左右两边挡住系统边缘手势，null 是不挡，见 [keyboardEdgeExclusionBands]。 */
    fun setEdgeExclusion(spec: KeyboardEdgeExclusion?) {
        if (spec == edgeExclusion) return
        edgeExclusion = spec
        applyEdgeExclusion()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) applyEdgeExclusion()
    }

    private fun applyEdgeExclusion() {
        if (!com.kingzcheung.xime.platform.AndroidPlatform.gestureExclusion) return
        systemGestureExclusionRects = keyboardEdgeExclusionBands(width, height, edgeExclusion, resources.displayMetrics.density)
            .map { android.graphics.Rect(it.left, it.top, it.right, it.bottom) }
    }

    fun updateHeight(heightDp: Int) {
        val heightPx = (heightDp * resources.displayMetrics.density).toInt()
        val params = layoutParams ?: return
        if (params.height != heightPx) {
            params.height = heightPx
            layoutParams = params
            requestLayout()
        }
    }

    /**
     * 鼠标指针此刻停在键盘窗口上（悬停事件，11-26）。三星等可以把鼠标右键设成「返回」，应用只收到返回键，
     * 指着键盘按右键也会把键盘收起；服务看这个决定来自鼠标的返回收不收键盘。
     */
    var mouseOverKeyboard = false
        private set

    fun clearMouseHover() { mouseOverKeyboard = false }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_MOUSE))
            mouseOverKeyboard = event.actionMasked != MotionEvent.ACTION_HOVER_EXIT
        return super.dispatchHoverEvent(event)
    }

    override fun onDetachedFromWindow() {
        mouseOverKeyboard = false
        primaryMouseDown = false
        super.onDetachedFromWindow()
    }

    private fun cancelMouseChord(event: MotionEvent) {
        if (!primaryMouseDown || !event.isFromSource(InputDevice.SOURCE_MOUSE) ||
            event.buttonState and MotionEvent.BUTTON_PRIMARY.inv() == 0) return
        primaryMouseDown = false
        val cancel = MotionEvent.obtain(event)
        cancel.action = MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
        onTouchCancel()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_MOUSE)) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (ev.buttonState and MotionEvent.BUTTON_PRIMARY != 0) primaryMouseDown = true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> primaryMouseDown = false
                MotionEvent.ACTION_MOVE -> cancelMouseChord(ev)
            }
        }
        logCanceledTouch(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!acceptTouchDown(ev.downTime) && !allowPreviewTouch(ev)) {
                    discardTouchGesture = true
                    return false
                }
                discardTouchGesture = false
                if (!ev.isFromSource(InputDevice.SOURCE_MOUSE)) onFingerDown()
                handleActionDown(ev)
            }
            MotionEvent.ACTION_MOVE -> if (!discardTouchGesture) handleActionMove(ev)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!discardTouchGesture) handleActionUp()
                discardTouchGesture = false
            }
        }
        return if (discardTouchGesture) false else super.dispatchTouchEvent(ev)
    }

    private fun logCanceledTouch(ev: MotionEvent) {
        val masked = ev.actionMasked
        val whole = masked == MotionEvent.ACTION_CANCEL
        val one = (masked == MotionEvent.ACTION_POINTER_UP || masked == MotionEvent.ACTION_UP) &&
            ev.flags and MotionEvent.FLAG_CANCELED != 0
        if (!whole && !one) return
        val w = width.coerceAtLeast(1)
        val xs = (0 until ev.pointerCount).joinToString(",") { (ev.getX(it) * 100 / w).toInt().toString() }
        com.kingzcheung.xime.util.FileLogger.w("TouchCancel",
            "${if (whole) "gesture" else "pointer"} pointers=${ev.pointerCount} x%=$xs " +
                "heldMs=${ev.eventTime - ev.downTime} width=$w")
    }

    private fun handleActionDown(@Suppress("UNUSED_PARAMETER") ev: MotionEvent) {}
    private fun handleActionUp() {}
    private fun handleActionMove(@Suppress("UNUSED_PARAMETER") ev: MotionEvent) {}
}
