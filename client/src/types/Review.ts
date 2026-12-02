export interface CommunityBuild {
    build_id: string;
    user_id: string;
    author_display_name: string | null;
    name: string;
    budget: number | null;
    total_price: number;
    average_rating: number | null;
    review_count: number;
    created_at: string;
}

export interface BuildReview {
    id: string;
    build_id: string;
    user_id: string;
    author_display_name: string | null;
    rating: number;
    comment: string;
    created_at: string;
}

export interface PageResponse<T> {
    content: T[];
    page: number;
    size: number;
    totalElements: number;
    totalPages: number;
}

export interface CreateBuildReviewRequest {
    rating: number;
    comment: string;
}