package com.au.module_android.crash

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.text.Html
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.au.module_android.R
import com.au.module_android.crash.UncaughtExceptionHandlerObj.killAndRestart
import com.au.module_android.log.FileLog
import com.au.module_android.utils.dp
import com.au.module_android.utilsandroid.StatusBarUtils

/** 展示调试版的崩溃详情，支持复制报告和重启应用。 */
class CrashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d("", "Crash Activity create")

        val errorInfo = Html.fromHtml(
            intent.getStringExtra(UncaughtExceptionHandlerObj.KEY_INFO)
        )
        val version = intent.getStringExtra(UncaughtExceptionHandlerObj.KEY_VERSION)
        val threadInfo = intent.getStringExtra(UncaughtExceptionHandlerObj.KEY_THREAD_INFO)
        val details = "$threadInfo\n$errorInfo"
        val crashText = "$version\n$details"
        FileLog.write(crashText)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = 16.dp
            setPadding(padding, StatusBarUtils.getStatusBarHeight() + padding, padding, padding)
        }
        root.addView(TextView(this).apply {
            setText(R.string.crash_activity_title)
            textSize = 20f
        })
        root.addView(TextView(this).apply {
            text = getString(R.string.crash_activity_version, version)
            textSize = 14f
        })

        val scroll = ScrollView(this)
        scroll.addView(TextView(this).apply {
            text = details
            textSize = 14f
            setPadding(0, 12.dp, 0, 12.dp)
        })
        root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val actions = LinearLayout(this).apply { gravity = Gravity.END }
        actions.addView(Button(this).apply {
            setText(R.string.crash_activity_restart)
            setOnClickListener { killAndRestart(this@CrashActivity) }
        })
        actions.addView(Button(this).apply {
            setText(R.string.crash_activity_copy)
            setOnClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("crash-info", crashText))
                Toast.makeText(this@CrashActivity, R.string.crash_activity_copied, Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(actions)
        setContentView(root)
    }
}
