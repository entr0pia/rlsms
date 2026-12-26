package com.moez.QKSMS.model

import io.realm.RealmObject
import io.realm.annotations.Index
import io.realm.annotations.PrimaryKey

open class FilterRule(
    @PrimaryKey var id: Long = 0,
    @Index var action: Int = FilterAction.BLOCK.value,
    var enabled: Boolean = true,
    var senderMode: Int? = null,
    var senderPattern: String? = null,
    var senderCaseSensitive: Boolean = false,
    var bodyMode: Int? = null,
    var bodyPattern: String? = null,
    var bodyCaseSensitive: Boolean = false,
    var createdAt: Long = 0
) : RealmObject() {

    fun getActionEnum(): FilterAction = FilterAction.fromValue(action)

    fun getSenderModeEnum(): FilterMode? = senderMode?.let(FilterMode::fromValue)

    fun getBodyModeEnum(): FilterMode? = bodyMode?.let(FilterMode::fromValue)

    fun hasSenderCondition(): Boolean {
        return getSenderModeEnum() != null && !senderPattern.isNullOrEmpty()
    }

    fun hasBodyCondition(): Boolean {
        return getBodyModeEnum() != null && !bodyPattern.isNullOrEmpty()
    }

    fun isValidRule(): Boolean {
        return hasSenderCondition() || hasBodyCondition()
    }

    fun copy(
        id: Long = this.id,
        action: Int = this.action,
        enabled: Boolean = this.enabled,
        senderMode: Int? = this.senderMode,
        senderPattern: String? = this.senderPattern,
        senderCaseSensitive: Boolean = this.senderCaseSensitive,
        bodyMode: Int? = this.bodyMode,
        bodyPattern: String? = this.bodyPattern,
        bodyCaseSensitive: Boolean = this.bodyCaseSensitive,
        createdAt: Long = this.createdAt
    ): FilterRule {
        return FilterRule(
            id = id,
            action = action,
            enabled = enabled,
            senderMode = senderMode,
            senderPattern = senderPattern,
            senderCaseSensitive = senderCaseSensitive,
            bodyMode = bodyMode,
            bodyPattern = bodyPattern,
            bodyCaseSensitive = bodyCaseSensitive,
            createdAt = createdAt
        )
    }
}
