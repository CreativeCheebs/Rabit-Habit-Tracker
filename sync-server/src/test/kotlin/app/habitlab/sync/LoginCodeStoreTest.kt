package app.habitlab.sync

import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LoginCodeStoreTest {
    @Test fun claimIsSingleUseAccountScopedAndHashed() {
        val dir = Files.createTempDirectory("habitlab-qr-").toFile()
        try {
            var time = 1_000L
            val store = LoginCodeStore(dir) { time }
            assertFalse(store.isValidFormat("hl_abc"))
            assertNull(store.claim("hlq_" + "Z".repeat(43)), "unknown codes claim nothing")
            val created = store.create("alice")
            assertTrue(store.isValidFormat(created.code))
            assertEquals(1_000L + LoginCodeStore.LIFETIME_MS, created.expiresAt)
            DriverManager.getConnection("jdbc:sqlite:${dir.resolve("accounts.sqlite").absolutePath}").use { db ->
                db.createStatement().use { st ->
                    st.executeQuery("SELECT code_hash, account FROM login_code").use { rs ->
                        assertTrue(rs.next(), "the live code is stored")
                        val expected = java.security.MessageDigest.getInstance("SHA-256").digest(created.code.toByteArray())
                        assertTrue(rs.getBytes(1).contentEquals(expected), "only the hash is stored, never the code")
                        assertFalse(rs.getBytes(1).contentEquals(created.code.toByteArray()))
                        assertEquals("alice", rs.getString(2))
                    }
                }
            }
            assertEquals("alice", store.claim(created.code))
            assertNull(store.claim(created.code))
            DriverManager.getConnection("jdbc:sqlite:${dir.resolve("accounts.sqlite").absolutePath}").use { db ->
                db.createStatement().use { st ->
                    st.executeQuery("SELECT code_hash FROM login_code").use { rs ->
                        assertFalse(rs.next(), "used codes leave no rows behind")
                    }
                }
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun concurrentClaimsYieldExactlyOneWinner() {
        val dir = Files.createTempDirectory("habitlab-qr-").toFile()
        try {
            val store = LoginCodeStore(dir)
            val created = store.create("alice")
            val results = java.util.Collections.synchronizedList(mutableListOf<String?>())
            val first = Thread { results.add(store.claim(created.code)) }
            val second = Thread { results.add(store.claim(created.code)) }
            first.start()
            second.start()
            first.join(10_000)
            second.join(10_000)
            assertEquals(2, results.size)
            assertEquals(1, results.count { it == "alice" })
            assertEquals(1, results.count { it == null })
        } finally { dir.deleteRecursively() }
    }

    @Test fun expiredCodesAreRejectedAndPruned() {
        val dir = Files.createTempDirectory("habitlab-qr-").toFile()
        try {
            var time = 1_000L
            val store = LoginCodeStore(dir) { time }
            val created = store.create("alice")
            time += LoginCodeStore.LIFETIME_MS
            assertNull(store.claim(created.code))
            DriverManager.getConnection("jdbc:sqlite:${dir.resolve("accounts.sqlite").absolutePath}").use { db ->
                db.createStatement().use { st ->
                    st.executeQuery("SELECT COUNT(*) FROM login_code").use { rs ->
                        rs.next()
                        assertEquals(0, rs.getInt(1), "expired codes are pruned on claim")
                    }
                }
            }
            assertFailsWith<TooManyLoginCodesException> {
                repeat(LoginCodeStore.MAX_ACTIVE_PER_ACCOUNT + 1) { store.create("alice") }
            }
        } finally { dir.deleteRecursively() }
    }
}
