import { useState } from 'react';
import { Link } from 'expo-router';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ActivityIndicator, FlatList, Platform, StyleSheet, Text, TextInput, View } from 'react-native';
import BenchAction from '@/components/bench-action';
import ReviewRating from '@/components/review-rating';
import { PageMain, SkipLink } from '@/components/web-landmarks';
import { benchLayout } from '@/constants/bench-layout';
import { bench } from '@/constants/parts-bench';
import { ApiError, createBuildReview, deleteBuildReview, getBuildReviews, type AppUser, type BuildReview } from '@/lib/api';

interface BuildReviewsProps {
    buildId: string;
    buildName?: string;
    author?: string;
    currentUser: AppUser | null;
}

const MAX_COMMENT_LENGTH = 1000;

export default function BuildReviews({ buildId, buildName, author, currentUser }: BuildReviewsProps) {
    const queryClient = useQueryClient();
    const [page, setPage] = useState(0);
    const [submitting, setSubmitting] = useState(false);
    const [deletingId, setDeletingId] = useState<string | null>(null);
    const [error, setError] = useState('');
    const [rating, setRating] = useState<number | null>(null);
    const [comment, setComment] = useState('');
    const listKey = ['build-reviews', currentUser?.id, buildId];
    const query = useQuery({
        queryKey: [...listKey, page],
        queryFn: ({ signal }) => getBuildReviews(buildId, { page, size: 10, signal }),
        enabled: currentUser !== null,
    });
    const totalPages = query.data?.totalPages ?? 0;

    const handleSubmit = async () => {
        if (rating === null) { setError('Choose a rating from 1 to 10.'); return; }
        if (!comment.trim()) { setError('Please enter a comment before submitting.'); return; }

        setSubmitting(true);
        setError('');
        try {
            await createBuildReview(buildId, { rating, comment: comment.trim() });
            setComment('');
            setRating(null);
            setPage(0);
            await Promise.all([
                queryClient.invalidateQueries({ queryKey: listKey }),
                queryClient.invalidateQueries({ queryKey: ['community-builds', currentUser?.id] }),
            ]);
        } catch (failure) {
            setError(failure instanceof ApiError ? failure.message : 'Failed to post review.');
        } finally {
            setSubmitting(false);
        }
    };

    const handleDelete = async (reviewId: string) => {
        setDeletingId(reviewId);
        setError('');
        try {
            await deleteBuildReview(buildId, reviewId);
            await Promise.all([
                queryClient.invalidateQueries({ queryKey: listKey }),
                queryClient.invalidateQueries({ queryKey: ['community-builds', currentUser?.id] }),
            ]);
        } catch (failure) {
            setError(failure instanceof ApiError ? failure.message : 'Failed to delete review.');
        } finally {
            setDeletingId(null);
        }
    };

    const row = (item: BuildReview) => (
        <View style={[benchLayout.panel, styles.review]}>
            <View style={styles.reviewHeader}>
                <View style={styles.author}>
                    <Text style={styles.label}>{item.author_display_name ?? 'Anonymous'} · {item.rating}/10</Text>
                    <Text style={benchLayout.muted}>{new Date(item.created_at).toLocaleDateString()}</Text>
                </View>
                {currentUser && (currentUser.id === item.user_id || currentUser.role === 'ADMIN') && (
                    <BenchAction label={deletingId === item.id ? 'Deleting…' : 'Delete'}
                        tone="secondary" onPress={() => { void handleDelete(item.id); }} disabled={deletingId !== null} />
                )}
            </View>
            <Text style={benchLayout.text}>{item.comment}</Text>
        </View>
    );

    return <>
        <SkipLink id="reviews-main" />
        {Platform.OS === 'web' && <View style={styles.header}>
            <View style={styles.headerContent}>
                <Text style={styles.brand}>Build a PC</Text>
                {currentUser && <Link href="/community" style={styles.back}>Back to Community</Link>}
            </View>
        </View>}
        <PageMain id="reviews-main">
            <View style={benchLayout.screen}>
                <FlatList
                    data={currentUser ? query.data?.content ?? [] : []}
                    keyExtractor={item => item.id}
                    contentContainerStyle={[benchLayout.frame, styles.frame]}
                    keyboardShouldPersistTaps="handled"
                    renderItem={({ item }) => row(item)}
                    ListHeaderComponent={(
                        <View style={styles.intro}>
                            <Text accessibilityRole="header" style={benchLayout.title}>{buildName ?? 'Build Reviews'}</Text>
                            {author && <Text style={benchLayout.muted}>Built by {author}</Text>}
                            {currentUser ? (
                                <View style={benchLayout.panel}>
                                    <Text accessibilityRole="header" style={benchLayout.subtitle}>Write a review</Text>
                                    <ReviewRating value={rating} onChange={setRating} />
                                    <Text style={styles.label}>Comment</Text>
                                    <TextInput accessibilityLabel="Review comment" style={[benchLayout.input, styles.comment]}
                                        placeholder="Write your critique or suggestions..." placeholderTextColor={bench.muted}
                                        selectionColor={bench.cobalt} value={comment} onChangeText={setComment}
                                        multiline maxLength={MAX_COMMENT_LENGTH} editable={!submitting} />
                                    <Text style={benchLayout.muted}>{comment.length}/{MAX_COMMENT_LENGTH} characters</Text>
                                    {error && <Text accessibilityRole="alert" style={benchLayout.error}>{error}</Text>}
                                    <View style={styles.action}>
                                        <BenchAction label={submitting ? 'Posting…' : 'Post Review'}
                                            disabled={submitting} onPress={() => { void handleSubmit(); }} />
                                    </View>
                                </View>
                            ) : (
                                <View style={benchLayout.panel}>
                                    <Text style={benchLayout.text}>Sign in to read reviews and rate this build.</Text>
                                    <Link href="/" style={benchLayout.link}>Sign in</Link>
                                </View>
                            )}
                            {currentUser && <Text accessibilityRole="header" style={benchLayout.subtitle}>Reviews</Text>}
                        </View>
                    )}
                    ListEmptyComponent={currentUser ? query.isPending ? (
                        <ActivityIndicator color={bench.cobalt} accessibilityLabel="Loading reviews" />
                    ) : query.isError ? (
                        <View style={styles.action}>
                            <Text accessibilityRole="alert" style={benchLayout.error}>{query.error.message}</Text>
                            <BenchAction label="Retry" tone="secondary" onPress={() => { void query.refetch(); }} />
                        </View>
                    ) : (
                        <Text style={benchLayout.muted}>No reviews yet. Be the first!</Text>
                    ) : undefined}
                    ListFooterComponent={totalPages > 1 ? (
                        <View style={styles.pagination}>
                            <BenchAction label="Previous" tone="secondary" disabled={page === 0 || query.isFetching}
                                onPress={() => setPage(current => current - 1)} />
                            <Text style={benchLayout.muted}>Page {page + 1} of {totalPages}</Text>
                            <BenchAction label="Next" tone="secondary" disabled={page + 1 >= totalPages || query.isFetching}
                                onPress={() => setPage(current => current + 1)} />
                        </View>
                    ) : undefined}
                />
            </View>
        </PageMain>
    </>;
}

const styles = StyleSheet.create({
    frame: { maxWidth: 900 },
    intro: { gap: 10 },
    header: { backgroundColor: bench.navy },
    headerContent: {
        width: '100%', maxWidth: bench.contentWidth, alignSelf: 'center', flexDirection: 'row', flexWrap: 'wrap',
        alignItems: 'center', paddingHorizontal: 14, minHeight: 54, gap: 16,
    },
    brand: { color: bench.surface, fontWeight: '800', fontSize: 16 },
    back: { color: bench.onNavy, paddingVertical: 12, fontWeight: '700', textDecorationLine: 'underline' },
    label: { color: bench.ink, fontSize: 14, fontWeight: '700' },
    comment: { minHeight: 88, textAlignVertical: 'top' },
    action: { alignItems: 'flex-start', gap: 8 },
    review: { gap: 6 },
    reviewHeader: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 10 },
    author: { flex: 1, minWidth: 0 },
    pagination: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
});
