package com.moez.QKSMS.feature.blocking.editor

import com.moez.QKSMS.common.base.QkViewContract
import com.moez.QKSMS.model.FilterMode
import io.reactivex.Observable

interface FilterRuleEditorView : QkViewContract<FilterRuleEditorState> {

    val tabClicksIntent: Observable<EditorTab>
    val patternChangedIntent: Observable<String>
    val modeClicksIntent: Observable<Unit>
    val modeSelectedIntent: Observable<FilterMode>
    val caseToggleIntent: Observable<Unit>
    val optionsItemIntent: Observable<Int>
    val contactPickedIntent: Observable<String>

    fun showModePicker(current: FilterMode)
    fun setPatternText(text: String)
    fun showSavedAndClose()
    fun showDeletedAndClose()

}
