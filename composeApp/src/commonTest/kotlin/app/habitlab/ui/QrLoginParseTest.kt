package app.habitlab.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QrLoginParseTest {
    private val code = "hlq_" + "A".repeat(43)
    private val url = "http://192.168.0.8:8788"

    @Test
    fun desktopPayloadParses() {
        val payload = parseQrLoginPayload("""{"v":1,"url":"$url","code":"$code"}""")
        assertEquals(QrLoginPayload(url, code), payload)
    }

    @Test
    fun wrongVersionSchemeAndCodeAreRejected() {
        assertNull(parseQrLoginPayload("""{"v":2,"url":"$url","code":"$code"}"""))
        assertNull(parseQrLoginPayload("""{"v":"1","url":"$url","code":"$code"}"""))
        assertNull(parseQrLoginPayload("""{"v":1,"url":"ftp://example.com","code":"$code"}"""))
        assertNull(parseQrLoginPayload("""{"v":1,"url":"$url","code":"hl_abc"}"""))
        assertNull(parseQrLoginPayload("not json"))
        assertNull(parseQrLoginPayload("""["v","url","code"]"""))
        assertNull(parseQrLoginPayload("""{"v":1,"url":"$url"}"""))
    }

    @Test
    fun onlyServerOriginsAreAcceptedFromTheCamera() {
        val cases = listOf("https://", "https://user@example.org", "$url/path", "$url?next", "$url#fragment", "http://a b")
        for (invalid in cases) {
            assertNull(parseQrLoginPayload("""{"v":1,"url":"$invalid","code":"$code"}"""), invalid)
        }
    }

    @Test
    fun httpsPayloadParses() {
        val payload = parseQrLoginPayload("""{"v":1,"url":"https://habits.example.com","code":"$code"}""")
        assertEquals(QrLoginPayload("https://habits.example.com", code), payload)
    }

    @Test
    fun trailingSlashAndSurroundingSpacesAreTrimmed() {
        val payload = parseQrLoginPayload("""{"v":1,"url":"$url/","code":"  $code  "}""")
        assertEquals(QrLoginPayload(url, code), payload)
    }
}
