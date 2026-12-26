package com.moez.QKSMS.interactor

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.f2prateek.rx.preferences2.RxSharedPreferences
import com.moez.QKSMS.blocking.FilterRuleSerializer
import com.moez.QKSMS.manager.PermissionManager
import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterMode
import com.moez.QKSMS.model.FilterRule
import com.moez.QKSMS.repository.ContactRepository
import com.moez.QKSMS.repository.FilterRuleRepository
import com.moez.QKSMS.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.ArgumentMatchers.anyBoolean
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.nullable
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class ImportExportFilterRulesTest {

    private fun createPreferences(): Preferences {
        val context = mock(Context::class.java)
        val pm = mock(PackageManager::class.java)
        `when`(context.packageName).thenReturn("com.entr0pia.RLSMS")
        `when`(context.packageManager).thenReturn(pm)
        `when`(pm.getPackageInfo(anyString(), anyInt())).thenReturn(PackageInfo().apply { versionCode = 1 })

        val sharedPrefs = mock(SharedPreferences::class.java)
        `when`(sharedPrefs.getBoolean(anyString(), anyBoolean())).thenAnswer { it.arguments[1] }
        `when`(sharedPrefs.getInt(anyString(), anyInt())).thenAnswer { it.arguments[1] }
        `when`(sharedPrefs.getString(anyString(), nullable(String::class.java))).thenAnswer { it.arguments[1] }
        `when`(sharedPrefs.contains(anyString())).thenReturn(false)

        return Preferences(context, RxSharedPreferences.create(sharedPrefs), sharedPrefs)
    }

    @Test
    fun `import filters invalid rules and merges by default`() {
        val repo = mock(FilterRuleRepository::class.java)
        val serializer = mock(FilterRuleSerializer::class.java)
        val evaluator = EvaluateSmsFilter(
            repo,
            mock(ContactRepository::class.java),
            mock(PermissionManager::class.java),
            createPreferences()
        )

        val valid = FilterRule(
            id = 1L,
            action = FilterAction.BLOCK.value,
            senderMode = FilterMode.PREFIX.value,
            senderPattern = "1069"
        )
        val invalid = FilterRule(id = 2L, action = FilterAction.BLOCK.value)

        `when`(serializer.deserialize("{json}")).thenReturn(listOf(valid, invalid))
        `when`(repo.mergeRules(listOf(valid))).thenReturn(
            FilterRuleRepository.MergeResult(importedCount = 1, skippedCount = 0, totalCount = 1)
        )

        val importer = ImportFilterRules(repo, serializer, evaluator)
        val result = importer.import("{json}", overwrite = false).blockingGet()

        assertEquals(FilterRuleRepository.MergeResult(1, 0, 1), result)
        verify(repo).mergeRules(listOf(valid))
    }

    @Test
    fun `import overwrite replaces all valid rules`() {
        val repo = mock(FilterRuleRepository::class.java)
        val serializer = mock(FilterRuleSerializer::class.java)
        val evaluator = EvaluateSmsFilter(
            repo,
            mock(ContactRepository::class.java),
            mock(PermissionManager::class.java),
            createPreferences()
        )

        val valid = FilterRule(
            id = 1L,
            action = FilterAction.ALLOW.value,
            bodyMode = FilterMode.CONTAINS.value,
            bodyPattern = "验证码"
        )
        `when`(serializer.deserialize("{json}")).thenReturn(listOf(valid))
        `when`(repo.replaceAllRules(listOf(valid))).thenReturn(listOf(valid))

        val importer = ImportFilterRules(repo, serializer, evaluator)
        val result = importer.import("{json}", overwrite = true).blockingGet()

        assertEquals(FilterRuleRepository.MergeResult(1, 0, 1), result)
        verify(repo).replaceAllRules(listOf(valid))
    }

    @Test
    fun `export serializes all rules snapshot`() {
        val repo = mock(FilterRuleRepository::class.java)
        val serializer = mock(FilterRuleSerializer::class.java)
        val rules = listOf(
            FilterRule(
                id = 1L,
                action = FilterAction.BLOCK.value,
                bodyMode = FilterMode.CONTAINS.value,
                bodyPattern = "贷款"
            )
        )
        `when`(repo.getAllRulesSnapshot()).thenReturn(rules)
        `when`(serializer.serialize(rules)).thenReturn("{\"version\":3}")

        val exporter = ExportFilterRules(repo, serializer)
        assertEquals("{\"version\":3}", exporter.export().blockingGet())
    }
}
