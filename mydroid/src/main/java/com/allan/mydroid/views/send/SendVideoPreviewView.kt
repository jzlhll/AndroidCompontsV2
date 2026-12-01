package com.allan.mydroid.views.send

import android.app.Activity
import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.allan.mydroid.R
import com.allan.mydroid.beansinner.ShareInBean
import com.allan.mydroid.databinding.ViewSendMediaPreviewBinding
import com.au.module_android.Globals
import com.au.module_android.click.onClick
import com.au.module_android.log.logEx
import com.au.module_androidui.widget.AbsFullScreenPreviewView

/** 发送列表的全屏视频预览，播放和关闭按钮随 Media3 控制层一起显隐。 */
@androidx.annotation.OptIn(UnstableApi::class)
class SendVideoPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : AbsFullScreenPreviewView(context, attrs, defStyleAttr) {
    private val videoView = ViewSendMediaPreviewBinding.inflate(LayoutInflater.from(context), this, true).root
    private val closeBtn = videoView.findViewById<View>(R.id.videoCloseBtn)

    init {
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            (closeBtn.parent as View).updatePadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
    }

    fun show(activity: Activity, bean: ShareInBean) {
        if (!attachToContent(activity)) return
        showPreview(activity)
        ViewCompat.requestApplyInsets(this)
        closeBtn.onClick { hide(activity) }
        videoView.setCustomErrorMessage(null)
        val player = ExoPlayer.Builder(context).build()
        videoView.player = player
        player.setAudioAttributes(AudioAttributes.DEFAULT, true)
        player.setHandleAudioBecomingNoisy(true)
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                logEx(throwable = error) { "Preview video playback failed" }
                videoView.setCustomErrorMessage(Globals.app.getString(R.string.preview_video_error))
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                videoView.keepScreenOn = isPlaying
            }
        })
        player.setMediaItem(MediaItem.fromUri(bean.uri))
        player.playWhenReady = true
        player.prepare()
        videoView.showController()
        closeBtn.requestFocus()
    }

    override fun onHide() {
        closeBtn.setOnClickListener(null)
        val player = videoView.player
        videoView.player = null
        player?.release()
        videoView.keepScreenOn = false
    }
}
