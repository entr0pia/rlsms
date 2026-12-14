/*
 * Copyright (C) 2017 Moez Bhatti <moez.bhatti@gmail.com>
 *
 * This file is part of QKSMS.
 *
 * QKSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QKSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QKSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.moez.QKSMS.common.base

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.moez.QKSMS.common.util.extensions.setVisible
import io.reactivex.subjects.BehaviorSubject
import io.reactivex.subjects.Subject
import io.realm.OrderedCollectionChangeSet
import io.realm.OrderedRealmCollection
import io.realm.OrderedRealmCollectionChangeListener
import io.realm.RealmList
import io.realm.RealmModel
import io.realm.RealmResults
import timber.log.Timber

abstract class QkRealmAdapter<T : RealmModel> : RecyclerView.Adapter<QkViewHolder>() {

    private var adapterData: OrderedRealmCollection<T>? = null
    private var attachedToRecyclerView = false

    private val resultsListener = OrderedRealmCollectionChangeListener<RealmResults<T>> { _, changeSet ->
        onCollectionChanged(changeSet)
    }

    private val listListener = OrderedRealmCollectionChangeListener<RealmList<T>> { _, changeSet ->
        onCollectionChanged(changeSet)
    }

    /**
     * This view can be set, and the adapter will automatically control the visibility of this view
     * based on the data
     */
    var emptyView: View? = null
        set(value) {
            if (field === value) return

            field = value
            value?.setVisible(adapterData?.isLoaded == true && adapterData?.isEmpty() == true)
        }

    private val emptyListener: (OrderedRealmCollection<T>) -> Unit = { data ->
        emptyView?.setVisible(data.isLoaded && data.isEmpty())
    }

    val selectionChanges: Subject<List<Long>> = BehaviorSubject.create()

    private var selection = listOf<Long>()

    /**
     * Toggles the selected state for a particular view
     *
     * If we are currently in selection mode (we have an active selection), then the state will
     * toggle. If we are not in selection mode, then we will only toggle if [force]
     */
    protected fun toggleSelection(id: Long, force: Boolean = true): Boolean {
        if (!force && selection.isEmpty()) return false

        selection = when (selection.contains(id)) {
            true -> selection - id
            false -> selection + id
        }

        selectionChanges.onNext(selection)
        return true
    }

    protected fun isSelected(id: Long): Boolean {
        return selection.contains(id)
    }

    fun clearSelection() {
        selection = listOf()
        selectionChanges.onNext(selection)
        notifyDataSetChanged()
    }

    fun getData(): OrderedRealmCollection<T>? = adapterData

    override fun getItemCount(): Int {
        return if (isDataValid()) adapterData?.size ?: 0 else 0
    }

    open fun getItem(index: Int): T? {
        if (index < 0) {
            Timber.w("Only indexes >= 0 are allowed. Input was: $index")
            return null
        }

        val current = adapterData
        return if (current != null && current.isValid && index < current.size) current[index] else null
    }

    open fun updateData(data: OrderedRealmCollection<T>?) {
        if (adapterData === data) return

        if (attachedToRecyclerView) {
            removeListener(adapterData)
        }
        adapterData = data
        if (attachedToRecyclerView) {
            addListener(adapterData)
        }

        data?.run(emptyListener)
        notifyDataSetChanged()
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        attachedToRecyclerView = true
        addListener(adapterData)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        attachedToRecyclerView = false
        removeListener(adapterData)
    }

    private fun isDataValid(): Boolean = adapterData?.isValid == true

    private fun onCollectionChanged(changeSet: OrderedCollectionChangeSet) {
        if (changeSet.state == OrderedCollectionChangeSet.State.INITIAL) {
            notifyDataSetChanged()
            return
        }
        for (range in changeSet.deletionRanges) {
            notifyItemRangeRemoved(range.startIndex, range.length)
        }
        for (range in changeSet.insertionRanges) {
            notifyItemRangeInserted(range.startIndex, range.length)
        }
        for (range in changeSet.changeRanges) {
            notifyItemRangeChanged(range.startIndex, range.length)
        }
    }

    private fun addListener(data: OrderedRealmCollection<T>?) {
        if (data?.isValid != true) return
        when (data) {
            is RealmResults<T> -> {
                data.addChangeListener(emptyListener)
                data.addChangeListener(resultsListener)
            }
            is RealmList<T> -> {
                data.addChangeListener(emptyListener)
                data.addChangeListener(listListener)
            }
        }
    }

    private fun removeListener(data: OrderedRealmCollection<T>?) {
        if (data?.isValid != true) return
        when (data) {
            is RealmResults<T> -> {
                data.removeChangeListener(emptyListener)
                data.removeChangeListener(resultsListener)
            }
            is RealmList<T> -> {
                data.removeChangeListener(emptyListener)
                data.removeChangeListener(listListener)
            }
        }
    }

}