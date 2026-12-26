package com.moez.QKSMS.blocking

import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterMode
import com.moez.QKSMS.model.FilterResult
import com.moez.QKSMS.model.FilterRule
import java.text.Normalizer
import java.util.Locale
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

sealed class PatternValidationError {
    object Empty : PatternValidationError()
    data class TooLong(val maxLength: Int) : PatternValidationError()
    data class InvalidRegex(val detail: String?) : PatternValidationError()
}

class SmsFilterEngine(
    private val defaultPhoneComparator: (String, String) -> Boolean = { first, second ->
        first.equals(second, ignoreCase = true)
    },
    private val logger: (String, Throwable?) -> Unit = { _, _ -> }
) {

    companion object {
        const val MAX_PATTERN_LENGTH = 512

        fun normalizeNfc(text: String): String {
            return if (Normalizer.isNormalized(text, Normalizer.Form.NFC)) {
                text
            } else {
                Normalizer.normalize(text, Normalizer.Form.NFC)
            }
        }

        fun wildcardToRegex(pattern: String): String {
            val sb = StringBuilder(pattern.length + 8)
            sb.append('^')
            for (ch in pattern) {
                when (ch) {
                    '*' -> sb.append(".*")
                    '?' -> sb.append('.')
                    '.', '[', ']', '{', '}', '(', ')', '+', '-', '^', '$', '|', '\\' -> {
                        sb.append('\\').append(ch)
                    }
                    else -> sb.append(ch)
                }
            }
            sb.append('$')
            return sb.toString()
        }

        fun validatePatternError(mode: FilterMode, pattern: String): PatternValidationError? {
            if (pattern.isEmpty()) {
                return PatternValidationError.Empty
            }
            val normalized = normalizeNfc(pattern)
            if (mode == FilterMode.WILDCARD || mode == FilterMode.REGEX) {
                if (normalized.length > MAX_PATTERN_LENGTH) {
                    return PatternValidationError.TooLong(MAX_PATTERN_LENGTH)
                }
            }
            if (mode == FilterMode.REGEX) {
                return try {
                    Pattern.compile(normalized, Pattern.UNICODE_CASE)
                    null
                } catch (e: PatternSyntaxException) {
                    PatternValidationError.InvalidRegex(e.description ?: e.message)
                }
            }
            return null
        }

        fun validatePattern(mode: FilterMode, pattern: String): String? {
            return when (val error = validatePatternError(mode, pattern)) {
                null -> null
                is PatternValidationError.Empty -> "Pattern cannot be empty"
                is PatternValidationError.TooLong -> "Pattern cannot exceed ${error.maxLength} characters"
                is PatternValidationError.InvalidRegex -> error.detail ?: "Invalid regular expression"
            }
        }
    }

    private data class CompiledCondition(
        val mode: FilterMode,
        val rawPattern: String,
        val normalizedPattern: String,
        val caseSensitive: Boolean,
        val regex: Pattern?
    )

    private data class CompiledRule(
        val source: FilterRule,
        val action: FilterAction,
        val senderCondition: CompiledCondition?,
        val bodyCondition: CompiledCondition?
    )

    private data class CompiledRuleSet(
        val version: Long,
        val allowRules: List<CompiledRule>,
        val blockRules: List<CompiledRule>
    )

    @Volatile
    private var cache: CompiledRuleSet? = null

    fun invalidateCache() {
        cache = null
    }

    fun evaluate(
        sender: String,
        body: String,
        isContact: Boolean,
        whitelistContacts: Boolean,
        blockingEnabled: Boolean,
        rules: List<FilterRule>,
        rulesVersion: Long? = null,
        phoneNumberComparator: ((String, String) -> Boolean)? = null
    ): FilterResult {
        if (!blockingEnabled) {
            return FilterResult.Allow(FilterResult.AllowReason.ENGINE_DISABLED)
        }

        if (whitelistContacts && isContact) {
            return FilterResult.Allow(FilterResult.AllowReason.CONTACT_WHITELIST)
        }

        val normalizedSender = normalizeNfc(sender)
        val normalizedBody = normalizeNfc(body)
        val comparator = phoneNumberComparator ?: defaultPhoneComparator
        val compiledSet = getOrCompileRules(rules, rulesVersion)

        for (rule in compiledSet.allowRules) {
            if (matchesRule(rule, sender, normalizedSender, normalizedBody, comparator)) {
                return FilterResult.Allow(FilterResult.AllowReason.ALLOW_RULE, rule.source)
            }
        }

        for (rule in compiledSet.blockRules) {
            if (matchesRule(rule, sender, normalizedSender, normalizedBody, comparator)) {
                return FilterResult.Block(rule.source, formatRuleSummary(rule.source))
            }
        }

        return FilterResult.Allow(FilterResult.AllowReason.NO_MATCH)
    }

    fun validatePatternError(mode: FilterMode, pattern: String): PatternValidationError? {
        return Companion.validatePatternError(mode, pattern)
    }

    fun validatePattern(mode: FilterMode, pattern: String): String? {
        return Companion.validatePattern(mode, pattern)
    }

    fun wildcardToRegex(pattern: String): String {
        return Companion.wildcardToRegex(pattern)
    }

    fun formatRuleSummary(rule: FilterRule): String {
        val parts = mutableListOf<String>()
        val senderMode = rule.getSenderModeEnum()
        if (senderMode != null && !rule.senderPattern.isNullOrEmpty()) {
            parts += "sender=${senderMode.name.lowercase(Locale.ROOT)}:${rule.senderPattern}"
        }
        val bodyMode = rule.getBodyModeEnum()
        if (bodyMode != null && !rule.bodyPattern.isNullOrEmpty()) {
            parts += "body=${bodyMode.name.lowercase(Locale.ROOT)}:${rule.bodyPattern}"
        }
        return parts.joinToString(" & ")
    }

    private fun getOrCompileRules(rules: List<FilterRule>, rulesVersion: Long?): CompiledRuleSet {
        if (rulesVersion != null) {
            val cached = cache
            if (cached != null && cached.version == rulesVersion) {
                return cached
            }
        }

        val allowRules = mutableListOf<CompiledRule>()
        val blockRules = mutableListOf<CompiledRule>()

        for (rule in rules) {
            if (!rule.enabled) continue
            val compiled = compileRule(rule) ?: continue
            when (compiled.action) {
                FilterAction.ALLOW -> allowRules += compiled
                FilterAction.BLOCK -> blockRules += compiled
            }
        }

        val compiledSet = CompiledRuleSet(
            version = rulesVersion ?: -1L,
            allowRules = allowRules,
            blockRules = blockRules
        )

        if (rulesVersion != null) {
            cache = compiledSet
        }

        return compiledSet
    }

    private fun compileRule(rule: FilterRule): CompiledRule? {
        val senderCond = compileCondition(
            mode = rule.getSenderModeEnum(),
            pattern = rule.senderPattern,
            caseSensitive = rule.senderCaseSensitive,
            isSender = true
        )
        val bodyCond = compileCondition(
            mode = rule.getBodyModeEnum(),
            pattern = rule.bodyPattern,
            caseSensitive = rule.bodyCaseSensitive,
            isSender = false
        )

        if (rule.hasSenderCondition() && senderCond == null) return null
        if (rule.hasBodyCondition() && bodyCond == null) return null
        if (senderCond == null && bodyCond == null) return null

        return CompiledRule(
            source = rule,
            action = rule.getActionEnum(),
            senderCondition = senderCond,
            bodyCondition = bodyCond
        )
    }

    private fun compileCondition(
        mode: FilterMode?,
        pattern: String?,
        caseSensitive: Boolean,
        isSender: Boolean
    ): CompiledCondition? {
        if (mode == null || pattern.isNullOrEmpty()) return null
        val normalized = normalizeNfc(pattern)

        val regex = when (mode) {
            FilterMode.WILDCARD -> {
                if (normalized.length > MAX_PATTERN_LENGTH) {
                    logger("Wildcard pattern exceeds max length $MAX_PATTERN_LENGTH (sender=$isSender)", null)
                    return null
                }
                try {
                    var flags = Pattern.UNICODE_CASE or Pattern.DOTALL
                    if (!caseSensitive) flags = flags or Pattern.CASE_INSENSITIVE
                    Pattern.compile(Companion.wildcardToRegex(normalized), flags)
                } catch (e: PatternSyntaxException) {
                    logger("Failed to compile wildcard pattern (sender=$isSender): $pattern", e)
                    return null
                }
            }
            FilterMode.REGEX -> {
                if (normalized.length > MAX_PATTERN_LENGTH) {
                    logger("Regex pattern exceeds max length $MAX_PATTERN_LENGTH (sender=$isSender)", null)
                    return null
                }
                try {
                    var flags = Pattern.UNICODE_CASE
                    if (!caseSensitive) flags = flags or Pattern.CASE_INSENSITIVE
                    Pattern.compile(normalized, flags)
                } catch (e: PatternSyntaxException) {
                    logger("Failed to compile regex pattern (sender=$isSender): $pattern", e)
                    return null
                }
            }
            else -> null
        }

        return CompiledCondition(
            mode = mode,
            rawPattern = pattern,
            normalizedPattern = normalized,
            caseSensitive = caseSensitive,
            regex = regex
        )
    }

    private fun matchesRule(
        rule: CompiledRule,
        rawSender: String,
        normalizedSender: String,
        normalizedBody: String,
        phoneNumberComparator: (String, String) -> Boolean
    ): Boolean {
        if (rule.senderCondition != null) {
            val matchedSender = matchesCondition(
                condition = rule.senderCondition,
                rawTarget = rawSender,
                normalizedTarget = normalizedSender,
                isSender = true,
                phoneNumberComparator = phoneNumberComparator
            )
            if (!matchedSender) return false
        }

        if (rule.bodyCondition != null) {
            val matchedBody = matchesCondition(
                condition = rule.bodyCondition,
                rawTarget = normalizedBody,
                normalizedTarget = normalizedBody,
                isSender = false,
                phoneNumberComparator = phoneNumberComparator
            )
            if (!matchedBody) return false
        }

        return true
    }

    private fun matchesCondition(
        condition: CompiledCondition,
        rawTarget: String,
        normalizedTarget: String,
        isSender: Boolean,
        phoneNumberComparator: (String, String) -> Boolean
    ): Boolean {
        return when (condition.mode) {
            FilterMode.CONTAINS -> {
                normalizedTarget.contains(condition.normalizedPattern, ignoreCase = !condition.caseSensitive)
            }
            FilterMode.PREFIX -> {
                normalizedTarget.startsWith(condition.normalizedPattern, ignoreCase = !condition.caseSensitive)
            }
            FilterMode.SUFFIX -> {
                normalizedTarget.endsWith(condition.normalizedPattern, ignoreCase = !condition.caseSensitive)
            }
            FilterMode.EQUALS -> {
                if (isSender) {
                    val exactEquals = normalizedTarget.equals(
                        condition.normalizedPattern,
                        ignoreCase = !condition.caseSensitive
                    )
                    if (exactEquals) {
                        true
                    } else if (!condition.caseSensitive || isPhoneLike(rawTarget, condition.rawPattern)) {
                        try {
                            phoneNumberComparator(rawTarget, condition.rawPattern)
                        } catch (e: Throwable) {
                            logger("Phone number comparison failed: $rawTarget vs ${condition.rawPattern}", e)
                            false
                        }
                    } else {
                        false
                    }
                } else {
                    normalizedTarget.equals(
                        condition.normalizedPattern,
                        ignoreCase = !condition.caseSensitive
                    )
                }
            }
            FilterMode.WILDCARD -> {
                val pattern = condition.regex ?: return false
                try {
                    pattern.matcher(normalizedTarget).matches()
                } catch (e: StackOverflowError) {
                    logger("Wildcard matching stack overflow for pattern: ${condition.rawPattern}", e)
                    false
                } catch (e: Exception) {
                    logger("Wildcard matching failed for pattern: ${condition.rawPattern}", e)
                    false
                }
            }
            FilterMode.REGEX -> {
                val pattern = condition.regex ?: return false
                try {
                    pattern.matcher(normalizedTarget).find()
                } catch (e: StackOverflowError) {
                    logger("Regex matching stack overflow for pattern: ${condition.rawPattern}", e)
                    false
                } catch (e: Exception) {
                    logger("Regex matching failed for pattern: ${condition.rawPattern}", e)
                    false
                }
            }
        }
    }

    private fun isPhoneLike(first: String, second: String): Boolean {
        val phoneChars = setOf('+', '-', ' ', '(', ')', '.')
        return first.isNotEmpty() && second.isNotEmpty() &&
            first.all { it.isDigit() || it in phoneChars } &&
            second.all { it.isDigit() || it in phoneChars }
    }
}
