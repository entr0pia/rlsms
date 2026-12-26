package com.moez.QKSMS.feature.blocking

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.view.View
import androidx.appcompat.app.AlertDialog
import com.moez.QKSMS.R
import com.moez.QKSMS.common.util.extensions.makeToast
import com.moez.QKSMS.interactor.ExportFilterRules
import com.moez.QKSMS.interactor.ImportFilterRules
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.rxkotlin.plusAssign
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import javax.inject.Inject

class FilterRuleBackupHelper @Inject constructor(
    private val context: Context,
    private val importFilterRules: ImportFilterRules,
    private val exportFilterRules: ExportFilterRules
) {

    companion object {
        const val DEFAULT_EXPORT_FILENAME = "rlsms_filter_rules.nsbak"
        val IMPORT_MIME_TYPES = arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")
    }

    fun showImportModeDialog(
        activity: Activity,
        uri: Uri,
        disposables: CompositeDisposable,
        onComplete: ((String) -> Unit)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return

        AlertDialog.Builder(activity)
                .setTitle(R.string.blocking_import_dialog_title)
                .setMessage(R.string.blocking_import_dialog_message)
                .setNegativeButton(R.string.button_cancel, null)
                .setNeutralButton(R.string.blocking_action_overwrite) { _, _ ->
                    performImport(uri, overwrite = true, disposables = disposables, onComplete = onComplete)
                }
                .setPositiveButton(R.string.blocking_action_merge) { _, _ ->
                    performImport(uri, overwrite = false, disposables = disposables, onComplete = onComplete)
                }
                .show()
    }

    fun performImport(
        uri: Uri,
        overwrite: Boolean,
        disposables: CompositeDisposable,
        onComplete: ((String) -> Unit)? = null
    ) {
        disposables += io.reactivex.Single.fromCallable {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("Cannot open input stream")
        }
                .subscribeOn(Schedulers.io())
                .flatMap { json -> importFilterRules.import(json, overwrite) }
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({ result ->
                    val message = context.getString(
                            R.string.blocking_import_result,
                            result.importedCount,
                            result.skippedCount
                    )
                    if (onComplete != null) onComplete(message) else context.makeToast(message)
                }, { error ->
                    Timber.e(error, "Failed to import filter rules")
                    val message = context.getString(R.string.blocking_import_failed)
                    if (onComplete != null) onComplete(message) else context.makeToast(message)
                })
    }

    fun performExport(
        uri: Uri,
        disposables: CompositeDisposable,
        onComplete: ((String) -> Unit)? = null
    ) {
        disposables += exportFilterRules.export()
                .subscribeOn(Schedulers.io())
                .map { json ->
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                        it.write(json)
                        it.flush()
                    } ?: error("Cannot open output stream")
                }
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe({
                    val message = context.getString(R.string.blocking_export_success)
                    if (onComplete != null) onComplete(message) else context.makeToast(message)
                }, { error ->
                    Timber.e(error, "Failed to export filter rules")
                    val message = context.getString(R.string.blocking_export_failed)
                    if (onComplete != null) onComplete(message) else context.makeToast(message)
                })
    }

}
