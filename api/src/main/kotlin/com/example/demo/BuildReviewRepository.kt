package com.example.demo
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.util.UUID

/** Data access layer for querying and aggregating BuildReview records. */
interface BuildReviewRepository : JpaRepository<BuildReview, UUID> {
    fun findAllByBuildIdOrderByCreatedAtDesc(buildId: UUID, pageable: Pageable): Page<BuildReview>
    fun deleteByUserId(userId: UUID)
    fun countByBuildId(buildId: UUID): Long

    /** Calculates the average 1–10 rating for a build, or null if no reviews exist. */
    @Query("SELECT AVG(r.rating) FROM BuildReview r WHERE r.build.id = :buildId")
    fun findAverageRatingByBuildId(buildId: UUID): Double?
}