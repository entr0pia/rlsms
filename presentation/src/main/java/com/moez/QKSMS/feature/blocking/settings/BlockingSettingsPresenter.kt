package com.moez.QKSMS.feature.blocking.settings

import com.moez.QKSMS.common.Navigator
import com.moez.QKSMS.common.base.QkPresenter
import com.moez.QKSMS.manager.PermissionManager
import com.moez.QKSMS.util.Preferences
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import io.reactivex.rxkotlin.plusAssign
import javax.inject.Inject

class BlockingSettingsPresenter @Inject constructor(
    private val navigator: Navigator,
    private val permissionManager: PermissionManager,
    private val prefs: Preferences
) : QkPresenter<BlockingSettingsView, BlockingSettingsState>(BlockingSettingsState(
        blockingEnabled = prefs.blockingEnabled.get(),
        whitelistContacts = prefs.whitelistContacts.get(),
        hasContactsPermission = permissionManager.hasContacts(),
        dropEnabled = prefs.drop.get(),
        blockedNotifications = prefs.blockedNotifications.get()
)) {

    init {
        disposables += prefs.blockingEnabled.asObservable()
                .subscribe { enabled -> newState { copy(blockingEnabled = enabled) } }

        disposables += prefs.whitelistContacts.asObservable()
                .subscribe { enabled ->
                    newState {
                        copy(
                                whitelistContacts = enabled,
                                hasContactsPermission = permissionManager.hasContacts()
                        )
                    }
                }

        disposables += prefs.drop.asObservable()
                .subscribe { enabled -> newState { copy(dropEnabled = enabled) } }

        disposables += prefs.blockedNotifications.asObservable()
                .subscribe { enabled -> newState { copy(blockedNotifications = enabled) } }
    }

    fun refreshPermissions() {
        newState { copy(hasContactsPermission = permissionManager.hasContacts()) }
    }

    override fun bindIntents(view: BlockingSettingsView) {
        super.bindIntents(view)

        view.blockingEnabledClicks
                .autoDisposable(view.scope())
                .subscribe { prefs.blockingEnabled.set(!prefs.blockingEnabled.get()) }

        view.whitelistContactsClicks
                .autoDisposable(view.scope())
                .subscribe {
                    val next = !prefs.whitelistContacts.get()
                    prefs.whitelistContacts.set(next)
                    if (next && !permissionManager.hasContacts()) {
                        view.requestContactsPermission()
                    }
                }

        view.dropClicks
                .autoDisposable(view.scope())
                .subscribe { prefs.drop.set(!prefs.drop.get()) }

        view.blockedNotificationsClicks
                .autoDisposable(view.scope())
                .subscribe { prefs.blockedNotifications.set(!prefs.blockedNotifications.get()) }

        view.notificationChannelClicks
                .autoDisposable(view.scope())
                .subscribe { navigator.showBlockedNotificationChannel() }

        view.importRulesClicks
                .autoDisposable(view.scope())
                .subscribe { view.launchImport() }

        view.exportRulesClicks
                .autoDisposable(view.scope())
                .subscribe { view.launchExport() }
    }

}
