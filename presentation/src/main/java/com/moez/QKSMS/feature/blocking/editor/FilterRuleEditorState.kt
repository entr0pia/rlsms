package com.moez.QKSMS.feature.blocking.editor

import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterMode

enum class EditorTab {
    SENDER, BODY
}

data class FilterRuleEditorState(
    val themeColor: Int = 0,
    val ruleId: Long? = null,
    val action: FilterAction = FilterAction.BLOCK,
    val activeTab: EditorTab = EditorTab.SENDER,
    val senderMode: FilterMode = FilterMode.CONTAINS,
    val senderPattern: String = "",
    val senderCaseSensitive: Boolean = false,
    val bodyMode: FilterMode = FilterMode.CONTAINS,
    val bodyPattern: String = "",
    val bodyCaseSensitive: Boolean = false,
    val errorMessage: String? = null
)
