package com.moez.QKSMS.repository

import com.moez.QKSMS.blocking.FilterRuleDeduplicator
import com.moez.QKSMS.extensions.anyOf
import com.moez.QKSMS.extensions.asObservable
import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterMode
import com.moez.QKSMS.model.FilterRule
import com.moez.QKSMS.util.PhoneNumberUtils
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import io.realm.Realm
import io.realm.Sort
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FilterRuleRepositoryImpl @Inject constructor(
    private val phoneNumberUtils: PhoneNumberUtils
) : FilterRuleRepository {

    // 规则变更时自增，供 SmsFilterEngine 在下一次判定时重建编译缓存
    private val rulesVersion = AtomicLong(0L)

    override fun observeRules(action: FilterAction?): Observable<List<FilterRule>> {
        return Observable.defer {
            val realm = Realm.getDefaultInstance()
            var query = realm.where(FilterRule::class.java)
            if (action != null) {
                query = query.equalTo("action", action.value)
            }

            query.sort("createdAt", Sort.DESCENDING)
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

    override fun getAllRulesSnapshot(): List<FilterRule> {
        return Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.copyFromRealm(
                realm.where(FilterRule::class.java)
                    .sort("createdAt", Sort.DESCENDING)
                    .findAll()
            )
        }
    }

    override fun getEnabledRulesSnapshot(): List<FilterRule> {
        return Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.copyFromRealm(
                realm.where(FilterRule::class.java)
                    .equalTo("enabled", true)
                    .sort("createdAt", Sort.DESCENDING)
                    .findAll()
            )
        }
    }

    override fun getRulesVersion(): Long = rulesVersion.get()

    override fun getRule(id: Long): FilterRule? {
        return Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.where(FilterRule::class.java)
                .equalTo("id", id)
                .findFirst()
                ?.let(realm::copyFromRealm)
        }
    }

    override fun saveRule(rule: FilterRule): FilterRule {
        require(rule.isValidRule()) { "规则必须至少包含一个有效的发送者或正文条件" }

        lateinit var saved: FilterRule
        Realm.getDefaultInstance().use { realm ->
            realm.executeTransaction {
                val id = if (rule.id <= 0L) {
                    (realm.where(FilterRule::class.java).max("id")?.toLong() ?: 0L) + 1L
                } else {
                    rule.id
                }
                val existingCreatedAt = if (rule.id > 0L && rule.createdAt <= 0L) {
                    realm.where(FilterRule::class.java)
                        .equalTo("id", rule.id)
                        .findFirst()
                        ?.createdAt ?: 0L
                } else {
                    rule.createdAt
                }
                val createdAt = if (existingCreatedAt > 0L) existingCreatedAt else System.currentTimeMillis()
                val normalized = FilterRuleDeduplicator.normalizeRule(rule, id = id, createdAt = createdAt)
                realm.insertOrUpdate(normalized)
                saved = normalized
            }
        }

        notifyRulesChanged()
        return saved.copy()
    }

    override fun saveRules(rules: List<FilterRule>): List<FilterRule> {
        val validRules = rules.filter { it.isValidRule() }
        if (validRules.isEmpty()) return emptyList()

        var saved: List<FilterRule> = emptyList()
        Realm.getDefaultInstance().use { realm ->
            realm.executeTransaction {
                var nextId = (realm.where(FilterRule::class.java).max("id")?.toLong() ?: 0L) + 1L
                val baseTime = System.currentTimeMillis()
                val normalized = validRules.mapIndexed { index, rule ->
                    val id = if (rule.id <= 0L) nextId++ else rule.id
                    val createdAt = if (rule.createdAt > 0L) rule.createdAt else baseTime - index
                    FilterRuleDeduplicator.normalizeRule(rule, id = id, createdAt = createdAt)
                }
                realm.insertOrUpdate(normalized)
                saved = normalized
            }
        }

        notifyRulesChanged()
        return saved.map { it.copy() }
    }

    override fun setRuleEnabled(id: Long, enabled: Boolean) {
        var changed = false
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.executeTransaction {
                val managed = realm.where(FilterRule::class.java)
                    .equalTo("id", id)
                    .findFirst()
                if (managed != null && managed.enabled != enabled) {
                    managed.enabled = enabled
                    changed = true
                }
            }
        }
        if (changed) {
            notifyRulesChanged()
        }
    }

    override fun deleteRules(vararg ids: Long) {
        if (ids.isEmpty()) return

        var deleted = 0
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.executeTransaction {
                val results = realm.where(FilterRule::class.java)
                    .anyOf("id", ids)
                    .findAll()
                deleted = results.size
                results.deleteAllFromRealm()
            }
        }
        if (deleted > 0) {
            notifyRulesChanged()
        }
    }

    override fun replaceAllRules(rules: List<FilterRule>): List<FilterRule> {
        val planned = FilterRuleDeduplicator.planReplace(
            incoming = rules,
            baseTime = System.currentTimeMillis()
        )

        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.executeTransaction {
                realm.delete(FilterRule::class.java)
                if (planned.isNotEmpty()) {
                    realm.insertOrUpdate(planned)
                }
            }
        }

        notifyRulesChanged()
        return planned.map { it.copy() }
    }

    override fun mergeRules(rules: List<FilterRule>): FilterRuleRepository.MergeResult {
        lateinit var plan: FilterRuleDeduplicator.MergePlan
        Realm.getDefaultInstance().use { realm ->
            realm.executeTransaction {
                val existing = realm.copyFromRealm(
                    realm.where(FilterRule::class.java).findAll()
                )
                val nextIdStart = (realm.where(FilterRule::class.java).max("id")?.toLong() ?: 0L) + 1L
                val mergePlan = FilterRuleDeduplicator.planMerge(
                    existing = existing,
                    incoming = rules,
                    nextIdStart = nextIdStart,
                    baseTime = System.currentTimeMillis()
                )
                if (mergePlan.rulesToInsert.isNotEmpty()) {
                    realm.insertOrUpdate(mergePlan.rulesToInsert)
                }
                plan = mergePlan
            }
        }

        if (plan.rulesToInsert.isNotEmpty()) {
            notifyRulesChanged()
        }

        return FilterRuleRepository.MergeResult(
            importedCount = plan.importedCount,
            skippedCount = plan.skippedCount,
            totalCount = plan.totalCount
        )
    }

    override fun blockSender(address: String): FilterRule {
        val trimmed = address.trim()
        require(trimmed.isNotEmpty()) { "发送者地址不能为空" }

        var createdNew = false
        lateinit var result: FilterRule
        Realm.getDefaultInstance().use { realm ->
            realm.executeTransaction {
                val existing = realm.where(FilterRule::class.java)
                    .equalTo("action", FilterAction.BLOCK.value)
                    .equalTo("enabled", true)
                    .equalTo("senderMode", FilterMode.EQUALS.value)
                    .findAll()
                    .firstOrNull { rule ->
                        val pattern = rule.senderPattern
                        !rule.hasBodyCondition() && !pattern.isNullOrEmpty() && comparePhoneNumbers(pattern, trimmed)
                    }

                if (existing != null) {
                    result = realm.copyFromRealm(existing)
                } else {
                    val nextId = (realm.where(FilterRule::class.java).max("id")?.toLong() ?: 0L) + 1L
                    val rule = FilterRule(
                        id = nextId,
                        action = FilterAction.BLOCK.value,
                        enabled = true,
                        senderMode = FilterMode.EQUALS.value,
                        senderPattern = trimmed,
                        senderCaseSensitive = false,
                        bodyMode = null,
                        bodyPattern = null,
                        bodyCaseSensitive = false,
                        createdAt = System.currentTimeMillis()
                    )
                    realm.insertOrUpdate(rule)
                    createdNew = true
                    result = rule
                }
            }
        }

        if (createdNew) {
            notifyRulesChanged()
        }
        return result.copy()
    }

    override fun comparePhoneNumbers(first: String, second: String): Boolean {
        return phoneNumberUtils.compare(first, second)
    }

    private fun notifyRulesChanged() {
        rulesVersion.incrementAndGet()
    }
}
