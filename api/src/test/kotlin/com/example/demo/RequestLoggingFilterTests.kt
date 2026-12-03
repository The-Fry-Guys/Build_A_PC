package com.example.demo

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Checks log privacy, caller-ID rejection, failure handling, and thread-context cleanup. */
class RequestLoggingFilterTests {
    @Test
    fun `request logs exclude secrets and use a generated response ID`() {
        val logger = LoggerFactory.getLogger(RequestLoggingFilter::class.java) as Logger
        val capture = ListAppender<ILoggingEvent>().apply { start() }
        logger.addAppender(capture)
        try {
            val request = MockHttpServletRequest("POST", "/api/v1/auth/google").apply {
                queryString = "code=secret-code&password=secret-password"
                addHeader("Authorization", "Bearer secret-token")
                addHeader("Cookie", "session=secret-cookie")
                addHeader(RequestLoggingFilter.HEADER, "untrusted-id")
                setContent("secret-body".toByteArray())
            }
            val response = MockHttpServletResponse()
            RequestLoggingFilter().doFilter(request, response) { _, _ ->
                assertEquals(response.getHeader(RequestLoggingFilter.HEADER), MDC.get(RequestLoggingFilter.MDC_KEY))
                response.status = 401
            }
            val id = requireNotNull(response.getHeader(RequestLoggingFilter.HEADER))
            UUID.fromString(id)
            assertTrue(id != "untrusted-id")
            val line = capture.list.single().formattedMessage
            assertTrue(line.contains("request_id=$id method=POST path=/api/v1/auth/google status=401"))
            assertTrue(line.contains("duration_ms="))
            for (secret in listOf("secret-code", "secret-password", "secret-token", "secret-cookie", "secret-body", "untrusted-id")) {
                assertFalse(line.contains(secret), secret)
            }
            assertEquals(null, MDC.get(RequestLoggingFilter.MDC_KEY))
        } finally {
            logger.detachAppender(capture)
        }
    }

    @Test
    fun `a failed request is logged once and restores previous thread context`() {
        val logger = LoggerFactory.getLogger(RequestLoggingFilter::class.java) as Logger
        val capture = ListAppender<ILoggingEvent>().apply { start() }
        logger.addAppender(capture)
        MDC.put(RequestLoggingFilter.MDC_KEY, "outer-context")
        try {
            val request = MockHttpServletRequest("GET", "/bad\npath")
            val failure = IllegalStateException("private exception details")
            val thrown = assertThrows<IllegalStateException> {
                RequestLoggingFilter().doFilter(request, MockHttpServletResponse()) { _, _ -> throw failure }
            }
            assertTrue(thrown === failure)
            val line = capture.list.single().formattedMessage
            assertTrue(line.contains("path=/bad_path status=500"))
            assertFalse(line.contains("private exception details"))
            assertFalse(line.contains('\n'))
            assertEquals("outer-context", MDC.get(RequestLoggingFilter.MDC_KEY))
        } finally {
            MDC.remove(RequestLoggingFilter.MDC_KEY)
            logger.detachAppender(capture)
        }
    }
}
