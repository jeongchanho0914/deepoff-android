package pony.tothemoon.feature.timer.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * 저자극 모드(Low-Stimulus Veil) 전역 터치 통과 오버레이.
 * - 터치·스크롤·키보드 입력·뒤로가기 제스처를 100% 통과시키면서 화면 채도·밝기 자극만 차분히 낮춤
 * - 모든 공개 메서드는 어느 스레드에서 호출해도 메인 스레드로 안전하게 디스패치됨
 */
object LowStimulusOverlay {

    private const val FADE_IN_DURATION_MS = 200L
    private const val FADE_OUT_DURATION_MS = 180L
    private val VEIL_COLOR = Color.argb(255, 18, 20, 24)

    private val mainHandler = Handler(Looper.getMainLooper())

    private var overlayView: View? = null
    private var currentAnimator: ObjectAnimator? = null
    private var isHiding: Boolean = false

    @Volatile
    private var showing: Boolean = false

    fun show(context: Context, level: Int = 1) {
        val appContext = context.applicationContext
        val targetAlpha = alphaForLevel(level)
        runOnMain {
            if (!Settings.canDrawOverlays(appContext)) return@runOnMain

            val existing = overlayView
            if (existing != null) {
                if (existing.isAttachedToWindow) {
                    cancelAnimator()
                    isHiding = false
                    showing = true
                    val currentAlpha = existing.alpha
                    if (currentAlpha != targetAlpha) {
                        currentAnimator = ObjectAnimator.ofFloat(
                            existing,
                            View.ALPHA,
                            currentAlpha,
                            targetAlpha,
                        ).apply {
                            duration = FADE_IN_DURATION_MS
                            addListener(object : AnimatorListenerAdapter() {
                                override fun onAnimationEnd(animation: Animator) {
                                    if (currentAnimator === animation) {
                                        currentAnimator = null
                                    }
                                }
                            })
                            start()
                        }
                    }
                    return@runOnMain
                } else {
                    cancelAnimator()
                    overlayView = null
                    isHiding = false
                }
            }

            val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                ?: return@runOnMain

            val view = View(appContext).apply {
                setBackgroundColor(VEIL_COLOR)
                alpha = 0f
                isClickable = false
                isFocusable = false
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

            val added = runCatching { windowManager.addView(view, params) }.isSuccess
            if (!added) {
                showing = false
                return@runOnMain
            }

            overlayView = view
            isHiding = false
            showing = true

            currentAnimator = ObjectAnimator.ofFloat(view, View.ALPHA, 0f, targetAlpha).apply {
                duration = FADE_IN_DURATION_MS
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (currentAnimator === animation) {
                            currentAnimator = null
                        }
                    }
                })
                start()
            }
        }
    }

    fun hide(context: Context) {
        val appContext = context.applicationContext
        runOnMain {
            val view = overlayView ?: run {
                showing = false
                isHiding = false
                return@runOnMain
            }
            if (isHiding) return@runOnMain

            cancelAnimator()
            isHiding = true
            showing = false

            val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            val startAlpha = view.alpha
            if (startAlpha <= 0f || !view.isAttachedToWindow) {
                removeViewSafely(windowManager, view)
                return@runOnMain
            }

            var cancelled = false
            currentAnimator = ObjectAnimator.ofFloat(view, View.ALPHA, startAlpha, 0f).apply {
                duration = FADE_OUT_DURATION_MS
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationCancel(animation: Animator) {
                        cancelled = true
                    }

                    override fun onAnimationEnd(animation: Animator) {
                        if (currentAnimator === animation) {
                            currentAnimator = null
                        }
                        if (!cancelled) {
                            removeViewSafely(windowManager, view)
                        }
                    }
                })
                start()
            }
        }
    }

    fun isShowing(): Boolean = showing

    private fun alphaForLevel(level: Int): Float = when {
        level <= 0 -> 0.22f
        level == 1 -> 0.38f
        else -> 0.55f
    }

    private fun cancelAnimator() {
        currentAnimator?.cancel()
        currentAnimator = null
    }

    private fun removeViewSafely(windowManager: WindowManager?, view: View) {
        if (windowManager != null) {
            runCatching { windowManager.removeViewImmediate(view) }
        }
        if (overlayView === view) {
            overlayView = null
        }
        isHiding = false
        showing = false
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
