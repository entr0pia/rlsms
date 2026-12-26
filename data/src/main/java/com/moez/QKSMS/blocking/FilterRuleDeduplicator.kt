package com.moez.QKSMS.blocking

import com.moez.QKSMS.model.FilterRule

/**
 * 纯 Kotlin 规则去重与合并/覆盖规划器，供 Repository 与 JVM 单元测试复用。
 */
internal object FilterRuleDeduplicator {

    data class RuleKey(
        val action: Int,
        val senderMode: Int?,
        val senderPattern: String?,
        val senderCaseSensitive: Boolean,
        val bodyMode: Int?,
        val bodyPattern: String?,
        val bodyCaseSensitive: Boolean
    ) {
        companion object {
            fun from(rule: FilterRule): RuleKey {
                val hasSender = rule.hasSenderCondition()
                val hasBody = rule.hasBodyCondition()
                return RuleKey(
                    action = rule.action,
                    senderMode = if (hasSender) rule.senderMode else null,
                    senderPattern = if (hasSender) rule.senderPattern else null,
                    senderCaseSensitive = if (hasSender) rule.senderCaseSensitive else false,
                    bodyMode = if (hasBody) rule.bodyMode else null,
                    bodyPattern = if (hasBody) rule.bodyPattern else null,
                    bodyCaseSensitive = if (hasBody) rule.bodyCaseSensitive else false
                )
            }
        }
    }

    data class MergePlan(
        val rulesToInsert: List<FilterRule>,
        val importedCount: Int,
        val skippedCount: Int,
        val totalCount: Int
    )

    fun normalizeRule(rule: FilterRule, id: Long, createdAt: Long): FilterRule {
        val hasSender = rule.hasSenderCondition()
        val hasBody = rule.hasBodyCondition()
        return FilterRule(
            id = id,
            action = rule.getActionEnum().value,
            enabled = rule.enabled,
            senderMode = if (hasSender) rule.senderMode else null,
            senderPattern = if (hasSender) rule.senderPattern else null,
            senderCaseSensitive = if (hasSender) rule.senderCaseSensitive else false,
            bodyMode = if (hasBody) rule.bodyMode else null,
            bodyPattern = if (hasBody) rule.bodyPattern else null,
            bodyCaseSensitive = if (hasBody) rule.bodyCaseSensitive else false,
            createdAt = createdAt
        )
    }

    fun planMerge(
        existing: List<FilterRule>,
        incoming: List<FilterRule>,
        nextIdStart: Long,
        baseTime: Long
    ): MergePlan {
        val seenKeys = HashSet<RuleKey>(existing.size + incoming.size)
        existing.forEach { seenKeys.add(RuleKey.from(it)) }

        val validIncoming = incoming.filter { it.isValidRule() }
        val toInsert = ArrayList<FilterRule>(validIncoming.size)
        var skipped = incoming.size - validIncoming.size
        var nextId = nextIdStart

        validIncoming.forEachIndexed { index, rule ->
            val key = RuleKey.from(rule)
            if (seenKeys.add(key)) {
                val timestamp = if (rule.createdAt > 0L) rule.createdAt else baseTime - index
                toInsert.add(normalizeRule(rule, id = nextId++, createdAt = timestamp))
            } else {
                skipped++
            }
        }

        return MergePlan(
            rulesToInsert = toInsert,
            importedCount = toInsert.size,
            skippedCount = skipped,
            totalCount = existing.size + toInsert.size
        )
    }

    fun planReplace(
        incoming: List<FilterRule>,
        baseTime: Long
    ): List<FilterRule> {
        val validIncoming = incoming.filter { it.isValidRule() }
        val seenKeys = HashSet<RuleKey>(validIncoming.size)
        val deduped = validIncoming.filter { seenKeys.add(RuleKey.from(it)) }

        return deduped.mapIndexed { index, rule ->
            normalizeRule(
                rule = rule,
                id = (index + 1).toLong(),
                createdAt = baseTime + (deduped.size - index)
            )
        }
    }
}
