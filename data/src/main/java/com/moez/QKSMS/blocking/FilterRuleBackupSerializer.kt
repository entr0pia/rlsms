package com.moez.QKSMS.blocking

import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterMode
import com.moez.QKSMS.model.FilterRule
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import okio.Buffer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * NekoSMS v1/v2/v3 兼容规则 JSON / .nsbak 序列化器。
 * 使用 Moshi 纯 JVM Map/List 适配，不依赖 Android org.json，便于 JVM 单元测试。
 */
@Singleton
class FilterRuleBackupSerializer @Inject constructor() : FilterRuleSerializer {

    companion object {
        const val CURRENT_VERSION = 3
        private val SUPPORTED_VERSIONS = setOf(1, 2, 3)

        private fun FilterAction.toWireName(): String = when (this) {
            FilterAction.BLOCK -> "block"
            FilterAction.ALLOW -> "allow"
        }

        private fun FilterMode.toWireName(): String = when (this) {
            FilterMode.CONTAINS -> "contains"
            FilterMode.PREFIX -> "prefix"
            FilterMode.SUFFIX -> "suffix"
            FilterMode.EQUALS -> "equals"
            FilterMode.WILDCARD -> "wildcard"
            FilterMode.REGEX -> "regex"
        }

        internal fun parseAction(raw: Any?): FilterAction? {
            return when (raw) {
                null -> FilterAction.BLOCK
                is String -> when (raw.trim().lowercase(Locale.ROOT)) {
                    "block", "blacklist" -> FilterAction.BLOCK
                    "allow", "whitelist" -> FilterAction.ALLOW
                    else -> null
                }
                is Number -> {
                    val intVal = toExactInt(raw) ?: return null
                    when (intVal) {
                        FilterAction.BLOCK.value -> FilterAction.BLOCK
                        FilterAction.ALLOW.value -> FilterAction.ALLOW
                        else -> null
                    }
                }
                else -> null
            }
        }

        internal fun parseMode(raw: Any?): FilterMode? {
            return when (raw) {
                is String -> when (raw.trim().lowercase(Locale.ROOT)) {
                    "contains", "contain", "substring" -> FilterMode.CONTAINS
                    "prefix", "starts_with", "startswith", "begin" -> FilterMode.PREFIX
                    "suffix", "ends_with", "endswith", "end" -> FilterMode.SUFFIX
                    "equals", "equal", "exact" -> FilterMode.EQUALS
                    "wildcard", "glob" -> FilterMode.WILDCARD
                    "regex", "regexp", "regular_expression" -> FilterMode.REGEX
                    else -> null
                }
                is Number -> {
                    val intVal = toExactInt(raw) ?: return null
                    FilterMode.fromValue(intVal)
                }
                else -> null
            }
        }

        private fun toExactInt(number: Number): Int? {
            val d = number.toDouble()
            if (d.isNaN() || d.isInfinite() || d % 1.0 != 0.0) return null
            return d.toInt()
        }

        private fun parseBoolean(raw: Any?, defaultValue: Boolean): Boolean {
            return when (raw) {
                is Boolean -> raw
                is String -> when (raw.trim().lowercase(Locale.ROOT)) {
                    "true", "1" -> true
                    "false", "0" -> false
                    else -> defaultValue
                }
                is Number -> raw.toInt() != 0
                else -> defaultValue
            }
        }
    }

    private val moshi: Moshi = Moshi.Builder().build()
    private val mapAdapter: JsonAdapter<Map<String, Any?>> =
        moshi.adapter<Map<String, Any?>>(Map::class.java).indent("  ")
    private val anyAdapter: JsonAdapter<Any> = moshi.adapter(Any::class.java)

    override fun serialize(rules: List<FilterRule>): String {
        val serializedFilters = rules
            .filter { it.isValidRule() }
            .map { rule ->
                linkedMapOf<String, Any>().apply {
                    put("action", rule.getActionEnum().toWireName())
                    put("enabled", rule.enabled)
                    if (rule.hasSenderCondition()) {
                        put(
                            "sender",
                            linkedMapOf<String, Any>(
                                "mode" to rule.getSenderModeEnum()!!.toWireName(),
                                "pattern" to rule.senderPattern.orEmpty(),
                                "case_sensitive" to rule.senderCaseSensitive
                            )
                        )
                    }
                    if (rule.hasBodyCondition()) {
                        put(
                            "body",
                            linkedMapOf<String, Any>(
                                "mode" to rule.getBodyModeEnum()!!.toWireName(),
                                "pattern" to rule.bodyPattern.orEmpty(),
                                "case_sensitive" to rule.bodyCaseSensitive
                            )
                        )
                    }
                }
            }

        val root = linkedMapOf<String, Any>(
            "version" to CURRENT_VERSION,
            "filters" to serializedFilters
        )

        return mapAdapter.toJson(root)
    }

    override fun deserialize(json: String): List<FilterRule> {
        if (json.isBlank()) {
            throw IllegalArgumentException("备份文件内容为空")
        }

        val parsed = try {
            val buffer = Buffer().writeUtf8(json)
            anyAdapter.fromJson(buffer)
        } catch (e: Exception) {
            throw IllegalArgumentException("无法解析规则备份 JSON: ${e.message}", e)
        } ?: throw IllegalArgumentException("备份文件内容无效")

        val rawFilters: List<*> = when (parsed) {
            is Map<*, *> -> {
                if (parsed.containsKey("version") && parsed["version"] != null) {
                    val version = (parsed["version"] as? Number)?.let(::toExactInt)
                        ?: throw IllegalArgumentException("不支持的备份版本格式: ${parsed["version"]}")
                    if (version !in SUPPORTED_VERSIONS) {
                        throw IllegalArgumentException("不支持的 NekoSMS 备份版本: $version")
                    }
                }
                val filters = parsed["filters"]
                    ?: throw IllegalArgumentException("备份文件缺少 filters 字段")
                filters as? List<*>
                    ?: throw IllegalArgumentException("filters 字段必须是数组")
            }
            is List<*> -> parsed
            else -> throw IllegalArgumentException("备份文件根节点必须是 JSON 对象或数组")
        }

        val baseTime = System.currentTimeMillis()
        val result = ArrayList<FilterRule>(rawFilters.size)

        rawFilters.forEachIndexed { index, entry ->
            val filterMap = entry as? Map<*, *> ?: return@forEachIndexed
            val rule = parseRule(filterMap, baseTime - index) ?: return@forEachIndexed
            if (rule.isValidRule()) {
                result.add(rule)
            }
        }

        return result
    }

    private fun parseRule(map: Map<*, *>, createdAt: Long): FilterRule? {
        val action = parseAction(map["action"]) ?: return null
        val enabled = parseBoolean(map["enabled"], defaultValue = true)

        val sender = parseCondition(
            nestedObj = map["sender"],
            flatPattern = map["sender_pattern"] ?: map["senderPattern"],
            flatMode = map["sender_mode"] ?: map["senderMode"] ?: map["sender_type"] ?: map["senderType"],
            flatCaseSensitive = map["sender_case_sensitive"] ?: map["senderCaseSensitive"]
        )
        val body = parseCondition(
            nestedObj = map["body"],
            flatPattern = map["body_pattern"] ?: map["bodyPattern"],
            flatMode = map["body_mode"] ?: map["bodyMode"] ?: map["body_type"] ?: map["bodyType"],
            flatCaseSensitive = map["body_case_sensitive"] ?: map["bodyCaseSensitive"]
        )

        if (sender == null && body == null) {
            return null
        }

        return FilterRule(
            id = 0L,
            action = action.value,
            enabled = enabled,
            senderMode = sender?.mode?.value,
            senderPattern = sender?.pattern,
            senderCaseSensitive = sender?.caseSensitive ?: false,
            bodyMode = body?.mode?.value,
            bodyPattern = body?.pattern,
            bodyCaseSensitive = body?.caseSensitive ?: false,
            createdAt = createdAt
        )
    }

    private data class ParsedCondition(
        val mode: FilterMode,
        val pattern: String,
        val caseSensitive: Boolean
    )

    private fun parseCondition(
        nestedObj: Any?,
        flatPattern: Any?,
        flatMode: Any?,
        flatCaseSensitive: Any?
    ): ParsedCondition? {
        if (nestedObj is Map<*, *>) {
            val pattern = nestedObj["pattern"] as? String ?: return null
            if (pattern.isEmpty()) return null
            val mode = parseMode(nestedObj["mode"] ?: nestedObj["type"]) ?: return null
            val caseSensitive = parseBoolean(
                nestedObj["case_sensitive"]
                    ?: nestedObj["caseSensitive"]
                    ?: nestedObj["is_case_sensitive"],
                defaultValue = false
            )
            return ParsedCondition(mode, pattern, caseSensitive)
        }

        val pattern = flatPattern as? String ?: return null
        if (pattern.isEmpty()) return null
        val mode = parseMode(flatMode) ?: return null
        val caseSensitive = parseBoolean(flatCaseSensitive, defaultValue = false)
        return ParsedCondition(mode, pattern, caseSensitive)
    }
}
