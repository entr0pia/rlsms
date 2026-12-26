package com.moez.QKSMS.blocking

import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterMode
import com.moez.QKSMS.model.FilterRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FilterRuleBackupSerializerTest {

    private lateinit var serializer: FilterRuleBackupSerializer

    @Before
    fun setUp() {
        serializer = FilterRuleBackupSerializer()
    }

    @Test
    fun `deserialize NekoSMS v3 format with chinese regex and allow rule`() {
        val json = """
            {
              "version": 3,
              "filters": [
                {
                  "action": "block",
                  "enabled": true,
                  "sender": {
                    "mode": "prefix",
                    "pattern": "1069",
                    "case_sensitive": false
                  },
                  "body": {
                    "mode": "regex",
                    "pattern": "退订|回[Tt]",
                    "case_sensitive": false
                  }
                },
                {
                  "action": "allow",
                  "enabled": false,
                  "body": {
                    "mode": "contains",
                    "pattern": "验证码",
                    "case_sensitive": true
                  }
                }
              ]
            }
        """.trimIndent()

        val rules = serializer.deserialize(json)
        assertEquals(2, rules.size)

        val first = rules[0]
        assertEquals(FilterAction.BLOCK, first.getActionEnum())
        assertTrue(first.enabled)
        assertEquals(FilterMode.PREFIX, first.getSenderModeEnum())
        assertEquals("1069", first.senderPattern)
        assertFalse(first.senderCaseSensitive)
        assertEquals(FilterMode.REGEX, first.getBodyModeEnum())
        assertEquals("退订|回[Tt]", first.bodyPattern)
        assertFalse(first.bodyCaseSensitive)

        val second = rules[1]
        assertEquals(FilterAction.ALLOW, second.getActionEnum())
        assertFalse(second.enabled)
        assertNull(second.senderMode)
        assertNull(second.senderPattern)
        assertEquals(FilterMode.CONTAINS, second.getBodyModeEnum())
        assertEquals("验证码", second.bodyPattern)
        assertTrue(second.bodyCaseSensitive)
    }

    @Test
    fun `deserialize NekoSMS v1 format with type exact and omitted action`() {
        val json = """
            {
              "version": 1,
              "filters": [
                {
                  "sender": {
                    "pattern": "10086",
                    "type": "exact"
                  },
                  "body": {
                    "pattern": "promo",
                    "type": "starts_with",
                    "is_case_sensitive": true
                  }
                },
                {
                  "action": "block",
                  "sender_pattern": "+86106*",
                  "sender_mode": "wildcard",
                  "body_pattern": "结束",
                  "body_type": "ends_with"
                }
              ]
            }
        """.trimIndent()

        val rules = serializer.deserialize(json)
        assertEquals(2, rules.size)

        assertEquals(FilterAction.BLOCK, rules[0].getActionEnum())
        assertTrue(rules[0].enabled)
        assertEquals(FilterMode.EQUALS, rules[0].getSenderModeEnum())
        assertEquals("10086", rules[0].senderPattern)
        assertEquals(FilterMode.PREFIX, rules[0].getBodyModeEnum())
        assertEquals("promo", rules[0].bodyPattern)
        assertTrue(rules[0].bodyCaseSensitive)

        assertEquals(FilterMode.WILDCARD, rules[1].getSenderModeEnum())
        assertEquals("+86106*", rules[1].senderPattern)
        assertEquals(FilterMode.SUFFIX, rules[1].getBodyModeEnum())
        assertEquals("结束", rules[1].bodyPattern)
    }

    @Test
    fun `deserialize NekoSMS v2 format with camelCase caseSensitive`() {
        val json = """
            {
              "version": 2,
              "filters": [
                {
                  "action": "allow",
                  "sender": {
                    "mode": "equals",
                    "pattern": "95588",
                    "caseSensitive": false
                  },
                  "body": {
                    "mode": "regex",
                    "pattern": "OTP\\s+\\d{6}",
                    "caseSensitive": true
                  }
                }
              ]
            }
        """.trimIndent()

        val rules = serializer.deserialize(json)
        assertEquals(1, rules.size)
        val rule = rules[0]
        assertEquals(FilterAction.ALLOW, rule.getActionEnum())
        assertTrue(rule.enabled)
        assertEquals(FilterMode.EQUALS, rule.getSenderModeEnum())
        assertEquals("95588", rule.senderPattern)
        assertEquals(FilterMode.REGEX, rule.getBodyModeEnum())
        assertEquals("OTP\\s+\\d{6}", rule.bodyPattern)
        assertTrue(rule.bodyCaseSensitive)
    }

    @Test
    fun `deserialize top-level array legacy format`() {
        val json = """
            [
              {
                "action": "block",
                "body": {
                  "mode": "contains",
                  "pattern": "贷款"
                }
              }
            ]
        """.trimIndent()

        val rules = serializer.deserialize(json)
        assertEquals(1, rules.size)
        assertEquals(FilterAction.BLOCK, rules[0].getActionEnum())
        assertEquals(FilterMode.CONTAINS, rules[0].getBodyModeEnum())
        assertEquals("贷款", rules[0].bodyPattern)
    }

    @Test
    fun `deserialize skips invalid rules without sender or body`() {
        val json = """
            {
              "version": 3,
              "filters": [
                { "action": "block" },
                { "action": "block", "sender": { "mode": "equals", "pattern": "" } },
                { "action": "unknown", "body": { "mode": "contains", "pattern": "abc" } },
                { "action": "block", "body": { "mode": "invalid_mode", "pattern": "abc" } },
                { "action": "block", "body": { "mode": "contains", "pattern": "有效规则" } }
              ]
            }
        """.trimIndent()

        val rules = serializer.deserialize(json)
        assertEquals(1, rules.size)
        assertEquals("有效规则", rules[0].bodyPattern)
    }

    @Test
    fun `serialize and deserialize round trip preserves enabled and all modes`() {
        val input = listOf(
            FilterRule(
                id = 1,
                action = FilterAction.BLOCK.value,
                enabled = false,
                senderMode = FilterMode.WILDCARD.value,
                senderPattern = "+86106????",
                senderCaseSensitive = true,
                bodyMode = FilterMode.REGEX.value,
                bodyPattern = "退订|拒收",
                bodyCaseSensitive = false
            ),
            FilterRule(
                id = 2,
                action = FilterAction.ALLOW.value,
                enabled = true,
                senderMode = FilterMode.SUFFIX.value,
                senderPattern = "8888",
                senderCaseSensitive = false
            ),
            FilterRule(
                id = 3,
                action = FilterAction.BLOCK.value,
                enabled = true,
                bodyMode = FilterMode.EQUALS.value,
                bodyPattern = "测试全匹配"
            ),
            // 无效规则应被导出过滤掉
            FilterRule(id = 4, action = FilterAction.BLOCK.value)
        )

        val json = serializer.serialize(input)
        assertTrue(json.contains("\"version\": 3"))
        assertTrue(json.contains("\"enabled\": false"))
        assertTrue(json.contains("退订|拒收"))
        assertTrue(json.contains("测试全匹配"))

        val roundTripped = serializer.deserialize(json)
        assertEquals(3, roundTripped.size)

        assertEquals(FilterAction.BLOCK, roundTripped[0].getActionEnum())
        assertFalse(roundTripped[0].enabled)
        assertEquals(FilterMode.WILDCARD, roundTripped[0].getSenderModeEnum())
        assertEquals("+86106????", roundTripped[0].senderPattern)
        assertTrue(roundTripped[0].senderCaseSensitive)
        assertEquals(FilterMode.REGEX, roundTripped[0].getBodyModeEnum())
        assertEquals("退订|拒收", roundTripped[0].bodyPattern)
        assertFalse(roundTripped[0].bodyCaseSensitive)

        assertEquals(FilterAction.ALLOW, roundTripped[1].getActionEnum())
        assertTrue(roundTripped[1].enabled)
        assertEquals(FilterMode.SUFFIX, roundTripped[1].getSenderModeEnum())
        assertEquals("8888", roundTripped[1].senderPattern)
        assertNull(roundTripped[1].bodyMode)

        assertEquals(FilterAction.BLOCK, roundTripped[2].getActionEnum())
        assertTrue(roundTripped[2].enabled)
        assertNull(roundTripped[2].senderMode)
        assertEquals(FilterMode.EQUALS, roundTripped[2].getBodyModeEnum())
        assertEquals("测试全匹配", roundTripped[2].bodyPattern)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `deserialize rejects blank content`() {
        serializer.deserialize("   ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `deserialize rejects unsupported version`() {
        serializer.deserialize("""{"version": 99, "filters": []}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `deserialize rejects malformed json`() {
        serializer.deserialize("{not valid json")
    }
}
