import React, { useCallback, useEffect, useState } from 'react';
import {
    ActivityIndicator,
    FlatList,
    Pressable,
    StyleSheet,
    Text,
    TextInput,
    View,
} from 'react-native';
import {
    ApiError,
    AppUser,
    BuildReview,
    createBuildReview,
    deleteBuildReview,
    getBuildReviews,
} from '../lib/api';

/** Props passed from the build reviews route. */
interface BuildReviewsProps {
    buildId: string;
    buildName?: string;
    author?: string;
    currentUser: AppUser | null;
}

const RATINGS = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10];
const MAX_COMMENT_LENGTH = 1000;

export default function BuildReviews({buildId, buildName, author, currentUser,}: BuildReviewsProps) {
    const [reviews, setReviews] = useState<BuildReview[]>([]);
    const [page, setPage] = useState(0);
    const [totalPages, setTotalPages] = useState(0);
    const [loading, setLoading] = useState(true);
    const [submitting, setSubmitting] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const [rating, setRating] = useState<number>(8);
    const [comment, setComment] = useState('');

    /** Fetches a single page of reviews for the current build. */
    const loadReviews = useCallback(
        async (pageNum: number, signal?: AbortSignal) => {
            setLoading(true);
            setError(null);
            try {
                const res = await getBuildReviews(buildId, { page: pageNum, size: 10, signal });
                setReviews(res.content);
                setTotalPages(res.totalPages);
            } catch (err) {
                if (signal?.aborted) return;
                setError(err instanceof ApiError ? err.message : 'Failed to load reviews.');
            } finally {
                if (!signal?.aborted) setLoading(false);
            }
        },
        [buildId],
    );

    useEffect(() => {
        const controller = new AbortController();
        loadReviews(page, controller.signal);
        return () => controller.abort();
    }, [page, loadReviews]);

    /** Validates and submits a new 1–10 rating and comment, prepending it to the list. */
    const handleSubmit = async () => {
        const trimmed = comment.trim();
        if (!trimmed) {
            setError('Please enter a comment before submitting.');
            return;
        }

        setSubmitting(true);
        setError(null);
        try {
            const created = await createBuildReview(buildId, { rating, comment: trimmed });
            setReviews((prev) => [created, ...prev]);
            setComment('');
            setRating(8);
        } catch (err) {
            setError(err instanceof ApiError ? err.message : 'Failed to post review.');
        } finally {
            setSubmitting(false);
        }
    };

    /** Deletes a review on the server and removes it from local state. */
    const handleDelete = async (reviewId: string) => {
        setError(null);
        try {
            await deleteBuildReview(buildId, reviewId);
            setReviews((prev) => prev.filter((r) => r.id !== reviewId));
        } catch (err) {
            setError(err instanceof ApiError ? err.message : 'Failed to delete review.');
        }
    };

    /** Only the review's author or an admin is allowed to delete a review. */
    const canDelete = (review: BuildReview) =>
        currentUser !== null &&
        (currentUser.id === review.user_id || currentUser.role === 'ADMIN');

    return (
        <View style = {styles.container}>
            <Text style = {styles.title}> {buildName ?? 'Build Reviews'} </Text>
            {author && <Text style = {styles.subtitle}> Built by {author} </Text>}

            {error && <Text style = {styles.errorText}> {error} </Text>}

            {currentUser ? (
                <View style = {styles.form}>
                    <Text style = {styles.label}>Rating (1–10): {rating}/10</Text>
                    <View style = {styles.ratingRow}>
                        {RATINGS.map((num) => (
                            <Pressable
                                key = {num}
                                style = {[styles.ratingBtn, rating === num && styles.ratingBtnActive]}
                                onPress={() => setRating(num)}
                            >
                                <Text
                                    style = {[
                                        styles.ratingBtnText,
                                        rating === num && styles.ratingBtnTextActive,
                                    ]}
                                >
                                    {num}
                                </Text>
                            </Pressable>
                        ))}
                    </View>

                    <TextInput
                        style = {styles.commentInput}
                        placeholder = "Write your critique or suggestions..."
                        value = {comment}
                        onChangeText = {setComment}
                        multiline
                        maxLength = {MAX_COMMENT_LENGTH}
                    />
                    <Text style = {styles.charCount}>
                        {comment.length}/{MAX_COMMENT_LENGTH}
                    </Text>

                    <Pressable
                        style = {[styles.submitBtn, submitting && styles.disabledBtn]}
                        disabled = {submitting}
                        onPress = {handleSubmit}
                    >
                        <Text style = {styles.submitBtnText}>
                            {submitting ? 'Posting...' : 'Post Review'}
                        </Text>
                    </Pressable>
                </View>
            ) : (
                <Text style = {styles.signInNote}>Sign in to rate and critique this build. </Text>
            )}

            {loading ? (
                <ActivityIndicator size = "large" style = {styles.loader} />
            ) : (
                <FlatList
                    data = {reviews}
                    keyExtractor = {(item) => item.id}
                    ListEmptyComponent = {
                        <Text style = {styles.emptyText}>No reviews yet. Be the first! </Text>
                    }
                    renderItem = {({ item }) => (
                        <View style = {styles.reviewCard}>
                            <View style = {styles.reviewHeader}>
                                <Text style = {styles.reviewAuthor}>
                                    {item.author_display_name ?? 'Anonymous'} • ★ {item.rating}/10
                                </Text>
                                {canDelete(item) && (
                                    <Pressable onPress={() => handleDelete(item.id)}>
                                        <Text style = {styles.deleteText}> Delete </Text>
                                    </Pressable>
                                )}
                            </View>
                            <Text style = {styles.reviewComment}>{item.comment} </Text>
                            <Text style = {styles.reviewDate}>
                                {new Date(item.created_at).toLocaleDateString()}
                            </Text>
                        </View>
                    )}
                />
            )}

            {totalPages > 1 && (
                <View style = {styles.pagination}>
                    <Pressable
                        style = {[styles.pageBtn, page === 0 && styles.disabledBtn]}
                        disabled = {page === 0}
                        onPress={() => setPage((p) => Math.max(0, p - 1))}
                    >
                        <Text style = {styles.pageBtnText}> Previous </Text>
                    </Pressable>
                    <Text>
                        Page {page + 1} of {totalPages}
                    </Text>
                    <Pressable
                        style = {[styles.pageBtn, page + 1 >= totalPages && styles.disabledBtn]}
                        disabled = {page + 1 >= totalPages}
                        onPress={() => setPage((p) => p + 1)}
                    >
                        <Text style = {styles.pageBtnText}> Next </Text>
                    </Pressable>
                </View>
            )}
        </View>
    );
}

const styles = StyleSheet.create({
    container: { flex: 1, padding: 16, backgroundColor: '#fff' },
    title: { fontSize: 22, fontWeight: '700' },
    subtitle: { fontSize: 14, color: '#6b7280', marginBottom: 12 },
    errorText: { color: '#dc2626', marginBottom: 8 },
    form: {
        padding: 12,
        borderWidth: 1,
        borderColor: '#e5e7eb',
        borderRadius: 10,
        marginBottom: 16,
        backgroundColor: '#f9fafb',
    },
    label: { fontWeight: '600', marginBottom: 8 },
    ratingRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6, marginBottom: 10 },
    ratingBtn: {
        width: 30,
        height: 30,
        borderRadius: 6,
        borderWidth: 1,
        borderColor: '#d1d5db',
        alignItems: 'center',
        justifyContent: 'center',
        backgroundColor: '#fff',
    },
    ratingBtnActive: { backgroundColor: '#2563eb', borderColor: '#2563eb' },
    ratingBtnText: { fontSize: 13, fontWeight: '600', color: '#374151' },
    ratingBtnTextActive: { color: '#fff' },
    commentInput: {
        borderWidth: 1,
        borderColor: '#d1d5db',
        borderRadius: 8,
        padding: 10,
        minHeight: 72,
        textAlignVertical: 'top',
        backgroundColor: '#fff',
    },
    charCount: { fontSize: 12, color: '#6b7280', textAlign: 'right', marginTop: 4 },
    submitBtn: {
        marginTop: 8,
        backgroundColor: '#2563eb',
        paddingVertical: 10,
        borderRadius: 8,
        alignItems: 'center',
    },
    submitBtnText: { color: '#fff', fontWeight: '600' },
    signInNote: { color: '#6b7280', marginBottom: 16, fontStyle: 'italic' },
    loader: { marginTop: 24 },
    emptyText: { textAlign: 'center', color: '#6b7280', marginTop: 24 },
    reviewCard: {
        padding: 12,
        borderWidth: 1,
        borderColor: '#e5e7eb',
        borderRadius: 8,
        marginBottom: 10,
    },
    reviewHeader: { flexDirection: 'row', justifyContent: 'space-between', marginBottom: 6 },
    reviewAuthor: { fontWeight: '700', fontSize: 14 },
    deleteText: { color: '#dc2626', fontWeight: '600', fontSize: 13 },
    reviewComment: { fontSize: 14, color: '#1f2937', marginBottom: 6 },
    reviewDate: { fontSize: 12, color: '#6b7280' },
    pagination: {
        flexDirection: 'row',
        justifyContent: 'space-between',
        alignItems: 'center',
        paddingTop: 12,
    },
    pageBtn: { backgroundColor: '#1f2937', paddingHorizontal: 14, paddingVertical: 8, borderRadius: 6 },
    disabledBtn: { opacity: 0.4 },
    pageBtnText: { color: '#fff', fontWeight: '600' },
});