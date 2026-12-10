import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'expo-router';
import { ActivityIndicator, FlatList, StyleSheet, Text, TextInput, View } from 'react-native';
import { useSession } from '@/auth/session-provider';
import BenchAction from '@/components/bench-action';
import { benchLayout } from '@/constants/bench-layout';
import { bench } from '@/constants/parts-bench';
import { getCommunityBuilds } from '@/lib/api';

export default function CommunityBuilds() {
    const { user } = useSession();
    const [query, setQuery] = useState('');
    const [submittedQuery, setSubmittedQuery] = useState('');
    const [page, setPage] = useState(0);
    const buildsQuery = useQuery({
        queryKey: ['community-builds', user?.id, submittedQuery, page],
        queryFn: ({ signal }) => getCommunityBuilds({ q: submittedQuery, page, size: 10, signal }),
    });
    const builds = buildsQuery.data?.content ?? [];
    const totalPages = buildsQuery.data?.totalPages ?? 0;

    const search = () => {
        setPage(0);
        setSubmittedQuery(query.trim());
    };

    return (
        <View style={benchLayout.screen}>
            <View style={[benchLayout.frame, styles.frame]}>
                <Text accessibilityRole="header" style={benchLayout.title}>Community Builds</Text>
                <View style={styles.searchForm}>
                    <Text style={styles.searchLabel}>Search community builds</Text>
                    <View style={styles.searchRow}>
                        <TextInput accessibilityLabel="Search community builds" placeholder="Build name or author"
                            placeholderTextColor={bench.muted} selectionColor={bench.cobalt}
                            style={[benchLayout.input, styles.searchInput]} value={query} onChangeText={setQuery}
                            onSubmitEditing={search} returnKeyType="search" />
                        <BenchAction label="Search" onPress={search} />
                    </View>
                </View>
                <FlatList style={styles.list} data={builds} keyExtractor={item => item.build_id} keyboardShouldPersistTaps="handled"
                    contentContainerStyle={styles.results}
                    ListEmptyComponent={buildsQuery.isPending ? (
                        <ActivityIndicator color={bench.cobalt} accessibilityLabel="Loading community builds" />
                    ) : buildsQuery.isError ? (
                        <View style={styles.empty}>
                            <Text accessibilityRole="alert" style={benchLayout.error}>{buildsQuery.error.message}</Text>
                            <BenchAction label="Retry" tone="secondary" onPress={() => { void buildsQuery.refetch(); }} />
                        </View>
                    ) : (
                        <Text style={benchLayout.muted}>{submittedQuery ? 'No community builds match that search.' : 'No community builds found.'}</Text>
                    )}
                    renderItem={({ item }) => (
                        <View style={[benchLayout.panel, styles.row]}>
                            <View style={styles.info}>
                                <Text accessibilityRole="header" style={benchLayout.subtitle}>{item.name}</Text>
                                <Text style={benchLayout.muted}>By {item.author_display_name ?? 'Anonymous'}</Text>
                                <Text style={styles.money}>
                                    Total: ${item.total_price.toFixed(2)}
                                    {item.budget !== null && ` · Budget: $${item.budget.toFixed(2)}`}
                                </Text>
                                <Text style={styles.rating}>{item.average_rating === null ? 'No ratings yet'
                                    : `${item.average_rating.toFixed(1)}/10 · ${item.review_count} ${item.review_count === 1 ? 'review' : 'reviews'}`}</Text>
                            </View>
                            <Link href={{ pathname: '/community/[buildId]', params: {
                                buildId: item.build_id,
                                buildName: item.name,
                                author: item.author_display_name ?? 'Anonymous',
                            } }} accessibilityLabel={`View reviews for ${item.name}`} style={styles.reviewLink}>View reviews</Link>
                        </View>
                    )}
                />
                {totalPages > 1 && (
                    <View style={styles.pagination}>
                        <BenchAction label="Previous" tone="secondary" disabled={page === 0 || buildsQuery.isFetching} onPress={() => setPage(page - 1)} />
                        <Text style={benchLayout.muted}>Page {page + 1} of {totalPages}</Text>
                        <BenchAction label="Next" tone="secondary" disabled={page + 1 >= totalPages || buildsQuery.isFetching} onPress={() => setPage(page + 1)} />
                    </View>
                )}
            </View>
        </View>
    );
}

const styles = StyleSheet.create({
    frame: { flex: 1, minHeight: 0, maxWidth: 1024 },
    searchForm: { gap: 4 },
    searchLabel: { color: bench.muted, fontSize: 14, fontWeight: '700' },
    searchRow: { flexDirection: 'row', alignItems: 'stretch', gap: 8 },
    searchInput: { flex: 1, minWidth: 0 },
    list: { flex: 1, minHeight: 0 },
    results: { gap: 8 },
    empty: { alignItems: 'flex-start', gap: 8 },
    row: { flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between' },
    info: { flex: 1, minWidth: 180, gap: 2 },
    money: { color: bench.ink, fontSize: 13, fontVariant: ['tabular-nums'] },
    rating: { color: bench.warning, fontWeight: '700', fontSize: 13 },
    reviewLink: { color: bench.cobalt, fontWeight: '700', fontSize: 14, padding: 8, lineHeight: 28, textDecorationLine: 'underline' },
    pagination: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 8 },
});
