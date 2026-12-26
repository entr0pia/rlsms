package com.moez.QKSMS.repository

import com.moez.QKSMS.common.util.extensions.now
import com.moez.QKSMS.extensions.anyOf
import com.moez.QKSMS.extensions.asObservable
import com.moez.QKSMS.model.BlockedMessage
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import io.realm.Realm
import io.realm.Sort
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BlockedMessageRepositoryImpl @Inject constructor() : BlockedMessageRepository {

    override fun observeBlockedMessages(): Observable<List<BlockedMessage>> {
        return Observable.defer {
            val realm = Realm.getDefaultInstance()
            realm.where(BlockedMessage::class.java)
                .sort("date", Sort.DESCENDING)
                .findAllAsync()
                .asObservable()
                .filter { it.isLoaded && it.isValid }
                .map { realm.copyFromRealm(it) }
                .doFinally { if (!realm.isClosed) realm.close() }
        }
            .subscribeOn(AndroidSchedulers.mainThread())
            .unsubscribeOn(AndroidSchedulers.mainThread())
            .observeOn(Schedulers.io())
    }

    override fun getBlockedMessage(id: Long): BlockedMessage? {
        return Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.where(BlockedMessage::class.java)
                .equalTo("id", id)
                .findFirst()
                ?.let(realm::copyFromRealm)
        }
    }

    override fun getBlockedMessagesSnapshot(): List<BlockedMessage> {
        return Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.copyFromRealm(
                realm.where(BlockedMessage::class.java)
                    .sort("date", Sort.DESCENDING)
                    .findAll()
            )
        }
    }

    override fun insertBlockedMessage(
        subId: Int,
        address: String,
        body: String,
        date: Long,
        matchedRuleId: Long?,
        matchedRuleSummary: String?
    ): BlockedMessage {
        lateinit var saved: BlockedMessage
        Realm.getDefaultInstance().use { realm ->
            realm.executeTransaction {
                val nextId = (realm.where(BlockedMessage::class.java).max("id")?.toLong() ?: 0L) + 1L
                val message = BlockedMessage(
                    id = nextId,
                    subId = subId,
                    address = address,
                    body = body,
                    date = date,
                    seen = false,
                    matchedRuleId = matchedRuleId,
                    matchedRuleSummary = matchedRuleSummary
                )
                realm.insertOrUpdate(message)
                saved = message
            }
        }
        return saved.copy()
    }

    override fun markSeen(vararg ids: Long) {
        if (ids.isEmpty()) return
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.executeTransaction {
                realm.where(BlockedMessage::class.java)
                    .anyOf("id", ids)
                    .equalTo("seen", false)
                    .findAll()
                    .forEach { it.seen = true }
            }
        }
    }

    override fun markAllSeen() {
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.executeTransaction {
                realm.where(BlockedMessage::class.java)
                    .equalTo("seen", false)
                    .findAll()
                    .forEach { it.seen = true }
            }
        }
    }

    override fun deleteBlockedMessages(vararg ids: Long) {
        if (ids.isEmpty()) return
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.executeTransaction {
                realm.where(BlockedMessage::class.java)
                    .anyOf("id", ids)
                    .findAll()
                    .deleteAllFromRealm()
            }
        }
    }

    override fun clearAll() {
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.executeTransaction {
                realm.delete(BlockedMessage::class.java)
            }
        }
    }

    override fun getOldBlockedMessageCount(maxAgeDays: Int): Int {
        if (maxAgeDays <= 0) return 0
        val cutoff = now() - TimeUnit.DAYS.toMillis(maxAgeDays.toLong())
        return Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.where(BlockedMessage::class.java)
                .lessThan("date", cutoff)
                .count()
                .toInt()
        }
    }

    override fun deleteOldBlockedMessages(maxAgeDays: Int): List<Long> {
        if (maxAgeDays <= 0) return emptyList()
        val cutoff = now() - TimeUnit.DAYS.toMillis(maxAgeDays.toLong())
        var deletedIds: List<Long> = emptyList()
        Realm.getDefaultInstance().use { realm ->
            realm.executeTransaction {
                val oldMessages = realm.where(BlockedMessage::class.java)
                    .lessThan("date", cutoff)
                    .findAll()
                deletedIds = oldMessages.map { it.id }
                if (deletedIds.isNotEmpty()) {
                    oldMessages.deleteAllFromRealm()
                }
            }
        }
        return deletedIds
    }
}
