package com.moez.QKSMS.model

import io.realm.RealmObject
import io.realm.annotations.Index
import io.realm.annotations.PrimaryKey

open class BlockedMessage(
    @PrimaryKey var id: Long = 0,
    var subId: Int = -1,
    @Index var address: String = "",
    var body: String = "",
    @Index var date: Long = 0,
    var seen: Boolean = false,
    var matchedRuleId: Long? = null,
    var matchedRuleSummary: String? = null
) : RealmObject() {

    fun copy(
        id: Long = this.id,
        subId: Int = this.subId,
        address: String = this.address,
        body: String = this.body,
        date: Long = this.date,
        seen: Boolean = this.seen,
        matchedRuleId: Long? = this.matchedRuleId,
        matchedRuleSummary: String? = this.matchedRuleSummary
    ): BlockedMessage {
        return BlockedMessage(
            id = id,
            subId = subId,
            address = address,
            body = body,
            date = date,
            seen = seen,
            matchedRuleId = matchedRuleId,
            matchedRuleSummary = matchedRuleSummary
        )
    }
}
