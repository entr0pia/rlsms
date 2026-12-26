package com.moez.QKSMS.blocking

import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterMode
import com.moez.QKSMS.model.FilterResult
import com.moez.QKSMS.model.FilterRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer

class SmsFilterEngineTest {

    private fun blockRule(
        id: Long = 1L,
        enabled: Boolean = true,
        senderMode: FilterMode? = null,
        senderPattern: String? = null,
        senderCaseSensitive: Boolean = false,
        bodyMode: FilterMode? = null,
        bodyPattern: String? = null,
        bodyCaseSensitive: Boolean = false
    ) = FilterRule(
        id = id,
        action = FilterAction.BLOCK.value,
        enabled = enabled,
        senderMode = senderMode?.value,
        senderPattern = senderPattern,
        senderCaseSensitive = senderCaseSensitive,
        bodyMode = bodyMode?.value,
        bodyPattern = bodyPattern,
        bodyCaseSensitive = bodyCaseSensitive
    )

    private fun allowRule(
        id: Long = 10L,
        enabled: Boolean = true,
        senderMode: FilterMode? = null,
        senderPattern: String? = null,
        senderCaseSensitive: Boolean = false,
        bodyMode: FilterMode? = null,
        bodyPattern: String? = null,
        bodyCaseSensitive: Boolean = false
    ) = FilterRule(
        id = id,
        action = FilterAction.ALLOW.value,
        enabled = enabled,
        senderMode = senderMode?.value,
        senderPattern = senderPattern,
        senderCaseSensitive = senderCaseSensitive,
        bodyMode = bodyMode?.value,
        bodyPattern = bodyPattern,
        bodyCaseSensitive = bodyCaseSensitive
    )

    @Test
    fun `contains mode matches substring with case control`() {
        val engine = SmsFilterEngine()
        val insensitive = blockRule(bodyMode = FilterMode.CONTAINS, bodyPattern = "promo", bodyCaseSensitive = false)
        val sensitive = blockRule(id = 2, bodyMode = FilterMode.CONTAINS, bodyPattern = "PROMO", bodyCaseSensitive = true)

        assertTrue(
            engine.evaluate("10086", "Special Promo Offer", false, false, true, listOf(insensitive))
                is FilterResult.Block
        )
        assertTrue(
            engine.evaluate("10086", "Special Promo Offer", false, false, true, listOf(sensitive))
                is FilterResult.Allow
        )
        assertTrue(
            engine.evaluate("10086", "Special PROMO Offer", false, false, true, listOf(sensitive))
                is FilterResult.Block
        )
    }

    @Test
    fun `prefix and suffix modes match boundaries accurately`() {
        val engine = SmsFilterEngine()
        val prefixRule = blockRule(id = 1, senderMode = FilterMode.PREFIX, senderPattern = "1069")
        val suffixRule = blockRule(id = 2, bodyMode = FilterMode.SUFFIX, bodyPattern = "退订回t")

        assertTrue(
            engine.evaluate("10690001", "hello", false, false, true, listOf(prefixRule))
                is FilterResult.Block
        )
        assertTrue(
            engine.evaluate("9910690001", "hello", false, false, true, listOf(prefixRule))
                is FilterResult.Allow
        )
        assertTrue(
            engine.evaluate("10086", "欢迎使用退订回T", false, false, true, listOf(suffixRule))
                is FilterResult.Block
        )
        assertTrue(
            engine.evaluate("10086", "退订回T谢谢", false, false, true, listOf(suffixRule))
                is FilterResult.Allow
        )
    }

    @Test
    fun `equals mode uses phone comparator for sender and exact match for body`() {
        val engine = SmsFilterEngine(
            defaultPhoneComparator = { a, b ->
                val digitsA = a.filter(Char::isDigit).removePrefix("86")
                val digitsB = b.filter(Char::isDigit).removePrefix("86")
                digitsA.isNotEmpty() && digitsA == digitsB
            }
        )
        val senderRule = blockRule(id = 1, senderMode = FilterMode.EQUALS, senderPattern = "13800138000")
        val alphaSensitiveRule = blockRule(
            id = 2,
            senderMode = FilterMode.EQUALS,
            senderPattern = "AbC",
            senderCaseSensitive = true
        )
        val bodyRule = blockRule(id = 3, bodyMode = FilterMode.EQUALS, bodyPattern = "Spam", bodyCaseSensitive = false)

        assertTrue(
            engine.evaluate("+86 138-0013-8000", "hi", false, false, true, listOf(senderRule))
                is FilterResult.Block
        )
        assertTrue(
            engine.evaluate("abc", "hi", false, false, true, listOf(alphaSensitiveRule))
                is FilterResult.Allow
        )
        assertTrue(
            engine.evaluate("AbC", "hi", false, false, true, listOf(alphaSensitiveRule))
                is FilterResult.Block
        )
        assertTrue(
            engine.evaluate("10010", "spam", false, false, true, listOf(bodyRule))
                is FilterResult.Block
        )
        assertTrue(
            engine.evaluate("10010", "spam now", false, false, true, listOf(bodyRule))
                is FilterResult.Allow
        )
    }

    @Test
    fun `wildcard mode escapes regex metacharacters and anchors full string`() {
        val engine = SmsFilterEngine()
        assertEquals("^\\+86\\.106\\\\.\\(a\\)\\[1\\].*\$", engine.wildcardToRegex("+86.106\\?(a)[1]*"))
        assertEquals("^\\+86106.\$", engine.wildcardToRegex("+86106?"))

        val senderWildcard = blockRule(id = 1, senderMode = FilterMode.WILDCARD, senderPattern = "+86106????")
        assertTrue(
            engine.evaluate("+861061234", "msg", false, false, true, listOf(senderWildcard))
                is FilterResult.Block
        )
        assertTrue(
            engine.evaluate("x+861061234", "msg", false, false, true, listOf(senderWildcard))
                is FilterResult.Allow
        )

        val metaWildcard = blockRule(id = 2, bodyMode = FilterMode.WILDCARD, bodyPattern = "price is $9.99 (usd)*")
        assertTrue(
            engine.evaluate("10086", "price is $9.99 (usd)!", false, false, true, listOf(metaWildcard))
                is FilterResult.Block
        )
        assertTrue(
            engine.evaluate("10086", "price is A9X99 usd!", false, false, true, listOf(metaWildcard))
                is FilterResult.Allow
        )

        val multilineWildcard = blockRule(id = 3, bodyMode = FilterMode.WILDCARD, bodyPattern = "*验证码*")
        assertTrue(
            engine.evaluate("10086", "您好\n您的验证码是1234\n请勿泄露", false, false, true, listOf(multilineWildcard))
                is FilterResult.Block
        )
    }

    @Test
    fun `regex mode performs partial search with unicode case`() {
        val engine = SmsFilterEngine()
        val unicodeRule = blockRule(id = 1, bodyMode = FilterMode.REGEX, bodyPattern = "退订|回[t]|café", bodyCaseSensitive = false)
        val unicodeSensitive = blockRule(id = 2, bodyMode = FilterMode.REGEX, bodyPattern = "café", bodyCaseSensitive = true)

        assertTrue(
            engine.evaluate("10086", "详情请回T", false, false, true, listOf(unicodeRule))
                is FilterResult.Block
        )
        assertTrue(
            engine.evaluate("10086", "Visit CAFÉ now", false, false, true, listOf(unicodeRule))
                is FilterResult.Block
        )
        assertTrue(
            engine.evaluate("10086", "Visit CAFÉ now", false, false, true, listOf(unicodeSensitive))
                is FilterResult.Allow
        )
    }

    @Test
    fun `unicode nfc normalization matches composed and decomposed strings`() {
        val engine = SmsFilterEngine()
        val decomposed = "cafe\u0301" // NFD
        val composed = Normalizer.normalize(decomposed, Normalizer.Form.NFC) // "café"
        val rule = blockRule(id = 1, bodyMode = FilterMode.CONTAINS, bodyPattern = composed)

        assertTrue(
            engine.evaluate("10086", "Welcome to $decomposed", false, false, true, listOf(rule))
                is FilterResult.Block
        )

        val nfdRule = blockRule(id = 2, bodyMode = FilterMode.EQUALS, bodyPattern = decomposed)
        assertTrue(
            engine.evaluate("10086", composed, false, false, true, listOf(nfdRule))
                is FilterResult.Block
        )
    }

    @Test
    fun `single rule requires AND when both sender and body conditions are set`() {
        val engine = SmsFilterEngine()
        val comboRule = blockRule(
            id = 1,
            senderMode = FilterMode.PREFIX,
            senderPattern = "1069",
            bodyMode = FilterMode.CONTAINS,
            bodyPattern = "贷款"
        )

        assertTrue(
            engine.evaluate("10691234", "低息贷款马上到账", false, false, true, listOf(comboRule))
                is FilterResult.Block
        )
        assertTrue(
            engine.evaluate("10691234", "您的快递已到达驿站", false, false, true, listOf(comboRule))
                is FilterResult.Allow
        )
        assertTrue(
            engine.evaluate("95555", "低息贷款马上到账", false, false, true, listOf(comboRule))
                is FilterResult.Allow
        )
    }

    @Test
    fun `empty and disabled rules are safely skipped`() {
        val engine = SmsFilterEngine()
        val emptyRule = FilterRule(id = 1, action = FilterAction.BLOCK.value, enabled = true)
        val disabledRule = blockRule(id = 2, enabled = false, bodyMode = FilterMode.CONTAINS, bodyPattern = "spam")

        val result = engine.evaluate("10086", "spam", false, false, true, listOf(emptyRule, disabledRule))
        assertEquals(FilterResult.Allow(FilterResult.AllowReason.NO_MATCH), result)
    }

    @Test
    fun `priority pipeline short circuits engine disabled, contact whitelist, allow rules, then block rules`() {
        val engine = SmsFilterEngine()
        val blockAll = blockRule(id = 1, bodyMode = FilterMode.CONTAINS, bodyPattern = "验证码")
        val allowOtp = allowRule(id = 2, bodyMode = FilterMode.CONTAINS, bodyPattern = "验证码")

        // Engine disabled beats everything
        val disabledRes = engine.evaluate("1069", "验证码1234", true, true, false, listOf(blockAll))
        assertEquals(FilterResult.Allow(FilterResult.AllowReason.ENGINE_DISABLED), disabledRes)

        // Contact whitelist beats allow/block rules
        val contactRes = engine.evaluate("13800000000", "验证码1234", true, true, true, listOf(blockAll))
        assertEquals(FilterResult.Allow(FilterResult.AllowReason.CONTACT_WHITELIST), contactRes)

        // Allow rule beats block rule even if block rule appears earlier
        val allowRes = engine.evaluate("1069", "验证码1234", false, false, true, listOf(blockAll, allowOtp))
        assertTrue(allowRes is FilterResult.Allow)
        assertEquals(FilterResult.AllowReason.ALLOW_RULE, (allowRes as FilterResult.Allow).reason)
        assertEquals(2L, allowRes.matchedRule?.id)

        // Block rule matches when no whitelist hits
        val blockRes = engine.evaluate("1069", "验证码1234", false, true, true, listOf(blockAll))
        assertTrue(blockRes is FilterResult.Block)
        assertEquals(1L, (blockRes as FilterResult.Block).matchedRule.id)
        assertTrue(blockRes.ruleSummary.contains("验证码"))
    }

    @Test
    fun `invalid regex and oversized regex or wildcard degrade safely without blocking subsequent rules`() {
        val logs = mutableListOf<String>()
        val engine = SmsFilterEngine(logger = { msg, _ -> logs += msg })
        val invalidRegex = blockRule(id = 1, bodyMode = FilterMode.REGEX, bodyPattern = "[unclosed")
        val oversizedRegex = blockRule(
            id = 2,
            bodyMode = FilterMode.REGEX,
            bodyPattern = "a".repeat(SmsFilterEngine.MAX_PATTERN_LENGTH + 1)
        )
        val oversizedWildcard = blockRule(
            id = 3,
            bodyMode = FilterMode.WILDCARD,
            bodyPattern = "*".repeat(SmsFilterEngine.MAX_PATTERN_LENGTH + 1)
        )
        val validFallback = blockRule(id = 4, bodyMode = FilterMode.CONTAINS, bodyPattern = "垃圾")

        val res = engine.evaluate(
            "10086",
            "这是垃圾短信",
            false,
            false,
            true,
            listOf(invalidRegex, oversizedRegex, oversizedWildcard, validFallback)
        )
        assertTrue(res is FilterResult.Block)
        assertEquals(4L, (res as FilterResult.Block).matchedRule.id)
        assertEquals(3, logs.size)

        assertEquals(PatternValidationError.Empty, engine.validatePatternError(FilterMode.CONTAINS, ""))
        assertEquals(
            PatternValidationError.TooLong(SmsFilterEngine.MAX_PATTERN_LENGTH),
            engine.validatePatternError(FilterMode.WILDCARD, "*".repeat(SmsFilterEngine.MAX_PATTERN_LENGTH + 1))
        )
        assertEquals(
            PatternValidationError.TooLong(SmsFilterEngine.MAX_PATTERN_LENGTH),
            engine.validatePatternError(FilterMode.REGEX, "a".repeat(SmsFilterEngine.MAX_PATTERN_LENGTH + 1))
        )
        assertTrue(engine.validatePatternError(FilterMode.REGEX, "[unclosed") is PatternValidationError.InvalidRegex)
        assertNull(engine.validatePatternError(FilterMode.WILDCARD, "*".repeat(SmsFilterEngine.MAX_PATTERN_LENGTH)))
        assertNull(engine.validatePatternError(FilterMode.REGEX, "退订|回[Tt]"))

        assertEquals("Pattern cannot be empty", engine.validatePattern(FilterMode.CONTAINS, ""))
        assertEquals(
            "Pattern cannot exceed 512 characters",
            engine.validatePattern(FilterMode.WILDCARD, "*".repeat(SmsFilterEngine.MAX_PATTERN_LENGTH + 1))
        )
        assertNotNull(engine.validatePattern(FilterMode.REGEX, "[unclosed"))
        assertNotNull(engine.validatePattern(FilterMode.REGEX, "a".repeat(SmsFilterEngine.MAX_PATTERN_LENGTH + 1)))
        assertNull(engine.validatePattern(FilterMode.REGEX, "退订|回[Tt]"))
    }

    @Test
    fun `formatRuleSummary outputs language neutral format`() {
        val engine = SmsFilterEngine()
        val combo = blockRule(
            senderMode = FilterMode.PREFIX,
            senderPattern = "1069",
            bodyMode = FilterMode.REGEX,
            bodyPattern = "退订"
        )
        assertEquals("sender=prefix:1069 & body=regex:退订", engine.formatRuleSummary(combo))

        val senderOnly = blockRule(senderMode = FilterMode.EQUALS, senderPattern = "10086")
        assertEquals("sender=equals:10086", engine.formatRuleSummary(senderOnly))
    }

    @Test
    fun `compiled rules cache reuses same version and refreshes on new version or invalidation`() {
        val engine = SmsFilterEngine()
        val ruleV1 = listOf(blockRule(id = 1, bodyMode = FilterMode.CONTAINS, bodyPattern = "spam"))
        val ruleV2 = listOf(blockRule(id = 2, bodyMode = FilterMode.CONTAINS, bodyPattern = "offer"))

        assertTrue(engine.evaluate("10086", "spam", false, false, true, ruleV1, rulesVersion = 1L) is FilterResult.Block)
        // Same version reuses compiled v1 cache even if caller passes different list
        assertTrue(engine.evaluate("10086", "offer", false, false, true, ruleV2, rulesVersion = 1L) is FilterResult.Allow)
        // New version triggers recompile
        assertTrue(engine.evaluate("10086", "offer", false, false, true, ruleV2, rulesVersion = 2L) is FilterResult.Block)
        // Explicit invalidation forces recompile even with same version number
        engine.invalidateCache()
        assertTrue(engine.evaluate("10086", "spam", false, false, true, ruleV1, rulesVersion = 2L) is FilterResult.Block)
    }
}
