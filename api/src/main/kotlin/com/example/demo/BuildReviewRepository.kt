package com.example.demo
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface BuildReviewRepository : JpaRepository<BuildReview, UUID> {
    fun findAllByBuildIdOrderByCreatedAtDesc(buildId: UUID, pageable: Pageable): Page<BuildReview>
    fun deleteByUserId(userId: UUID)
    fun countByBuildId(buildId: UUID): Long

    @Query("SELECT AVG(r.rating) FROM BuildReview r WHERE r.build.id = :buildId")
    fun findAverageRatingByBuildId(buildId: UUID): Double?
}