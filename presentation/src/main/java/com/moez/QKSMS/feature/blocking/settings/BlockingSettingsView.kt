package com.moez.QKSMS.feature.blocking.settings

import com.moez.QKSMS.common.base.QkViewContract
import io.reactivex.Observable

interface BlockingSettingsView : QkViewContract<BlockingSettingsState> {

    val blockingEnabledClicks: Observable<Unit>
    val whitelistContactsClicks: Observable<Unit>
    val dropClicks: Observable<Unit>
    val blockedNotificationsClicks: Observable<Unit>
    val notificationChannelClicks: Observable<Unit>
    val importRulesClicks: Observable<Unit>
    val exportRulesClicks: Observable<Unit>

    fun requestContactsPermission()
    fun launchImport()
    fun launchExport()

}
