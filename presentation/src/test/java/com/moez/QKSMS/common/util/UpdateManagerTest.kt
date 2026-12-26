package com.moez.QKSMS.common.util

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateManagerTest {

    private val sampleMarkdown = """
        ### 更新日志

        - 修复点击正文类型拦截规则进入编辑页时未带入规则内容的问题
        - 优化规则编辑页输入模式切换逻辑

        ### Changelog

        - Fix body-only blocking rules not pre-filling text when opening the rule editor
        - Preserve input padding and bubble tint


        **Full Changelog**: https://github.com/entr0pia/rlsms/compare/v3.12.1...v3.12.2
    """.trimIndent()

    @Test
    fun formatChangelogSelectsChineseSectionAndStripsFooter() {
        val result = UpdateManager.formatChangelog(sampleMarkdown, preferChinese = true)
        assertEquals(
            "• 修复点击正文类型拦截规则进入编辑页时未带入规则内容的问题\n• 优化规则编辑页输入模式切换逻辑",
            result
        )
    }

    @Test
    fun formatChangelogSelectsEnglishSectionAndStripsFooter() {
        val result = UpdateManager.formatChangelog(sampleMarkdown, preferChinese = false)
        assertEquals(
            "• Fix body-only blocking rules not pre-filling text when opening the rule editor\n• Preserve input padding and bubble tint",
            result
        )
    }

    @Test
    fun parseReleaseNotesFromHtmlExtractsAndDecodesMarkdownBody() {
        val html = """
            <div class="Box-body">
              <div data-pjax="true" data-test-selector="body-content" data-view-component="true" class="markdown-body tmp-my-3"><h3>更新日志</h3>
            <ul>
            <li>修复 &amp; 优化「规则测试」</li>
            </ul>
            <h3>Changelog</h3>
            <ul>
            <li>Fix &#39;body&#39; rule prefill</li>
            </ul>
            <p><strong>Full Changelog</strong>: <a class="commit-link" href="https://github.com/entr0pia/rlsms/compare/v3.12.1...v3.12.2"><tt>v3.12.1...v3.12.2</tt></a></p></div>
            </div>
        """.trimIndent()

        val raw = UpdateManager.parseReleaseNotesFromHtml(html)
        assertEquals("• 修复 & 优化「规则测试」", UpdateManager.formatChangelog(raw, preferChinese = true))
        assertEquals("• Fix 'body' rule prefill", UpdateManager.formatChangelog(raw, preferChinese = false))
    }

    @Test
    fun formatChangelogHandlesLegacyNotesWithoutBilingualHeadings() {
        val legacy = "- Improve MMS\n\n**Full Changelog**: https://github.com/entr0pia/rlsms/compare/v3.12.0...v3.12.1"
        assertEquals("• Improve MMS", UpdateManager.formatChangelog(legacy, preferChinese = true))
    }

    @Test
    fun parseReleaseNotesFromHtmlReturnsEmptyWhenMissing() {
        assertEquals("", UpdateManager.parseReleaseNotesFromHtml("<html><body>no notes</body></html>"))
    }
}
