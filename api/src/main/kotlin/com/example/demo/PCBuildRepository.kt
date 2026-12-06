package com.example.demo

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface PCBuildRepository : JpaRepository<PCBuild, UUID> {
    /** Returns a user's builds whose names contain the requested search text. */
    fun findAllByUserIdAndNameContainingIgnoreCase(userId: UUID, name: String, pageable: Pageable): Page<PCBuild>
    /** Returns a page of builds owned by the specified user. */
    fun findAllByUserId(userId: UUID, pageable: Pageable): Page<PCBuild>
    /** Handles delete By User Id. */
    fun deleteByUserId(userId: UUID)

    @Query(
        """
        SELECT b FROM PCBuild b
        LEFT JOIN User u ON b.userId = u.id
        WHERE :q = ''
           OR LOWER(b.name) LIKE LOWER(CONCAT('%', :q, '%'))
           OR LOWER(COALESCE(u.displayName, '')) LIKE LOWER(CONCAT('%', :q, '%'))
        ORDER BY b.createdAt DESC, b.id ASC
        """,
    )
    fun findCommunityBuilds(q: String, pageable: Pageable): Page<PCBuild>
}
