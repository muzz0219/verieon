package com.mozammil.verieon.data.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** fix/account-system: account JSON codec round-trip + corruption tolerance. */
class AccountCodecTest {

    @Test
    fun `encode then decode round-trips every field`() {
        val account = Account(
            id = "id-1",
            displayName = "Test User",
            email = "test@example.com",
            avatarUrl = "https://example.com/a.jpg",
            authMethod = AuthMethod.GOOGLE,
            status = AccountStatus.VERIFIED,
            createdAtMs = 1700000000000L,
            accessToken = "ya29.token",
            refreshToken = "1//refresh",
            accessTokenExpiresAtMs = 1700003600000L,
            cookie = "SAPISID=x; SID=y",
            cookieSapisid = "x",
            cookieVisitorData = "visitor",
        )
        val decoded = Account.decodeList(Account.encodeList(listOf(account)))
        assertEquals(listOf(account), decoded)
    }

    @Test
    fun `decode skips a corrupt entry instead of failing`() {
        val good = Account(
            id = "id-2",
            displayName = "Good",
            email = "",
            avatarUrl = "",
            authMethod = AuthMethod.TOKEN,
            status = AccountStatus.UNVERIFIED,
            createdAtMs = 1L,
        )
        val raw = "[{\"id\":\"\"}," + Account.encodeList(listOf(good)).trim('[', ']') + "]"
        val decoded = Account.decodeList(raw)
        assertEquals(listOf(good), decoded)
    }

    @Test
    fun `decode of blank or garbage returns empty`() {
        assertTrue(Account.decodeList(null).isEmpty())
        assertTrue(Account.decodeList("").isEmpty())
        assertTrue(Account.decodeList("not json").isEmpty())
    }

    @Test
    fun `google token expiry flag follows the stored expiry`() {
        val base = Account(
            id = "id-3",
            displayName = "G",
            email = "",
            avatarUrl = "",
            authMethod = AuthMethod.GOOGLE,
            status = AccountStatus.VERIFIED,
            createdAtMs = 1L,
            accessToken = "tok",
            accessTokenExpiresAtMs = System.currentTimeMillis() - 1_000L,
        )
        assertTrue(base.googleTokenExpired)
        assertTrue(!base.copy(accessTokenExpiresAtMs = System.currentTimeMillis() + 60_000L).googleTokenExpired)
        assertTrue(!base.copy(authMethod = AuthMethod.TOKEN).googleTokenExpired)
    }
}
