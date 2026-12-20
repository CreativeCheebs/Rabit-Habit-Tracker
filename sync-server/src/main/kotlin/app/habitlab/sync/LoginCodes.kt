package app.habitlab.sync

import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.sql.DriverManager
import java.util.Base64

data class CreatedLoginCode(val code: String, val expiresAt: Long)

/** Thrown when an account already holds the maximum number of live login codes. */
class TooManyLoginCodesException : IllegalStateException("Too many active login codes. Wait for one to expire.")

/**
 * Single-use login codes for QR sign-in: the desktop web app shows a QR
 * carrying one of these codes and the phone swaps it for a login session.
 * Only code hashes are stored; codes are random 256-bit values, expire after
 * [LIFETIME_MS], and burn on first successful claim.
 */
class LoginCodeStore(private val dataDir: File, private val now: () -> Long = System::currentTimeMillis) {
    companion object {
        const val LIFETIME_MS = 5L * 60 * 1000
        const val MAX_ACTIVE_PER_ACCOUNT = 10
        private const val PREFIX = "hlq_"
        private val FORMAT = Regex("hlq_[A-Za-z0-9_-]{43}")
    }

    private val random = SecureRandom()

    private fun open(): java.sql.Connection {
        check(dataDir.exists() || dataDir.mkdirs()) { "Cannot create data directory" }
        return DriverManager.getConnection("jdbc:sqlite:${File(dataDir, "accounts.sqlite").absolutePath}").also { db ->
            db.createStatement().use { st ->
                st.execute("PRAGMA busy_timeout = 5000")
                st.execute("CREATE TABLE IF NOT EXISTS login_code (code_hash BLOB PRIMARY KEY, account TEXT NOT NULL, created_at INTEGER NOT NULL, expires_at INTEGER NOT NULL)")
                st.execute("CREATE INDEX IF NOT EXISTS login_code_account ON login_code(account)")
            }
        }
    }

    private fun digest(code: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(code.toByteArray(Charsets.UTF_8))

    fun isValidFormat(code: String): Boolean = code.matches(FORMAT)

    fun create(account: String): CreatedLoginCode {
        val at = now()
        open().use { db ->
            db.prepareStatement("DELETE FROM login_code WHERE expires_at <= ?").use { ps ->
                ps.setLong(1, at)
                ps.executeUpdate()
            }
            val active =
                db.prepareStatement("SELECT COUNT(*) FROM login_code WHERE account = ?").use { ps ->
                    ps.setString(1, account)
                    ps.executeQuery().use { rs ->
                        rs.next()
                        rs.getInt(1)
                    }
                }
            if (active >= MAX_ACTIVE_PER_ACCOUNT) throw TooManyLoginCodesException()
            repeat(5) {
                val code = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))
                try {
                    db.prepareStatement("INSERT INTO login_code(code_hash, account, created_at, expires_at) VALUES (?, ?, ?, ?)").use { ps ->
                        ps.setBytes(1, digest(code))
                        ps.setString(2, account)
                        ps.setLong(3, at)
                        ps.setLong(4, at + LIFETIME_MS)
                        ps.executeUpdate()
                    }
                    return CreatedLoginCode(code, at + LIFETIME_MS)
                } catch (_: java.sql.SQLException) {
                    // Hash collision; mint another code.
                }
            }
            error("Could not create a login code")
        }
    }

    /**
     * Returns the account and burns the code, or null when the code is
     * unknown or expired. The burn is a single atomic statement, so two
     * concurrent claims of one code yield exactly one winner. Failed guesses
     * never extend storage.
     */
    fun claim(code: String): String? {
        if (!isValidFormat(code)) return null
        val at = now()
        return open().use { db ->
            val account =
                db.prepareStatement("DELETE FROM login_code WHERE code_hash = ? AND expires_at > ? RETURNING account").use { ps ->
                    ps.setBytes(1, digest(code))
                    ps.setLong(2, at)
                    ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
                }
            if (account == null) {
                db.prepareStatement("DELETE FROM login_code WHERE expires_at <= ?").use { ps ->
                    ps.setLong(1, at)
                    ps.executeUpdate()
                }
            }
            account
        }
    }
}
