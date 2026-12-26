package com.moez.QKSMS.interactor

import com.moez.QKSMS.blocking.PatternValidationError
import com.moez.QKSMS.blocking.SmsFilterEngine
import com.moez.QKSMS.manager.PermissionManager
import com.moez.QKSMS.model.FilterMode
import com.moez.QKSMS.model.FilterResult
import com.moez.QKSMS.repository.ContactRepository
import com.moez.QKSMS.repository.FilterRuleRepository
import com.moez.QKSMS.util.Preferences
import io.reactivex.Flowable
import io.reactivex.Single
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EvaluateSmsFilter @Inject constructor(
    private val filterRuleRepo: FilterRuleRepository,
    private val contactRepo: ContactRepository,
    private val permissionManager: PermissionManager,
    private val prefs: Preferences
) : Interactor<EvaluateSmsFilter.Params>() {

    data class Params(val address: String, val body: String)

    private val engine = SmsFilterEngine(
        defaultPhoneComparator = filterRuleRepo::comparePhoneNumbers,
        logger = { message, error ->
            if (error != null) Timber.w(error, message) else Timber.w(message)
        }
    )

    override fun buildObservable(params: Params): Flowable<*> {
        return evaluateSingle(params.address, params.body).toFlowable()
    }

    fun evaluateSingle(address: String, body: String): Single<FilterResult> {
        return Single.fromCallable { evaluate(address, body) }
    }

    fun evaluate(address: String, body: String): FilterResult {
        val blockingEnabled = prefs.blockingEnabled.get()
        if (!blockingEnabled) {
            return FilterResult.Allow(FilterResult.AllowReason.ENGINE_DISABLED)
        }

        val whitelistContacts = prefs.whitelistContacts.get()
        val isContact = if (whitelistContacts) {
            isKnownContact(address)
        } else {
            false
        }

        if (whitelistContacts && isContact) {
            return FilterResult.Allow(FilterResult.AllowReason.CONTACT_WHITELIST)
        }

        // Read version before snapshot so concurrent updates cannot poison the cache with stale rules.
        val version = filterRuleRepo.getRulesVersion()
        val rules = filterRuleRepo.getEnabledRulesSnapshot()

        return engine.evaluate(
            sender = address,
            body = body,
            isContact = isContact,
            whitelistContacts = whitelistContacts,
            blockingEnabled = blockingEnabled,
            rules = rules,
            rulesVersion = version,
            phoneNumberComparator = filterRuleRepo::comparePhoneNumbers
        )
    }

    fun invalidateCache() {
        engine.invalidateCache()
    }

    fun validatePatternError(mode: FilterMode, pattern: String): PatternValidationError? {
        return engine.validatePatternError(mode, pattern)
    }

    fun validatePattern(mode: FilterMode, pattern: String): String? {
        return engine.validatePattern(mode, pattern)
    }

    private fun isKnownContact(address: String): Boolean {
        if (address.isBlank() || !permissionManager.hasContacts()) {
            return false
        }
        return try {
            contactRepo.findContactUri(address).blockingGet()
            true
        } catch (e: SecurityException) {
            Timber.w(e, "Missing contacts permission when checking whitelist")
            false
        } catch (_: NoSuchElementException) {
            false
        } catch (e: Exception) {
            Timber.w(e, "Failed to query contact whitelist for address")
            false
        }
    }
}
