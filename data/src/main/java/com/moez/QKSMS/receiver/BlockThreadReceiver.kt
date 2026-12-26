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
package com.moez.QKSMS.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.moez.QKSMS.interactor.MarkRead
import com.moez.QKSMS.repository.ConversationRepository
import com.moez.QKSMS.repository.FilterRuleRepository
import dagger.android.AndroidInjection
import io.reactivex.Completable
import io.reactivex.schedulers.Schedulers
import javax.inject.Inject

class BlockThreadReceiver : BroadcastReceiver() {

    @Inject lateinit var conversationRepo: ConversationRepository
    @Inject lateinit var filterRuleRepo: FilterRuleRepository
    @Inject lateinit var markRead: MarkRead

    override fun onReceive(context: Context, intent: Intent) {
        AndroidInjection.inject(this, context)

        val pendingResult = goAsync()
        val threadId = intent.getLongExtra("threadId", 0)

        Completable.fromCallable {
            val addresses = conversationRepo.getConversation(threadId)
                ?.recipients
                ?.map { it.address }
                ?.filter { it.isNotBlank() }
                .orEmpty()

            addresses.forEach { address ->
                filterRuleRepo.blockSender(address)
            }
        }
            .subscribeOn(Schedulers.io())
            .andThen(markRead.buildObservable(listOf(threadId)))
            .ignoreElements()
            .subscribe(
                { pendingResult.finish() },
                { pendingResult.finish() }
            )
    }

}
