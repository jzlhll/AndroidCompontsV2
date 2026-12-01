package com.au.module_androidui.selectlist

import com.au.module_androidui.R
import com.google.android.material.appbar.MaterialToolbar
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.widget.NestedScrollView
import com.au.module_androidui.ui.views.ViewFragment

/**
 * 选择一项。
 */
abstract class SimpleSelectListFragment<B: SimpleItem> : ViewFragment() {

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
     * 当前的选中的items
     */
    abstract val initCur:B

    private var mCur:B? = null

    /**
     * 每一行的高度
     */
    open fun itemHeight():Int = LinearLayout.LayoutParams.WRAP_CONTENT

    /**
     * 每一行的左右边距
     */
    open fun itemPaddingHorz():Int = 0

    /**
     * 每一行的top边距
     */
    open fun itemTopMargin():Int = 0

    override fun onUiCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.select_list_page, container, false).also { page ->
            page.findViewById<MaterialToolbar>(R.id.listToolbar).apply {
                title = this@SimpleSelectListFragment.title
                setNavigationOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
            }
            host = page.findViewById(R.id.listItems)
            val itemTopMargin = itemTopMargin()
            val itemPaddingHorz = itemPaddingHorz()

            val initCurrent = this.initCur

            mCur = initCurrent

            val context = inflater.context

            val items = this.items
            for (item in items) {
                val v = createItem(context, item, initCurrent)
                host.addView(
                    v,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, itemHeight()).also {
                        it.topMargin = itemTopMargin
                        it.leftMargin = itemPaddingHorz
                        it.rightMargin = itemPaddingHorz
                    }
                )
            }
        }
    }

    private fun createItem(context: Context, value: B, cur: B): View {
        val isCur = value == cur

        val v = createItemView(context)
        v.tag = value
        bindItemView(v, value, isCur)
        return v
    }

    abstract fun createItemView(context: Context) : View
    abstract fun bindItemView(v:View, item:B, isSelect:Boolean)

    /**
     * 对于点击后，立刻finish的Fragment，不需要调用该函数。
     * 而需要改变本界面的选择状态，则需要调用。
     */
    open fun afterSelectItem(itemView:View) {
        val oldCur = mCur
        val newCur = itemView.tag

        if (oldCur == newCur) {
            return
        }

        val children = host.children
        for (child in children) {
            if (child.tag is SimpleItem) {
                if (child.tag == oldCur) {
                    bindItemView(child, oldCur as B, false)
                } else if (child.tag == newCur) {
                    bindItemView(child, newCur as B, true)
                }
            }
        }
    }
}