package com.example.demo
import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.data.domain.Page
import java.time.Instant
import java.util.UUID

data class CreateBuildReviewRequest(
    val rating: Int,
    val comment: String,
)

data class BuildReviewResponse(
    val id: UUID,

    @field:JsonProperty("build_id")
    val buildId: UUID,

    @field:JsonProperty("user_id")
    val userId: UUID,

    @field:JsonProperty("author_display_name")
    val authorDisplayName: String?,
    val rating: Int,
    val comment: String,

    @field:JsonProperty("created_at")
    val createdAt: Instant,
) {
    companion object {
        fun from(review: BuildReview): BuildReviewResponse = BuildReviewResponse(
            id = checkNotNull(review.id) { "Persisted BuildReview must have an id." },
            buildId = checkNotNull(review.build.id) { "Persisted PCBuild must have an id." },
            userId = checkNotNull(review.user.id) { "Persisted User must have an id." },
            authorDisplayName = review.user.displayName,
            rating = review.rating,
            comment = review.comment,
            createdAt = review.createdAt,
        )
    }
}

data class BuildReviewPageResponse(
    val content: List<BuildReviewResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
) {
    companion object {
        fun from(result: Page<BuildReview>): BuildReviewPageResponse = BuildReviewPageResponse(
            content = result.content.map(BuildReviewResponse::from),
            page = result.number,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages,
        )
    }
}

data class CommunityBuildResponse(
    @field:JsonProperty("build_id")
    val buildId: UUID,
    @field:JsonProperty("user_id")
    val userId: UUID,
    @field:JsonProperty("author_display_name")
    val authorDisplayName: String?,
    val name: String,
    val budget: Double?,
    @field:JsonProperty("total_price")
    val totalPrice: Double,
    @field:JsonProperty("average_rating")
    val averageRating: Double?,
    @field:JsonProperty("review_count")
    val reviewCount: Int,
    @field:JsonProperty("created_at")
    val createdAt: Instant,
)

data class CommunityBuildPageResponse(
    val content: List<CommunityBuildResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
)