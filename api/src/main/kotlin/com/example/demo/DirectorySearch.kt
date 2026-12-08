package com.example.demo

import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import java.util.Locale
import java.util.UUID

private const val MAX_DIRECTORY_PAGE_SIZE = 100

/** Validates bounded pagination before constructing a database request. */
fun directoryPage(page: Int, size: Int): PageRequest {
    if (page < 0 || size !in 1..MAX_DIRECTORY_PAGE_SIZE || page.toLong() * size > Int.MAX_VALUE) {
        throw ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "Invalid pagination: page must be nonnegative, size 1..100, and offset within integer range.",
        )
    }
    return PageRequest.of(page, size, Sort.by("id"))
}

internal data class DirectorySearchTerm(val pattern: String, val id: UUID?)

/** Prepares a literal LIKE pattern and an optional exact UUID match. */
internal fun directorySearchTerm(query: String): DirectorySearchTerm {
    val term = query.trim().lowercase(Locale.ROOT)
    val pattern = "%${term.replace("!", "!!").replace("%", "!%").replace("_", "!_")}%"
    val id = runCatching { UUID.fromString(term) }.getOrNull()
    return DirectorySearchTerm(pattern, id)
}

/** Builds literal substring predicates and an optional exact UUID match without raw SQL. */
fun <T : Any> directorySearch(query: String, vararg fields: String): Specification<T> {
    val (pattern, id) = directorySearchTerm(query)
    return Specification { root, _, builder ->
        val matches = fields.map { field ->
            builder.like(builder.lower(root.get<String>(field)), pattern, '!')
        }.toMutableList()
        if (id != null) matches.add(builder.equal(root.get<UUID>("id"), id))
        matches.fold(builder.disjunction()) { combined, match -> builder.or(combined, match) }
    }
}
