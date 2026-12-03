package com.example.demo

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

/** Correlates application responses and logs, including requests rejected by Spring Security. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestLoggingFilter : OncePerRequestFilter() {
    /** Assigns an ID before security checks and logs completion without request secrets. */
    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        // Generate IDs here rather than trusting caller-supplied text in log entries.
        val id = UUID.randomUUID().toString()
        val previous = MDC.get(MDC_KEY)
        val started = System.nanoTime()
        var failed = false
        request.setAttribute(ATTRIBUTE, id)
        response.setHeader(HEADER, id)
        MDC.put(MDC_KEY, id)
        try {
            chain.doFilter(request, response)
        } catch (error: Exception) {
            failed = true
            throw error
        } finally {
            try {
                val path = request.requestURI.replace(UNSAFE_PATH_CHARACTERS, "_").take(512)
                val status = if (failed && response.status < 400) 500 else response.status
                LOG.info("http_request request_id={} method={} path={} status={} duration_ms={}",
                    id, request.method, path, status, (System.nanoTime() - started) / 1_000_000)
            } finally {
                if (previous == null) MDC.remove(MDC_KEY) else MDC.put(MDC_KEY, previous)
            }
        }
    }

    companion object {
        const val HEADER = "X-Request-ID"
        const val ATTRIBUTE = "com.example.demo.request-id"
        const val MDC_KEY = "request_id"
        private val LOG = LoggerFactory.getLogger(RequestLoggingFilter::class.java)
        private val UNSAFE_PATH_CHARACTERS = Regex("[\\p{Cntrl}\\s]")
    }
}
