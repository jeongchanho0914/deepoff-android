package pony.tothemoon.feature.timer.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 화면 정중앙 Apple iOS 26 Liquid Glass 차단 팝업.
 * - '차단됨' 배지 제거, 높은 가독성의 순백 타이포그래피
 * - 자동 닫힘 없이 사용자가 '확인' 버튼을 누를 때만 닫힘
 * - Android 12+ 실시간 WindowManager 배경 블러(FLAG_BLUR_BEHIND) + 딤 처리
 */
object FloatingBlockOverlay {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null

    private val quotes = listOf(
        "지금의 유혹을 이기면 내일이 달라집니다.",
        "잠깐의 딴짓이 집중의 흐름을 끊습니다.",
        "목표에 더 가까운 선택을 하세요.",
        "지금의 1시간이 내일의 격차를 만듭니다.",
    )

    fun show(context: Context, title: String, reason: String) {
        if (!Settings.canDrawOverlays(context)) return
        val appContext = context.applicationContext
        val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return

        mainHandler.post {
            dismissInternal(wm)

            val density = appContext.resources.displayMetrics.density
            fun dp(v: Int): Int = (v * density).toInt()

            val container = LinearLayout(appContext).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(26), dp(28), dp(26), dp(22))
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(
                        Color.argb(218, 22, 25, 34),
                        Color.argb(212, 12, 14, 20),
                        Color.argb(218, 18, 22, 32),
                    ),
                ).apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(28).toFloat()
                    setStroke(dp(1) + 1, Color.argb(145, 255, 255, 255))
                }
                elevation = dp(28).toFloat()
            }

            val titleView = TextView(appContext).apply {
                text = if (title.isBlank()) "접근이 차단되었습니다." else title
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                paint.isFakeBoldText = true
                setPadding(0, 0, 0, dp(10))
            }

            val reasonView = TextView(appContext).apply {
                text = reason
                gravity = Gravity.CENTER
                setTextColor(Color.argb(245, 244, 246, 250))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                setLineSpacing(dp(3).toFloat(), 1f)
                setPadding(0, 0, 0, dp(10))
            }

            val quoteView = TextView(appContext).apply {
                text = quotes.random()
                gravity = Gravity.CENTER
                setTextColor(Color.argb(200, 195, 203, 218))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(0, 0, 0, dp(20))
            }

            val confirmBtn = TextView(appContext).apply {
                text = "확인"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                paint.isFakeBoldText = true
                setPadding(dp(24), dp(13), dp(24), dp(13))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(999).toFloat()
                    setColor(Color.rgb(255, 122, 0))
                }
                setOnClickListener { dismissInternal(wm) }
            }

            val btnParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )

            container.addView(titleView)
            container.addView(reasonView)
            container.addView(quoteView)
            container.addView(confirmBtn, btnParams)

            var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            }

            val params = WindowManager.LayoutParams(
                (appContext.resources.displayMetrics.widthPixels * 0.85f).toInt(),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.CENTER
                dimAmount = 0.52f
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    blurBehindRadius = dp(28)
                }
            }

            runCatching {
                wm.addView(container, params)
                currentView = container
            }
        }
    }

    private fun dismissInternal(wm: WindowManager) {
        currentView?.let { v ->
            runCatching { wm.removeViewImmediate(v) }
        }
        currentView = null
    }
}
