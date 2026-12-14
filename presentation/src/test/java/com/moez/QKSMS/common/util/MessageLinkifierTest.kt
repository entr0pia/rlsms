/*
 * Copyright (C) 2026 RLSMS Contributors
 *
 * This file is part of RLSMS.
 *
 * RLSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * RLSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with RLSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.moez.QKSMS.common.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageLinkifierTest {

    @Test
    fun extractsShortUrlAdjacentToChineseCharacters() {
        val text = "【京东健康】体检须知：静脉采血项目截止时间为上午10:30，" +
                "新用户可参与0.01元加项活动，详情请查看3.cn/1-1SrhFSd"

        val matches = MessageLinkifier.extractWebUrls(text)

        assertEquals(1, matches.size)
        val match = matches[0]
        assertEquals("3.cn/1-1SrhFSd", text.substring(match.start, match.end))
        assertEquals("http://3.cn/1-1SrhFSd", match.url)
    }

    @Test
    fun extractsShortUrlOnNewLineWithLeadingHyphenInPath() {
        val text = "【京东健康】尊敬的客户您好！体检报告已生成，请点击\n3.cn/-11SLu20p\n您可以查看体检报告。"

        val matches = MessageLinkifier.extractWebUrls(text)

        assertEquals(1, matches.size)
        val match = matches[0]
        assertEquals("3.cn/-11SLu20p", text.substring(match.start, match.end))
        assertEquals("http://3.cn/-11SLu20p", match.url)
    }

    @Test
    fun extractsProtocolUrlsAdjacentToChineseCharacters() {
        val text = "请访问https://3.cn/1-1SrhFSd或http://www.example.com/a?b=1&c=2#top查看详情"

        val matches = MessageLinkifier.extractWebUrls(text)

        assertEquals(2, matches.size)
        assertEquals("https://3.cn/1-1SrhFSd", text.substring(matches[0].start, matches[0].end))
        assertEquals("https://3.cn/1-1SrhFSd", matches[0].url)
        assertEquals("http://www.example.com/a?b=1&c=2#top", text.substring(matches[1].start, matches[1].end))
        assertEquals("http://www.example.com/a?b=1&c=2#top", matches[1].url)
    }

    @Test
    fun ignoresDecimalsTimesFilenamesAndEmailDomains() {
        val text = "上午10:30消费0.01元，版本号v2.1.0，附件report.pdf和photo.jpg，联系support@3.cn。"

        val matches = MessageLinkifier.extractWebUrls(text)

        assertTrue(matches.isEmpty())
    }

    @Test
    fun trimsTrailingPunctuationWhilePreservingBalancedParentheses() {
        val text = "详情见(https://en.wikipedia.org/wiki/Android_(operating_system))." +
                "以及www.jd.com/promo?id=1。"

        val matches = MessageLinkifier.extractWebUrls(text)

        assertEquals(2, matches.size)
        assertEquals(
            "https://en.wikipedia.org/wiki/Android_(operating_system)",
            text.substring(matches[0].start, matches[0].end)
        )
        assertEquals("www.jd.com/promo?id=1", text.substring(matches[1].start, matches[1].end))
        assertEquals("http://www.jd.com/promo?id=1", matches[1].url)
    }

    @Test
    fun extractsIpAddressAndModernTldUrls() {
        val text = "后台192.168.1.1:8080/login或活动页m.jd.shop/deal"

        val matches = MessageLinkifier.extractWebUrls(text)

        assertEquals(2, matches.size)
        assertEquals("http://192.168.1.1:8080/login", matches[0].url)
        assertEquals("http://m.jd.shop/deal", matches[1].url)
    }

    @Test
    fun respectsDomainBoundaries() {
        assertTrue(MessageLinkifier.extractWebUrls("bar_t.cn/123 foo@3.cn/abc foo/3.cn").isEmpty())

        val matches = MessageLinkifier.extractWebUrls("访问foo3.cn/abc")
        assertEquals(1, matches.size)
        assertEquals("http://foo3.cn/abc", matches[0].url)
    }
}
