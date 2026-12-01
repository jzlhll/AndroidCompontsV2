package com.au.module_androidui.selectlist

import com.au.module_androidui.R
import com.google.android.material.appbar.MaterialToolbar
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.postDelayed
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.Lifecycle
import androidx.viewbinding.ViewBinding
import com.au.module_androidui.ui.views.ViewFragment

/**
 * 选择一项。
 */
abstract class SimpleListFragment<B: SimpleItem> : ViewFragment() {

    private lateinit var host:LinearLayout

    /**
     * 标题
     */
    abstract val title:String

    /**
     * 实现：写上所有显示的items
     */
    abstract val items:List<B>

    /**
     * 每一行的高度
     */
    open fun itemHeight():Int = LinearLayout.LayoutParams.WRAP_CONTENT

    /**
     * 每一行的top边距
     */
    open fun itemTopMargin():Int = 0

    override fun onUiCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.select_list_page, container, false).also { page ->
            page.findViewById<MaterialToolbar>(R.id.listToolbar).apply {
                title = this@SimpleListFragment.title
                setNavigationOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
            }
            host = page.findViewById(R.id.listItems)
            val itemTopMargin = itemTopMargin()
            val context = inflater.context

            val items = this.items
            if (items.isNotEmpty()) {
                postBatch(context, itemTopMargin, 0)
            }
        }
    }

    val batchSize = 20
    fun postBatch(context:Context, itemTopMargin:Int, startIndex:Int) {
        host.postDelayed(100) {
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@postDelayed
            val endIndex = minOf(startIndex + batchSize, items.size)
            for (i in startIndex until endIndex) {
                val v = createItem(context, items[i])
                host.addView(
                    v,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, itemHeight()).also {
                        it.topMargin = itemTopMargin
                    }
                )
            }

            if (endIndex < items.size) {
                postBatch(context, itemTopMargin, endIndex)
            }
        }
    }

    private fun createItem(context: Context, value: B): View {
        val vb = createItemView(context, value)
        vb.root.tag = value
        bindItemView(vb, value)
        return vb.root
    }

    abstract fun createItemView(context: Context, value: B) : ViewBinding
    abstract fun bindItemView(vb: ViewBinding, item:B)
}