package com.moez.QKSMS.feature.blocking.sandbox

import com.moez.QKSMS.common.base.QkViewContract
import com.moez.QKSMS.model.FilterAction
import io.reactivex.Observable

interface FilterSandboxView : QkViewContract<FilterSandboxState> {

    val senderChangedIntent: Observable<String>
    val bodyChangedIntent: Observable<String>
    val matchedRuleClicksIntent: Observable<Unit>

    fun openRuleEditor(ruleId: Long, action: FilterAction)

}
