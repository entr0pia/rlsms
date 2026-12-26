package com.moez.QKSMS.blocking

import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterMode
import com.moez.QKSMS.model.FilterRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterRuleDeduplicatorTest {

    @Test
    fun `planMerge skips duplicates against existing and within incoming batch`() {
        val existing = listOf(
            FilterRule(
                id = 1,
                action = FilterAction.BLOCK.value,
                enabled = false, // 即使停用也应视为同一规则去重
                senderMode = FilterMode.EQUALS.value,
                senderPattern = "1069000",
                senderCaseSensitive = false
            )
        )

        val incoming = listOf(
            // 与已有规则完全相同（仅 enabled 不同），应跳过
            FilterRule(
                action = FilterAction.BLOCK.value,
                enabled = true,
                senderMode = FilterMode.EQUALS.value,
                senderPattern = "1069000",
                senderCaseSensitive = false
            ),
            // 大小写敏感度不同，应视为新规则导入
            FilterRule(
                action = FilterAction.BLOCK.value,
                enabled = true,
                senderMode = FilterMode.EQUALS.value,
                senderPattern = "1069000",
                senderCaseSensitive = true
            ),
            // 新规则 1
            FilterRule(
                action = FilterAction.ALLOW.value,
                enabled = true,
                bodyMode = FilterMode.CONTAINS.value,
                bodyPattern = "验证码",
                bodyCaseSensitive = false
            ),
            // 批次内重复，应跳过
            FilterRule(
                action = FilterAction.ALLOW.value,
                enabled = false,
                bodyMode = FilterMode.CONTAINS.value,
                bodyPattern = "验证码",
                bodyCaseSensitive = false
            ),
            // 无效规则（无条件），应跳过
            FilterRule(
                action = FilterAction.BLOCK.value,
                enabled = true
            )
        )

        val plan = FilterRuleDeduplicator.planMerge(
            existing = existing,
            incoming = incoming,
            nextIdStart = 2L,
            baseTime = 1_700_000_000_000L
        )

        assertEquals(2, plan.importedCount)
        assertEquals(3, plan.skippedCount)
        assertEquals(3, plan.totalCount)
        assertEquals(2, plan.rulesToInsert.size)
        assertEquals(2L, plan.rulesToInsert[0].id)
        assertTrue(plan.rulesToInsert[0].senderCaseSensitive)
        assertEquals(3L, plan.rulesToInsert[1].id)
        assertEquals(FilterAction.ALLOW, plan.rulesToInsert[1].getActionEnum())
        assertEquals("验证码", plan.rulesToInsert[1].bodyPattern)
    }

    @Test
    fun `planMerge treats different action or mode as distinct rules`() {
        val existing = listOf(
            FilterRule(
                id = 1,
                action = FilterAction.BLOCK.value,
                bodyMode = FilterMode.CONTAINS.value,
                bodyPattern = "VIP"
            )
        )
        val incoming = listOf(
            FilterRule(
                action = FilterAction.ALLOW.value,
                bodyMode = FilterMode.CONTAINS.value,
                bodyPattern = "VIP"
            ),
            FilterRule(
                action = FilterAction.BLOCK.value,
                bodyMode = FilterMode.PREFIX.value,
                bodyPattern = "VIP"
            )
        )

        val plan = FilterRuleDeduplicator.planMerge(
            existing = existing,
            incoming = incoming,
            nextIdStart = 2L,
            baseTime = 1_700_000_000_000L
        )

        assertEquals(2, plan.importedCount)
        assertEquals(0, plan.skippedCount)
        assertEquals(3, plan.totalCount)
    }

    @Test
    fun `planReplace deduplicates filters invalid rules and preserves order`() {
        val incoming = listOf(
            FilterRule(action = FilterAction.BLOCK.value), // 无效
            FilterRule(
                action = FilterAction.BLOCK.value,
                enabled = false,
                senderMode = FilterMode.PREFIX.value,
                senderPattern = "1069"
            ),
            FilterRule(
                action = FilterAction.BLOCK.value,
                enabled = true,
                senderMode = FilterMode.PREFIX.value,
                senderPattern = "1069"
            ),
            FilterRule(
                action = FilterAction.ALLOW.value,
                enabled = true,
                bodyMode = FilterMode.CONTAINS.value,
                bodyPattern = "验证码"
            )
        )

        val replaced = FilterRuleDeduplicator.planReplace(
            incoming = incoming,
            baseTime = 1_700_000_000_000L
        )

        assertEquals(2, replaced.size)
        assertEquals(1L, replaced[0].id)
        assertFalse(replaced[0].enabled)
        assertEquals("1069", replaced[0].senderPattern)
        assertEquals(2L, replaced[1].id)
        assertEquals("验证码", replaced[1].bodyPattern)
        // 第一条时间戳更大，DESC 排序后保持原顺序
        assertTrue(replaced[0].createdAt > replaced[1].createdAt)
    }
}
