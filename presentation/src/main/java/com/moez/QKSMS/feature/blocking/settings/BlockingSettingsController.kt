package com.moez.QKSMS.feature.blocking.settings

import android.Manifest
import android.content.Context
import android.net.Uri
import android.os.Build
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.app.ActivityCompat
import com.google.android.material.snackbar.Snackbar
import com.jakewharton.rxbinding2.view.clicks
import com.moez.QKSMS.R
import com.moez.QKSMS.common.Navigator
import com.moez.QKSMS.common.base.QkController
import com.moez.QKSMS.common.util.extensions.animateLayoutChanges
import com.moez.QKSMS.feature.blocking.FilterRuleBackupHelper
import com.moez.QKSMS.injection.appComponent
import io.reactivex.Observable
import io.reactivex.disposables.CompositeDisposable
import kotlinx.android.synthetic.main.blocking_settings_controller.*
import kotlinx.android.synthetic.main.settings_switch_widget.view.*
import javax.inject.Inject

class BlockingSettingsController :
    QkController<BlockingSettingsView, BlockingSettingsState, BlockingSettingsPresenter>(),
    BlockingSettingsView {

    companion object {
        private const val REQUEST_CONTACTS_PERMISSION = 7201
    }

    @Inject lateinit var context: Context
    @Inject lateinit var navigator: Navigator
    @Inject lateinit var backupHelper: FilterRuleBackupHelper
    @Inject override lateinit var presenter: BlockingSettingsPresenter

    override val blockingEnabledClicks: Observable<Unit> by lazy { blockingEnabled.clicks().map { Unit } }
    override val whitelistContactsClicks: Observable<Unit> by lazy { whitelistContacts.clicks().map { Unit } }
    override val dropClicks: Observable<Unit> by lazy { drop.clicks().map { Unit } }
    override val blockedNotificationsClicks: Observable<Unit> by lazy { blockedNotifications.clicks().map { Unit } }
    override val notificationChannelClicks: Observable<Unit> by lazy { notificationChannel.clicks().map { Unit } }
    override val importRulesClicks: Observable<Unit> by lazy { importRules.clicks().map { Unit } }
    override val exportRulesClicks: Observable<Unit> by lazy { exportRules.clicks().map { Unit } }

    private val ioDisposables = CompositeDisposable()
    private var importLauncher: ActivityResultLauncher<Array<String>>? = null
    private var exportLauncher: ActivityResultLauncher<String>? = null

    init {
        appComponent.inject(this)
        retainViewMode = RetainViewMode.RETAIN_DETACH
        layoutRes = R.layout.blocking_settings_controller
    }

    override fun onContextAvailable(context: Context) {
        super.onContextAvailable(context)
        val act = themedActivity ?: return
        importLauncher?.unregister()
        exportLauncher?.unregister()
        importLauncher = act.activityResultRegistry.register(
                "blocking_settings_import",
                ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            val currentActivity = activity ?: return@register
            if (uri != null) {
                backupHelper.showImportModeDialog(currentActivity, uri, ioDisposables) { msg ->
                    view?.let { Snackbar.make(it, msg, Snackbar.LENGTH_SHORT).show() }
                }
            }
        }
        exportLauncher = act.activityResultRegistry.register(
                "blocking_settings_export",
                ActivityResultContracts.CreateDocument()
        ) { uri: Uri? ->
            if (uri != null) {
                backupHelper.performExport(uri, ioDisposables) { msg ->
                    view?.let { Snackbar.make(it, msg, Snackbar.LENGTH_SHORT).show() }
                }
            }
        }
    }

    override fun onViewCreated() {
        super.onViewCreated()
        parent.postDelayed({ parent?.animateLayoutChanges = true }, 100)
    }

    override fun onAttach(view: View) {
        super.onAttach(view)
        presenter.bindIntents(this)
        presenter.refreshPermissions()
        setTitle(R.string.blocking_settings_title)
        showBackButton(true)
    }

    override fun render(state: BlockingSettingsState) {
        blockingEnabled.checkbox.isChecked = state.blockingEnabled
        whitelistContacts.checkbox.isChecked = state.whitelistContacts
        whitelistContacts.isEnabled = state.blockingEnabled
        whitelistContacts.summary = if (state.whitelistContacts && !state.hasContactsPermission) {
            context.getString(R.string.blocking_whitelist_contacts_permission_missing)
        } else {
            context.getString(R.string.blocking_whitelist_contacts_summary)
        }

        drop.checkbox.isChecked = state.dropEnabled
        drop.isEnabled = state.blockingEnabled

        blockedNotifications.checkbox.isChecked = state.blockedNotifications
        blockedNotifications.isEnabled = state.blockingEnabled && !state.dropEnabled

        notificationChannel.isEnabled =
                state.blockingEnabled && !state.dropEnabled && state.blockedNotifications &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
    }

    override fun requestContactsPermission() {
        val act = activity ?: return
        AlertDialog.Builder(act)
                .setTitle(R.string.blocking_whitelist_contacts_title)
                .setMessage(R.string.blocking_whitelist_contacts_permission_missing)
                .setNegativeButton(R.string.button_cancel, null)
                .setNeutralButton(R.string.blocking_action_app_settings) { _, _ ->
                    navigator.showPermissions()
                }
                .setPositiveButton(R.string.blocking_action_grant) { _, _ ->
                    ActivityCompat.requestPermissions(act, arrayOf(Manifest.permission.READ_CONTACTS), REQUEST_CONTACTS_PERMISSION)
                }
                .show()
    }

    override fun launchImport() {
        importLauncher?.launch(FilterRuleBackupHelper.IMPORT_MIME_TYPES)
    }

    override fun launchExport() {
        exportLauncher?.launch(FilterRuleBackupHelper.DEFAULT_EXPORT_FILENAME)
    }

    override fun onDestroy() {
        importLauncher?.unregister()
        exportLauncher?.unregister()
        ioDisposables.clear()
        super.onDestroy()
    }

}
