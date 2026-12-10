import React, { useEffect, useState } from 'react';
import { Link, useRouter, type Href } from 'expo-router';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ActivityIndicator, ScrollView, StyleSheet, Text, TextInput, TouchableOpacity, View, useWindowDimensions } from 'react-native';

import { bench } from '@/constants/parts-bench';
import RequestError from '@/components/request-error';
import BenchDialog from '@/components/bench-dialog';
import { useBuild } from '@/hooks/useBuild';
import { useSession } from '@/auth/session-provider';
import { getSavedBuild, getSavedBuilds } from '@/lib/api';

const PAGE_SIZE = 20;
const creationDateFormat = new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', year: 'numeric' });

function formatCreationDate(timestamp: string): string {
    const date = new Date(timestamp);
    return Number.isNaN(date.getTime()) ? 'Date unavailable' : creationDateFormat.format(date);
}

/** Lists the signed-in user's saved builds and opens the selected build in My Build. */
export default function SavedBuilds() {
    const router = useRouter();
    const queryClient = useQueryClient();
    const wide = useWindowDimensions().width >= bench.wideAt;
    const { user } = useSession();
    const { loadBuild, hasUnsavedChanges } = useBuild();
    const [searchInput, setSearchInput] = useState('');
    const [search, setSearch] = useState('');
    const [page, setPage] = useState(0);
    const [openingId, setOpeningId] = useState<string | null>(null);
    const [openError, setOpenError] = useState<{ id: string; error: Error } | null>(null);
    const [requestedBuild, setRequestedBuild] = useState<{ id: string; name: string } | null>(null);
    const trimmedInput = searchInput.trim();
    const searchPending = trimmedInput !== search;

    useEffect(() => {
        if (!searchPending) return;
        const timeout = setTimeout(() => { setSearch(trimmedInput); setPage(0); }, 250);
        return () => clearTimeout(timeout);
    }, [searchPending, trimmedInput]);

    const builds = useQuery({
        queryKey: ['saved-builds', user?.id, search, page],
        queryFn: ({ signal }) => getSavedBuilds({ q: search, page, size: PAGE_SIZE, signal }),
        staleTime: 30_000,
    });

    const clearSearch = () => {
        setSearchInput('');
        setSearch('');
        setPage(0);
    };

    /** Loads one saved build's parts before opening the builder. */
    const openBuild = async (id: string) => {
        if (openingId !== null) return;
        setOpeningId(id);
        setOpenError(null);
        try {
            const detail = await queryClient.fetchQuery({
                queryKey: ['saved-build', user?.id, id],
                queryFn: () => getSavedBuild(id),
            });
            loadBuild(detail.id, detail.name, detail.budget, detail.parts.map((part) => ({
                part_id: part.part_id,
                category: part.category,
                name: part.name,
                price: part.price,
                created_at: part.created_at,
                quantity: part.quantity,
            })));
            router.push('/my-build' as Href);
        } catch (error) {
            setOpenError({ id, error: error instanceof Error ? error : new Error('Could not open this build.') });
        } finally {
            setOpeningId(null);
        }
    };

    const refreshBuilds = { label: 'Refresh saved builds', onPress: () => {
        setOpenError(null);
        if (page > 0) {
            void queryClient.invalidateQueries({ queryKey: ['saved-builds', user?.id], refetchType: 'none' });
            setPage(0);
        } else {
            void builds.refetch();
        }
    } };
    const pageData = builds.data;
    const total = pageData?.totalElements ?? 0;
    const totalPages = pageData?.totalPages ?? 0;
    const pageControlsDisabled = builds.isFetching || searchPending;
    const previousDisabled = page === 0 || pageControlsDisabled;
    const nextDisabled = page + 1 >= totalPages || pageControlsDisabled;

    return (
        <View style={styles.container}>
            <View style={[styles.frame, wide && styles.frameWide]}>
                <View style={styles.heading}>
                    <Text accessibilityRole="header" style={styles.title}>Saved Builds</Text>
                    <Text style={styles.detail}>Open a build in My Build to see its live compatibility checks.</Text>
                </View>
                <View style={styles.searchBar}>
                    <TextInput accessibilityLabel="Search builds" placeholder="Search builds by name" placeholderTextColor={bench.muted}
                        selectionColor={bench.cobalt} value={searchInput} onChangeText={setSearchInput} style={styles.search} returnKeyType="search" />
                    {searchInput !== '' && <TouchableOpacity accessibilityRole="button" style={styles.secondaryButton} onPress={clearSearch}>
                        <Text style={styles.secondaryText}>Clear search</Text>
                    </TouchableOpacity>}
                </View>

                <View style={styles.listRegion}>
                    {builds.isLoading ? (
                        <View style={styles.message}>
                            <ActivityIndicator color={bench.cobalt} />
                            <Text accessibilityLiveRegion="polite" style={styles.detail}>{searchInput.trim() ? 'Searching builds…' : 'Loading builds…'}</Text>
                        </View>
                    ) : builds.isError ? (
                        <View style={styles.message}>
                            <RequestError error={builds.error} resource="your saved builds" warnAboutDraft={hasUnsavedChanges}
                                retry={refreshBuilds} recover={refreshBuilds} />
                        </View>
                    ) : <>
                        <Text accessibilityLiveRegion="polite" style={styles.results}>
                            {searchPending ? 'Searching builds…' : search ? `${total} ${total === 1 ? 'match' : 'matches'}` : `${total} saved ${total === 1 ? 'build' : 'builds'}`}
                        </Text>
                        {total === 0 ? (
                            <View style={[styles.message, styles.divider]}>
                                <Text style={styles.emptyTitle}>{search ? 'No builds match that search.' : 'No saved builds yet.'}</Text>
                                {search
                                    ? <Text style={styles.detail}>Change the name or clear the search to see all your builds.</Text>
                                    : <Link href={'/my-build' as Href} style={styles.emptyLink}>Go to My Build</Link>}
                            </View>
                        ) : <>
                            {wide && <View style={styles.columns}>
                                <Text style={[styles.columnLabel, styles.buildColumn]}>Build</Text>
                                <Text style={[styles.columnLabel, styles.amountColumn, styles.amountWide]}>Total</Text>
                                <Text style={[styles.columnLabel, styles.amountColumn, styles.amountWide]}>Budget</Text>
                                <View style={styles.openColumn} />
                            </View>}
                            <ScrollView key={`${search}:${page}`} style={styles.list} keyboardShouldPersistTaps="handled">
                                <View accessibilityRole="list">
                                    {pageData?.content.map(build => {
                                        const opening = openingId === build.build_id;
                                        const error = openError?.id === build.build_id ? openError.error : null;
                                        const date = formatCreationDate(build.created_at);
                                        const budgetLabel = build.budget === null ? 'Not set' : `$${build.budget.toFixed(2)}`;
                                        const totalLabel = build.total_price === null ? 'Unavailable' : `$${build.total_price.toFixed(2)}`;
                                        return (
                                            <View key={build.build_id} accessibilityRole="listitem" style={[styles.divider, error && styles.errorRow]}>
                                                <View style={[styles.row, !wide && styles.rowNarrow]}>
                                                    <View style={[styles.buildColumn, !wide && styles.buildColumnNarrow]}>
                                                        <Text style={styles.buildName}>{build.name}</Text>
                                                        <Text style={styles.date}>{date === 'Date unavailable' ? date : `Created ${date}`}</Text>
                                                    </View>
                                                    <View style={[styles.amountColumn, !wide && styles.amountColumnNarrow]}>
                                                        {!wide && <Text style={styles.amountLabel}>Total</Text>}
                                                        <Text accessibilityLabel={`Total: ${totalLabel}`} style={[styles.amount, wide && styles.amountWide]}>{totalLabel}</Text>
                                                    </View>
                                                    <View style={[styles.amountColumn, !wide && styles.amountColumnNarrow]}>
                                                        {!wide && <Text style={styles.amountLabel}>Budget</Text>}
                                                        <Text accessibilityLabel={`Budget: ${budgetLabel}`} style={[styles.amount, wide && styles.amountWide]}>{budgetLabel}</Text>
                                                    </View>
                                                    <TouchableOpacity accessibilityRole="button"
                                                        accessibilityLabel={opening ? `Opening ${build.name}, ${date}` : `Open in My Build: ${build.name}, ${date}`}
                                                        accessibilityState={{ busy: opening }} disabled={searchPending || openingId !== null}
                                                        style={[styles.openColumn, styles.primaryButton, (searchPending || (openingId !== null && !opening)) && styles.disabled]}
                                                        onPress={() => {
                                                            if (hasUnsavedChanges) setRequestedBuild({ id: build.build_id, name: build.name });
                                                            else void openBuild(build.build_id);
                                                        }}>
                                                        <Text style={styles.primaryText}>{opening ? 'Opening…' : 'Open in My Build'}</Text>
                                                    </TouchableOpacity>
                                                </View>
                                                {error && <View style={styles.rowError}>
                                                    <RequestError error={error} resource="this saved build" warnAboutDraft={hasUnsavedChanges}
                                                        retry={{ label: 'Retry opening build', onPress: () => { void openBuild(build.build_id); } }}
                                                        recover={refreshBuilds} />
                                                </View>}
                                            </View>
                                        );
                                    })}
                                </View>
                            </ScrollView>
                        </>}
                    </>}
                </View>

                {!builds.isError && totalPages > 1 && (
                    <View style={styles.pagination}>
                        <TouchableOpacity accessibilityRole="button" disabled={previousDisabled}
                            style={[styles.secondaryButton, previousDisabled && styles.disabled]}
                            onPress={() => setPage(current => Math.max(0, current - 1))}>
                            <Text style={styles.secondaryText}>Previous</Text>
                        </TouchableOpacity>
                        <Text style={styles.date}>Page {page + 1} of {totalPages}</Text>
                        <TouchableOpacity accessibilityRole="button" disabled={nextDisabled}
                            style={[styles.secondaryButton, nextDisabled && styles.disabled]}
                            onPress={() => setPage(current => current + 1)}>
                            <Text style={styles.secondaryText}>Next</Text>
                        </TouchableOpacity>
                    </View>
                )}
            </View>
            <BenchDialog visible={requestedBuild !== null} label="Unsaved changes" onDismiss={() => setRequestedBuild(null)}>
                    <View style={styles.dialog}>
                        <Text accessibilityRole="header" style={styles.dialogTitle}>Unsaved changes</Text>
                        <Text style={styles.detail}>Opening {requestedBuild?.name} will replace the unsaved changes in My Build.</Text>
                        <TouchableOpacity accessibilityRole="button" style={styles.primaryButton} onPress={() => {
                            setRequestedBuild(null);
                            router.push('/my-build' as Href);
                        }}>
                            <Text style={styles.primaryText}>Go to My Build to save</Text>
                        </TouchableOpacity>
                        <TouchableOpacity accessibilityRole="button" style={styles.secondaryButton} onPress={() => {
                            const id = requestedBuild?.id;
                            setRequestedBuild(null);
                            if (id) void openBuild(id);
                        }}>
                            <Text style={styles.discardText}>Discard changes and open</Text>
                        </TouchableOpacity>
                        <TouchableOpacity accessibilityRole="button" style={styles.secondaryButton} onPress={() => setRequestedBuild(null)}>
                            <Text style={styles.secondaryText}>Cancel</Text>
                        </TouchableOpacity>
                    </View>
            </BenchDialog>
        </View>
    );
}

const styles = StyleSheet.create({
    container: { flex: 1, minHeight: 0, backgroundColor: bench.canvas },
    frame: { flex: 1, minHeight: 0, width: '100%', maxWidth: bench.contentWidth, alignSelf: 'center', paddingHorizontal: 14, paddingTop: 16, paddingBottom: 12, gap: 10 },
    frameWide: { paddingHorizontal: 28, paddingTop: 28, gap: 14 },
    heading: { gap: 4 },
    title: { color: bench.ink, fontSize: 29, lineHeight: 34, letterSpacing: -0.7, fontWeight: '800' },
    detail: { color: bench.muted, fontSize: 14, lineHeight: 20 },
    searchBar: { flexDirection: 'row', alignItems: 'stretch', gap: 8 },
    search: { flex: 1, minWidth: 0, minHeight: 44, borderWidth: 1, borderColor: bench.line, borderRadius: 6, backgroundColor: bench.surface, color: bench.ink, paddingHorizontal: 12, fontSize: 16 },
    listRegion: { flex: 1, minHeight: 0, overflow: 'hidden', backgroundColor: bench.surface, borderWidth: 1, borderColor: bench.line, borderRadius: 8 },
    results: { color: bench.ink, fontSize: 14, fontWeight: '700', paddingHorizontal: 12, paddingVertical: 12 },
    columns: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingHorizontal: 12, minHeight: 36, backgroundColor: bench.panel, borderTopWidth: 1, borderColor: bench.line },
    columnLabel: { color: bench.muted, fontSize: 12, fontWeight: '700' },
    list: { flex: 1, minHeight: 0 },
    divider: { borderTopWidth: 1, borderColor: bench.line },
    row: { minHeight: 64, flexDirection: 'row', alignItems: 'center', gap: 12, paddingHorizontal: 12, paddingVertical: 8 },
    rowNarrow: { flexWrap: 'wrap', columnGap: 10, rowGap: 6 },
    buildColumn: { flex: 1, minWidth: 0 },
    buildColumnNarrow: { flexBasis: '100%', gap: 2 },
    buildName: { color: bench.ink, fontSize: 15, lineHeight: 20, fontWeight: '800' },
    date: { color: bench.muted, fontSize: 13, lineHeight: 18, fontVariant: ['tabular-nums'] },
    amountColumn: { width: 110 },
    amountColumnNarrow: { flex: 1, minWidth: 56, width: 'auto' },
    amountLabel: { color: bench.muted, fontSize: 12, lineHeight: 16 },
    amount: { color: bench.ink, fontSize: 14, fontWeight: '700', fontVariant: ['tabular-nums'] },
    amountWide: { textAlign: 'right' },
    openColumn: { width: 140 },
    primaryButton: { backgroundColor: bench.cobalt, justifyContent: 'center', alignItems: 'center', minHeight: 44, borderRadius: 6, paddingHorizontal: 6 },
    primaryText: { color: bench.surface, fontSize: 13, fontWeight: '700' },
    secondaryButton: { minHeight: 44, justifyContent: 'center', alignItems: 'center', backgroundColor: bench.surface, borderColor: bench.line, borderWidth: 1, borderRadius: 6, paddingHorizontal: 12 },
    secondaryText: { color: bench.cobalt, fontSize: 13, fontWeight: '700' },
    disabled: { opacity: 0.45 },
    errorRow: { backgroundColor: bench.dangerTint },
    rowError: { paddingHorizontal: 12, paddingBottom: 8 },
    message: { justifyContent: 'center', alignItems: 'center', padding: 20, gap: 10 },
    emptyTitle: { color: bench.ink, fontWeight: '700', fontSize: 15 },
    emptyLink: { color: bench.cobalt, fontWeight: '700', textDecorationLine: 'underline', padding: 8 },
    pagination: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8 },
    dialog: { width: '100%', maxWidth: 420, alignSelf: 'center', padding: 16, gap: 10, backgroundColor: bench.surface, borderRadius: 8 },
    dialogTitle: { fontSize: 20, fontWeight: '800', color: bench.ink },
    discardText: { color: bench.danger, fontWeight: '700', fontSize: 13 },
});
