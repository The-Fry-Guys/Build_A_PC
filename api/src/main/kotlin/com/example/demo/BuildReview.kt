package com.example.demo
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** Represents a user's 1–10 rating and written critique of a saved PC build. */
@Entity
@Table(name = "build_reviews", schema = "public")

class BuildReview (
    /** The PC build being reviewed. */
    @field:ManyToOne(fetch = FetchType.LAZY, optional = false)
    @field:JoinColumn(name = "build_id", nullable = false)
    var build: PCBuild,

    @field:ManyToOne(fetch = FetchType.LAZY, optional = false)
    @field:JoinColumn(name = "user_id", nullable = false)
    var user: User,

    @field:Column(nullable = false)
    var rating: Int,

    @field:Column(nullable = false, columnDefinition = "text")
    var comment: String,

    @field:Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: Instant = Instant.now(),

    @field:Id
    @field:GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null,
    )