package com.pokerlanka.mixtube.player

import android.content.Context
import android.graphics.Outline
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.pokerlanka.mixtube.R

@UnstableApi
internal class PopupPlayerWindow(
    private val context: Context,
    private val onClose: () -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var container: FrameLayout? = null
    private var playerView: PlayerView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    @RequiresApi(Build.VERSION_CODES.M)
    fun show(player: Player): Boolean {
        if (container != null) return true

        val density = context.resources.displayMetrics.density
        val screenWidth = context.resources.displayMetrics.widthPixels
        val screenHeight = context.resources.displayMetrics.heightPixels
        val (width, height) = popupSize(screenWidth, screenHeight, density, PictureInPictureHelper.currentVideoAspectRatio)
        val params =
            WindowManager
                .LayoutParams(
                    width,
                    height,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    } else {
                        @Suppress("DEPRECATION")
                        WindowManager.LayoutParams.TYPE_PHONE
                    },
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = (screenWidth - width) / 2
                    y = (72 * density).toInt()
                }

        val cornerRadius = CORNER_RADIUS_DP * density
        val root =
            FrameLayout(context).apply {
                outlineProvider =
                    object : ViewOutlineProvider() {
                        override fun getOutline(
                            view: View,
                            outline: Outline,
                        ) = outline.setRoundRect(0, 0, view.width, view.height, cornerRadius)
                    }
                clipToOutline = true
            }
        val video =
            PlayerView(context).apply {
                this.player = player
                useController = true
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                setKeepContentOnPlayerReset(true)
            }
        root.addView(
            video,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        val closeButton =
            ImageButton(context).apply {
                setImageResource(R.drawable.ic_popup_close)
                background = null
                val inset = (CLOSE_INSET_DP * density).toInt()
                setPadding(inset, inset, inset, inset)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = context.getString(R.string.close_popup_player)
                setOnClickListener { onClose() }
            }
        root.addView(
            closeButton,
            FrameLayout.LayoutParams(
                (48 * density).toInt(),
                (48 * density).toInt(),
                Gravity.TOP or Gravity.END,
            ),
        )

        val dragHandle = View(context)
        root.addView(
            dragHandle,
            FrameLayout
                .LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (40 * density).toInt(),
                ).apply { marginEnd = (48 * density).toInt() },
        )
        attachDragHandling(dragHandle, params)

        return runCatching {
            windowManager.addView(root, params)
            container = root
            playerView = video
            layoutParams = params
            PictureInPictureHelper.setPopupActive(true)
            true
        }.getOrElse {
            video.player = null
            false
        }
    }

    fun dismiss() {
        val view = container ?: return
        playerView?.player = null
        runCatching { windowManager.removeView(view) }
        container = null
        playerView = null
        layoutParams = null
        PictureInPictureHelper.setPopupActive(false)
    }

    private fun attachDragHandling(
        handle: View,
        params: WindowManager.LayoutParams,
    ) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val metrics = context.resources.displayMetrics
                    params.x = (startX + (event.rawX - touchX).toInt()).coerceIn(0, (metrics.widthPixels - params.width).coerceAtLeast(0))
                    params.y = (startY + (event.rawY - touchY).toInt()).coerceIn(0, (metrics.heightPixels - params.height).coerceAtLeast(0))
                    container?.let { runCatching { windowManager.updateViewLayout(it, params) } }
                    true
                }

                else -> {
                    false
                }
            }
        }
    }
}

/** Matches the player sheet's large corner, so the popup reads as the same video. */
private const val CORNER_RADIUS_DP = 16f

/** Keeps the close button's round scrim clear of the popup's rounded corner. */
private const val CLOSE_INSET_DP = 8f

private const val POPUP_WIDTH_FRACTION = 0.72f
private const val POPUP_MIN_WIDTH_DP = 240
private const val POPUP_MAX_WIDTH_DP = 420
private const val POPUP_MAX_HEIGHT_FRACTION = 0.5f

/**
 * The popup's size for a video of [aspectRatio] (width / height): about three quarters of the
 * screen wide, but never taller than half the screen, so a portrait video stays a small window.
 */
internal fun popupSize(
    screenWidth: Int,
    screenHeight: Int,
    density: Float,
    aspectRatio: Float,
): Pair<Int, Int> {
    val ratio = sanitizePipAspectRatio(aspectRatio)
    var width =
        (screenWidth * POPUP_WIDTH_FRACTION).toInt().coerceIn(
            (POPUP_MIN_WIDTH_DP * density).toInt(),
            (POPUP_MAX_WIDTH_DP * density).toInt(),
        )
    var height = (width / ratio).toInt()
    val maxHeight = (screenHeight * POPUP_MAX_HEIGHT_FRACTION).toInt()
    if (height > maxHeight) {
        height = maxHeight
        width = (height * ratio).toInt()
    }
    return width to height
}
