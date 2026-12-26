package com.moez.QKSMS.feature.blocking

import android.content.Intent
import android.os.Bundle
import com.bluelinelabs.conductor.Conductor
import com.bluelinelabs.conductor.Router
import com.bluelinelabs.conductor.RouterTransaction
import com.moez.QKSMS.R
import com.moez.QKSMS.common.base.QkThemedActivity
import com.moez.QKSMS.common.util.BlockedNotificationHelper
import com.moez.QKSMS.common.util.extensions.resolveThemeAttribute
import dagger.android.AndroidInjection
import kotlinx.android.synthetic.main.blocking_activity.*

class BlockingActivity : QkThemedActivity() {

    private lateinit var router: Router

    override fun onCreate(savedInstanceState: Bundle?) {
        AndroidInjection.inject(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.blocking_activity)
        toolbar.popupTheme = resolveThemeAttribute(R.attr.blockingPopupTheme, R.style.BlockingPopupTheme)

        val initialBlockedId = intent.getLongExtra(BlockedNotificationHelper.EXTRA_BLOCKED_MESSAGE_ID, -1L)
        router = Conductor.attachRouter(this, container, savedInstanceState)
        if (!router.hasRootController()) {
            router.setRoot(RouterTransaction.with(BlockingController(initialBlockedId)))
        } else if (initialBlockedId > 0L) {
            handleOpenBlockedMessage(initialBlockedId)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val blockedId = intent.getLongExtra(BlockedNotificationHelper.EXTRA_BLOCKED_MESSAGE_ID, -1L)
        if (blockedId > 0L) {
            handleOpenBlockedMessage(blockedId)
        }
    }

    private fun handleOpenBlockedMessage(blockedMessageId: Long) {
        val root = router.backstack.firstOrNull()?.controller() as? BlockingController
        if (root != null) {
            router.popToRoot()
            root.openBlockedMessageById(blockedMessageId)
        } else {
            router.setRoot(RouterTransaction.with(BlockingController(blockedMessageId)))
        }
    }

    override fun getColoredMenuItems(): List<Int> {
        return listOf(R.id.save)
    }

    override fun onBackPressed() {
        if (!router.handleBack()) {
            super.onBackPressed()
        }
    }

}
