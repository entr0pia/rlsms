package com.moez.QKSMS.feature.blocking

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.viewpager.widget.PagerAdapter
import com.moez.QKSMS.R

class BlockingPagerAdapter(
    private val context: Context,
    private val pages: List<View>
) : PagerAdapter() {

    private val titles = listOf(
        R.string.blocking_tab_blocked,
        R.string.blocking_tab_blacklist,
        R.string.blocking_tab_whitelist
    )

    override fun getCount(): Int = pages.size

    override fun instantiateItem(container: ViewGroup, position: Int): Any {
        val view = pages[position]
        if (view.parent == null) {
            container.addView(view)
        }
        return view
    }

    override fun destroyItem(container: ViewGroup, position: Int, `object`: Any) {
        container.removeView(`object` as View)
    }

    override fun isViewFromObject(view: View, `object`: Any): Boolean = view === `object`

    override fun getPageTitle(position: Int): CharSequence = context.getString(titles[position])

}
