package com.moez.QKSMS.feature.blocking

import com.moez.QKSMS.feature.blocking.messages.LegacyConversationItem
import com.moez.QKSMS.model.BlockedMessage
import com.moez.QKSMS.model.FilterRule

data class BlockingState(
    val themeColor: Int = 0,
    val themeTextColor: Int = 0,
    val activeTab: Int = 0,
    val blockedMessages: List<BlockedMessage> = emptyList(),
    val blacklistRules: List<FilterRule> = emptyList(),
    val whitelistRules: List<FilterRule> = emptyList(),
    val legacyConversations: List<LegacyConversationItem> = emptyList(),
    val selectedBlockedIds: List<Long> = emptyList(),
    val legacyExpanded: Boolean = false
)
