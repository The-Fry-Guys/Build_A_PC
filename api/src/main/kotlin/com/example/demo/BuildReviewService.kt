package com.example.demo
import org.springframework.data.domain.PageRequest
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.util.UUID

@Service
class BuildReviewService(
    private val buildReviewRepository: BuildReviewRepository,
    private val pcBuildRepository: PCBuildRepository,
    private val userRepository: UserRepository,
) {
    @Transactional(readOnly = true)
    fun listReviews(buildId: UUID, page: Int, size: Int): BuildReviewPageResponse {
        validatePagination(page, size)

        if (!pcBuildRepository.existsById(buildId)) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "PC build not found.")
        }

        val result = buildReviewRepository.findAllByBuildIdOrderByCreatedAtDesc(
            buildId,
            PageRequest.of(page, size),
        )
        return BuildReviewPageResponse.from(result)
    }

    @Transactional
    fun createReview(
        buildId: UUID,
        userId: UUID,
        request: CreateBuildReviewRequest,
    ): BuildReviewResponse {
        if (request.rating !in MIN_RATING..MAX_RATING) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Rating must be between $MIN_RATING and $MAX_RATING.",
            )
        }

        val trimmedComment = request.comment.trim()
        if (trimmedComment.isEmpty() || trimmedComment.length > MAX_COMMENT_LENGTH) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Comment must be nonblank and at most $MAX_COMMENT_LENGTH characters.",
            )
        }

        val user = userRepository.findById(userId).orElseThrow {
            ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "The signed-in account is unavailable. Sign in again.",
            )
        }

        val build = pcBuildRepository.findById(buildId).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "PC build not found.")
        }

        val saved = buildReviewRepository.save(
            BuildReview(
                build = build,
                user = user,
                rating = request.rating,
                comment = trimmedComment,
            ),
        )

        return BuildReviewResponse.from(saved)
    }

    @Transactional
    fun deleteReview(buildId: UUID, reviewId: UUID, userId: UUID) {
        val caller = userRepository.findById(userId).orElseThrow {
            ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "The signed-in account is unavailable. Sign in again.",
            )
        }

        val review = buildReviewRepository.findById(reviewId).orElseThrow {
            ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found.")
        }

        if (review.build.id != buildId) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found for this build.")
        }

        val isOwner = review.user.id == userId
        val isAdmin = caller.role == UserRole.ADMIN
        if (!isOwner && !isAdmin) {
            throw ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "You do not have permission to delete this review.",
            )
        }

        buildReviewRepository.delete(review)
    }

    private fun validatePagination(page: Int, size: Int) {
        if (page < 0 || size !in 1..MAX_PAGE_SIZE) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Page must be >= 0 and size must be between 1 and $MAX_PAGE_SIZE.",
            )
        }
    }

    companion object {
        private const val MIN_RATING = 1
        private const val MAX_RATING = 10
        private const val MAX_COMMENT_LENGTH = 1000
        private const val MAX_PAGE_SIZE = 100
    }
}