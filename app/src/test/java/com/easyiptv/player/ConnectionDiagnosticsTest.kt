package com.easyiptv.player

import org.junit.Assert.*
import org.junit.Test

class ConnectionDiagnosticsTest {
    @Test fun originStripsAllCredentialsAndPaths() {
        assertEquals("http://example.com:8080", diagnosticTarget("http://user:secret@example.com:8080/get.php?username=abc&password=def")?.origin)
        assertEquals("https://example.com:443", diagnosticTarget("example.com")?.origin)
        assertEquals("http://192.0.2.1:80", diagnosticTarget("192.0.2.1", "http")?.origin)
        assertEquals("https://[2001:db8::1]:443", diagnosticTarget("https://[2001:db8::1]/anything")?.origin)
    }
    @Test fun rejectsInvalidTargets() {
        listOf("", "file:///etc/passwd", "https://", "https://a.com:99999", "https://a.com:0", "https://a b.com", "-c").forEach {
            assertNull(it, diagnosticTarget(it))
        }
    }
    @Test fun httpResponsesAreSeparateFromConnectionFailures() {
        val summary = DiagnosticHttpSummary(listOf(403, 200, null)).describe()
        assertTrue(summary.contains("No response: 1/3"))
        assertTrue(summary.contains("403"))
        assertTrue(summary.contains("200"))
    }
    @Test fun summarySeparatesUnavailableFromLossAndAvoidsInventingJitter() {
        val summary = DiagnosticSummary(listOf(DiagnosticSample(10.0), DiagnosticSample(14.0), DiagnosticSample(null), DiagnosticSample(null, false)))
        assertEquals(3, summary.attempted)
        assertEquals(1, summary.failed)
        assertEquals(4.0, summary.jitter!!, 0.001)
        assertTrue(summary.describe(true).contains("33.3%"))
        assertTrue(summary.describe(false).contains("TCP failures"))
        assertNull(DiagnosticSummary(listOf(DiagnosticSample(1.0), DiagnosticSample(null), DiagnosticSample(5.0))).jitter)
    }
}
