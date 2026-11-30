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
import { useRouter } from 'expo-router';
import { ApiError, CommunityBuild, getCommunityBuilds } from '../lib/api';

export default function CommunityBuilds() {
    const router = useRouter();
    const [query, setQuery] = useState('');
    const [submittedQuery, setSubmittedQuery] = useState('');
    const [page, setPage] = useState(0);
    const [totalPages, setTotalPages] = useState(0);
    const [builds, setBuilds] = useState<CommunityBuild[]>([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);

    /** Fetches a paginated slice of community builds matching the search query. */
    const loadBuilds = useCallback(
        async (q: string, pageNum: number, signal?: AbortSignal) => {
            setLoading(true);
            setError(null);
            try {
                const res = await getCommunityBuilds({ q, page: pageNum, size: 10, signal });
                setBuilds(res.content);
                setTotalPages(res.totalPages);
            } catch (err) {
                if (signal?.aborted) return;
                setError(err instanceof ApiError ? err.message : 'Failed to load community builds.');
            } finally {
                if (!signal?.aborted) setLoading(false);
            }
        },
        [],
    );

    useEffect(() => {
        const controller = new AbortController();
        loadBuilds(submittedQuery, page, controller.signal);
        return () => controller.abort();
    }, [submittedQuery, page, loadBuilds]);

    /** Resets pagination to the first page and applies the trimmed search input. */
    const handleSearch = () => {
        setPage(0);
        setSubmittedQuery(query.trim());
    };

    return (
        <View style = {styles.container}>
            <Text style = {styles.title}> Community Builds </Text>

            <View style = {styles.searchRow}>
                <TextInput
                    style = {styles.searchInput}
                    placeholder = "Search by build name or author..."
                    value = {query}
                    onChangeText = {setQuery}
                    onSubmitEditing = {handleSearch}
                    returnKeyType = "search"
                />
                <Pressable style = {styles.searchBtn} onPress={handleSearch}>
                    <Text style = {styles.searchBtnText}> Search </Text>
                </Pressable>
            </View>

            {error && <Text style={styles.errorText}> {error} </Text>}

            {loading ? (
                <ActivityIndicator size = "large" style = {styles.loader} />
            ) : (
                <FlatList
                    data = {builds}
                    keyExtractor = {(item) => item.build_id}
                    ListEmptyComponent = {
                        <Text style = {styles.emptyText}> No community builds found. </Text>
                    }
                    renderItem = {({ item }) => (
                        <Pressable
                            style = {styles.card}
                            onPress={() =>
                                router.push({
                                    pathname: '/community/[buildId]',
                                    params: {
                                        buildId: item.build_id,
                                        buildName: item.name,
                                        author: item.author_display_name ?? 'Anonymous',
                                    },
                                })
                            }
                        >
                            <Text style = {styles.buildName}> {item.name} </Text>
                            <Text style = {styles.meta}>
                                By {item.author_display_name ?? 'Anonymous'} • Total: $
                                {item.total_price.toFixed(2)}
                                {item.budget !== null ? ` / Budget: $${item.budget.toFixed(2)}` : ''}
                            </Text>
                            <Text style = {styles.rating}>
                                {item.average_rating !== null
                                    ? `★ ${item.average_rating.toFixed(1)}/10 (${item.review_count} ${
                                        item.review_count === 1 ? 'review' : 'reviews'
                                    })`
                                    : 'No ratings yet'}
                            </Text>
                        </Pressable>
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
                    <Text style = {styles.pageInfo}>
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
    title: { fontSize: 22, fontWeight: '700', marginBottom: 12 },
    searchRow: { flexDirection: 'row', gap: 8, marginBottom: 12 },
    searchInput: {
        flex: 1,
        borderWidth: 1,
        borderColor: '#ccc',
        borderRadius: 8,
        paddingHorizontal: 12,
        paddingVertical: 8,
    },
    searchBtn: {
        backgroundColor: '#2563eb',
        borderRadius: 8,
        paddingHorizontal: 16,
        justifyContent: 'center',
    },
    searchBtnText: { color: '#fff', fontWeight: '600' },
    loader: { marginTop: 24 },
    errorText: { color: '#dc2626', marginBottom: 8 },
    emptyText: { textAlign: 'center', color: '#6b7280', marginTop: 24 },
    card: {
        padding: 14,
        borderWidth: 1,
        borderColor: '#e5e7eb',
        borderRadius: 10,
        marginBottom: 10,
        backgroundColor: '#f9fafb',
    },
    buildName: { fontSize: 16, fontWeight: '700', marginBottom: 4 },
    meta: { fontSize: 13, color: '#4b5563', marginBottom: 4 },
    rating: { fontSize: 13, fontWeight: '600', color: '#d97706' },
    pagination: {
        flexDirection: 'row',
        justifyContent: 'space-between',
        alignItems: 'center',
        paddingTop: 12,
    },
    pageBtn: { backgroundColor: '#1f2937', paddingHorizontal: 14, paddingVertical: 8, borderRadius: 6 },
    disabledBtn: { opacity: 0.4 },
    pageBtnText: { color: '#fff', fontWeight: '600' },
    pageInfo: { fontSize: 13, color: '#374151' },
});