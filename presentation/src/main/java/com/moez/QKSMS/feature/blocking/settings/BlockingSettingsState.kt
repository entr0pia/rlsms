package com.moez.QKSMS.feature.blocking.settings

data class BlockingSettingsState(
    val blockingEnabled: Boolean = true,
    val whitelistContacts: Boolean = false,
    val hasContactsPermission: Boolean = true,
    val dropEnabled: Boolean = false,
    val blockedNotifications: Boolean = true
)
