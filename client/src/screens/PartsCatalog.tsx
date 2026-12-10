import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ActivityIndicator, FlatList, Platform, ScrollView, StyleSheet, Text, TextInput, TouchableOpacity, View, useWindowDimensions } from 'react-native';
import { useInfiniteQuery, useQuery } from '@tanstack/react-query';
import { ApiError, getCatalogPart, getCatalogParts, getCatalogPriceRange, type CatalogPart } from '@/lib/api';
import { useBuild } from '@/hooks/useBuild';
import { useSession } from '@/auth/session-provider';
import type { Part } from '@/types/build';
import BuildCompatibilityPanel from '@/components/build-compatibility';
import RequestError from '@/components/request-error';
import BenchDialog from '@/components/bench-dialog';
import { bench, categoryName } from '@/constants/parts-bench';
import { Link, type Href } from 'expo-router';
import PriceRangeSlider from '@/components/PriceRangeSlider';

const PAGE_SIZE = 20;
const CATEGORIES = [
    'cpu', 'motherboard', 'video-card', 'memory', 'internal-hard-drive', 'power-supply', 'case',
    'cpu-cooler', 'case-fan', 'case-accessory', 'external-hard-drive', 'fan-controller',
    'headphones', 'keyboard', 'monitor', 'mouse', 'optical-drive', 'os', 'sound-card',
    'speakers', 'thermal-paste', 'ups', 'webcam', 'wired-network-card', 'wireless-network-card',
];

interface SpecFilterInputs {
    minCores: string;
    maxTdp: string;
    microarchitecture: string;
    socket: string;
    formFactor: string;
    minMemorySlots: string;
    chipset: string;
    minMemory: string;
    maxLength: string;
    minWattage: string;
    efficiency: string;
    modular: string;
    caseType: string;
    color: string;
}

const EMPTY_SPECS: SpecFilterInputs = {
    minCores: '', maxTdp: '', microarchitecture: '',
    socket: '', formFactor: '', minMemorySlots: '',
    chipset: '', minMemory: '', maxLength: '',
    minWattage: '', efficiency: '', modular: '',
    caseType: '', color: '',
};

const SPEC_FILTER_FIELDS: Record<string, { key: keyof SpecFilterInputs; placeholder: string; numeric?: boolean }[]> = {
    cpu: [
        { key: 'minCores', placeholder: 'Min cores', numeric: true },
        { key: 'maxTdp', placeholder: 'Max TDP (W)', numeric: true },
        { key: 'microarchitecture', placeholder: 'Architecture (e.g. Zen 4)' },
    ],
    motherboard: [
        { key: 'socket', placeholder: 'Socket (e.g. AM5)' },
        { key: 'formFactor', placeholder: 'Form factor (e.g. ATX)' },
        { key: 'minMemorySlots', placeholder: 'Min RAM slots', numeric: true },
    ],
    'video-card': [
        { key: 'chipset', placeholder: 'Chipset (e.g. RTX 4070)' },
        { key: 'minMemory', placeholder: 'Min VRAM (GB)', numeric: true },
        { key: 'maxLength', placeholder: 'Max length (mm)', numeric: true },
    ],
    'power-supply': [
        { key: 'minWattage', placeholder: 'Min wattage (W)', numeric: true },
        { key: 'efficiency', placeholder: 'Efficiency (e.g. 80+ Gold)' },
        { key: 'modular', placeholder: 'Modular (Full/Semi/No)' },
    ],
    case: [
        { key: 'caseType', placeholder: 'Type (e.g. ATX Mid Tower)' },
        { key: 'color', placeholder: 'Color (e.g. Black)' },
    ],
};

function parseNonNegativeInt(value: string): number | undefined {
    const trimmed = value.trim();
    if (!trimmed) return undefined;
    const parsed = Number(trimmed);
    return Number.isInteger(parsed) && parsed >= 0 ? parsed : undefined;
}

function parseNonNegativeFloat(value: string): number | undefined {
    const trimmed = value.trim();
    if (!trimmed) return undefined;
    const parsed = Number(trimmed);
    return Number.isFinite(parsed) && parsed >= 0 ? parsed : undefined;
}

/** Displays a searchable, category-filtered catalog of public PC parts. */
export default function PartsCatalog() {
    const wide = useWindowDimensions().width >= bench.wideAt;
    const [filtersOpen, setFiltersOpen] = useState(false);
    const [searchInput, setSearchInput] = useState('');
    const [search, setSearch] = useState('');
    const [category, setCategory] = useState('All');
    const selectedCategory = category === 'All' ? undefined : category;
    const [priceRange, setPriceRange] = useState<{ min: number; max: number } | null>(null);
    const [specInputs, setSpecInputs] = useState<SpecFilterInputs>(EMPTY_SPECS);
    const [specs, setSpecs] = useState<SpecFilterInputs>(EMPTY_SPECS);
    const [catalogChromeHidden, setCatalogChromeHidden] = useState(false);
    const [selectedPart, setSelectedPart] = useState<CatalogPart | null>(null);
    const lastScrollOffset = useRef(0);

    useEffect(() => {
        const timeout = setTimeout(() => setSpecs(specInputs), 250);
        return () => clearTimeout(timeout);
    }, [specInputs]);

    /** Handles the Category change */
    const handleCategoryChange = (nextCategory: string) => {
        setCategory(nextCategory);
        setSpecInputs(EMPTY_SPECS);
        setSpecs(EMPTY_SPECS);
    };

    const parsedSpecs = useMemo(() => ({
        minCores: parseNonNegativeInt(specs.minCores),
        maxTdp: parseNonNegativeInt(specs.maxTdp),
        microarchitecture: specs.microarchitecture.trim() || undefined,
        socket: specs.socket.trim() || undefined,
        formFactor: specs.formFactor.trim() || undefined,
        minMemorySlots: parseNonNegativeInt(specs.minMemorySlots),
        chipset: specs.chipset.trim() || undefined,
        minMemory: parseNonNegativeFloat(specs.minMemory),
        maxLength: parseNonNegativeFloat(specs.maxLength),
        minWattage: parseNonNegativeInt(specs.minWattage),
        efficiency: specs.efficiency.trim() || undefined,
        modular: specs.modular.trim() || undefined,
        caseType: specs.caseType.trim() || undefined,
        color: specs.color.trim() || undefined,
    }), [specs]);

    const hasSpecFilters = Object.values(parsedSpecs).some((v) => v !== undefined);
    const activeSpecFields = selectedCategory ? SPEC_FILTER_FIELDS[selectedCategory] : undefined;
    const [addedPartId, setAddedPartId] = useState<string | null>(null);
    const initialPrefetchKey = useRef<string | null>(null);
    const { addPart, removePart, selectedParts, getTotalPrice, hasUnsavedChanges } = useBuild();
    const { user } = useSession();
    const priceBounds = useQuery({
        queryKey: ['catalog-price-range'],
        queryFn: getCatalogPriceRange,
        staleTime: 5 * 60_000,
    });
    const partDetails = useQuery({
        queryKey: ['catalog-part-details', selectedPart?.part_id],
        queryFn: () => getCatalogPart(selectedPart!.part_id),
        enabled: selectedPart !== null,
        staleTime: 5 * 60_000,
    });
    // The detail endpoint was extended after the catalog endpoint. Treat a
    // response from an older deployed API as an empty specification list
    // instead of letting an absent field break the dialog.
    const compatibilitySpecifications = partDetails.data?.compatibility_specifications ?? [];
    const domainMin = priceBounds.data?.min_price ?? 0;
    const domainMax = priceBounds.data?.max_price ?? domainMin;
    const filterKey = `${search}\u0000${selectedCategory ?? ''}\u0000${priceRange?.min ?? ''}\u0000${priceRange?.max ?? ''}\u0000${JSON.stringify(parsedSpecs)}`;

    useEffect(() => {
        const timeout = setTimeout(() => setSearch(searchInput.trim()), 250);
        return () => clearTimeout(timeout);
    }, [searchInput]);

    const catalog = useInfiniteQuery({
        queryKey: ['catalog-parts', search, selectedCategory, priceRange?.min, priceRange?.max, parsedSpecs],
        queryFn: ({ pageParam, signal }) => getCatalogParts({
            q: search,
            category: selectedCategory,
            minPrice: priceRange?.min,
            maxPrice: priceRange?.max,
            ...parsedSpecs,
            page: pageParam,
            size: PAGE_SIZE,
            signal,
        }),
        initialPageParam: 0,
        getNextPageParam: (lastPage) => lastPage.page + 1 < lastPage.totalPages ? lastPage.page + 1 : undefined,
        staleTime: 60_000,
        gcTime: 5 * 60_000,
    });
    const {
        data: catalogData,
        hasNextPage: catalogHasNextPage,
        isFetchingNextPage: catalogIsFetchingNextPage,
        fetchNextPage: fetchNextCatalogPage,
    } = catalog;

    const parts = useMemo(() => catalogData?.pages.flatMap((page) => page.content) ?? [], [catalogData]);

    useEffect(() => {
        initialPrefetchKey.current = null;
    }, [filterKey]);

    useEffect(() => {
        if (!catalogData || catalogData.pages.length !== 1 || !catalogHasNextPage
            || catalogIsFetchingNextPage || initialPrefetchKey.current === filterKey) return;
        initialPrefetchKey.current = filterKey;
        void fetchNextCatalogPage();
    }, [catalogData, catalogHasNextPage, catalogIsFetchingNextPage, fetchNextCatalogPage, filterKey]);

    /** Adds the selected catalog entry to the shared active build. */
    const addToBuild = (catalogPart: CatalogPart) => {
        const part: Part = { ...catalogPart };
        addPart(part);
        setAddedPartId(catalogPart.part_id);
    };

    /** Clears catalog chrome while browsing downward, then restores it on the way back up. */
    const handleCatalogScroll = useCallback((offset: number) => {
        const previous = lastScrollOffset.current;
        const down = offset > previous + 12;
        const up = offset < previous - 8;
        if (offset <= 4 || up) setCatalogChromeHidden(false);
        else if (down && offset > 36) setCatalogChromeHidden(true);
        lastScrollOffset.current = offset;
    }, []);

    /** Aligns the information needed to compare entries across the list. */
    const renderPartRow = ({ item }: { item: CatalogPart }) => (
        <TouchableOpacity
            accessibilityRole="button"
            activeOpacity={0.72}
            style={[styles.partRow, !wide && styles.partRowNarrow]}
            onPress={() => setSelectedPart(item)}
        >
            <Text style={[styles.name, !wide && styles.nameNarrow]}>{item.name}</Text>
            <Text style={[styles.category, !wide && styles.categoryNarrow]}>{categoryName(item.category)}</Text>
            <Text style={[styles.price, !wide && styles.priceNarrow]}>{item.price == null ? 'Price unavailable' : `$${item.price.toFixed(2)}`}</Text>
            <Text style={[styles.detailsHint, !wide && styles.detailsHintNarrow]}>View details</Text>
        </TouchableOpacity>
    );

    /** Fetches and caches the next catalog page as the user approaches the list end. */
    const loadNextPage = useCallback(() => {
        if (catalogHasNextPage && !catalogIsFetchingNextPage) void fetchNextCatalogPage();
    }, [catalogHasNextPage, catalogIsFetchingNextPage, fetchNextCatalogPage]);

    const totalElements = catalogData?.pages[0]?.totalElements ?? 0;
    const hasFilters = search.length > 0 || category !== 'All' || priceRange !== null || hasSpecFilters;

    /** Applies slider bounds and omits the price filter when the full catalog range is selected. */
    const applyPriceRange = (range: { min: number; max: number }) => {
        setPriceRange(range.min <= domainMin && range.max >= domainMax ? null : range);
    };

    const clearSpecs = () => { setSpecInputs(EMPTY_SPECS); setSpecs(EMPTY_SPECS); };
    const clearFilters = () => {
        setSearchInput('');
        setSearch('');
        setPriceRange(null);
        handleCategoryChange('All');
    };

    const refreshCatalog = { label: 'Refresh catalog', onPress: () => { void catalog.refetch(); } };
    const partUnavailable = partDetails.error instanceof ApiError && partDetails.error.status === 404;
    const refreshPartCatalog = {
        label: 'Refresh catalog',
        onPress: () => {
            setSelectedPart(null);
            void catalog.refetch();
        },
    };

    const filterControls = (
        <View style={styles.filterControls}>
            {priceBounds.data && priceBounds.data.min_price !== null && priceBounds.data.max_price !== null ? (
                <PriceRangeSlider
                    key={`${domainMin}:${domainMax}:${priceRange?.min ?? ''}:${priceRange?.max ?? ''}`}
                    domainMin={domainMin} domainMax={domainMax} selectedMin={priceRange?.min ?? null}
                    selectedMax={priceRange?.max ?? null} onApply={applyPriceRange}
                />
            ) : priceBounds.isError ? (
                <RequestError error={priceBounds.error} resource="the catalog price range" warnAboutDraft={hasUnsavedChanges}
                    retry={{ label: 'Retry loading price range', onPress: () => { void priceBounds.refetch(); } }} />
            ) : priceBounds.isLoading ? (
                <ActivityIndicator accessibilityLabel="Loading price range" color={bench.cobalt} />
            ) : (
                <Text style={styles.muted}>No listed prices to filter.</Text>
            )}
            {selectedCategory && activeSpecFields && (
                <View style={styles.specFields}>
                    <Text accessibilityRole="header" style={styles.filterHeading}>{categoryName(selectedCategory)} specifications</Text>
                    {activeSpecFields.map(field => (
                        <TextInput key={field.key} accessibilityLabel={field.placeholder} placeholder={field.placeholder}
                            placeholderTextColor={bench.muted} keyboardType={field.numeric ? 'numeric' : 'default'}
                            value={specInputs[field.key]} style={styles.input}
                            onChangeText={value => setSpecInputs(current => ({ ...current, [field.key]: value }))}
                        />
                    ))}
                    {hasSpecFilters && <TouchableOpacity accessibilityRole="button" onPress={clearSpecs}>
                        <Text style={styles.link}>Clear specs</Text>
                    </TouchableOpacity>}
                </View>
            )}
        </View>
    );

    const categoryButtons = (isQuickRail: boolean) => ['All', ...CATEGORIES].map(item => {
        const selected = category === item;
        const selection = Platform.OS === 'web' ? { 'aria-pressed': selected } : { accessibilityState: { selected } };
        return (
            <TouchableOpacity key={item} {...selection} accessibilityRole="button"
                onPress={() => handleCategoryChange(item)} style={[styles.filter, isQuickRail && styles.quickFilter, selected && styles.activeFilter]}>
                <Text style={[styles.filterText, selected && styles.activeFilterText]}>
                    {item === 'All' ? 'All parts' : categoryName(item)}
                </Text>
            </TouchableOpacity>
        );
    });

    return (
        <View style={styles.container}>
            <View style={[styles.frame, wide && styles.frameWide]}>
                {!catalogChromeHidden && <View style={styles.catalogChrome}>
                    <View style={[styles.heading, wide && styles.headingWide]}>
                        <View style={styles.headingText}>
                            <Text accessibilityRole="header" style={styles.title}>PC Parts Catalog</Text>
                            <Text style={styles.muted}>Find components by category, price, or specification.</Text>
                        </View>
                        {user && <Link href={'/my-build' as Href} style={styles.buildLink}>
                            <Text style={styles.buildLabel}>My Build · </Text>
                            <Text style={styles.buildAmount}>${getTotalPrice().toFixed(2)}</Text>
                        </Link>}
                    </View>
                    {user && selectedParts.length > 0 && <BuildCompatibilityPanel compact />}
                    <View style={styles.searchBar}>
                        <TextInput accessibilityLabel="Search parts" placeholder="Search parts" placeholderTextColor={bench.muted}
                            selectionColor={bench.cobalt} value={searchInput} onChangeText={setSearchInput}
                            style={[styles.input, styles.search]} returnKeyType="search" />
                        {!wide && <TouchableOpacity accessibilityRole="button" accessibilityState={{ expanded: filtersOpen }}
                            style={[styles.secondary, filtersOpen && styles.secondaryActive]} onPress={() => setFiltersOpen(open => !open)}>
                            <Text style={styles.link}>{filtersOpen ? 'Hide filters' : 'Filters'}</Text>
                        </TouchableOpacity>}
                    </View>
                    {!wide && <ScrollView horizontal style={styles.categoryRail} contentContainerStyle={styles.quickFilters}
                        showsHorizontalScrollIndicator keyboardShouldPersistTaps="handled">
                        {categoryButtons(true)}
                    </ScrollView>}
                </View>}
                <View style={styles.catalogBody}>
                    {wide && <ScrollView style={styles.sidebar} contentContainerStyle={styles.sidebarContent} keyboardShouldPersistTaps="handled">
                        <Text accessibilityRole="header" style={styles.filterHeading}>Filters</Text>
                        {filterControls}
                        <View style={styles.specFields}>
                            <Text accessibilityRole="header" style={styles.filterHeading}>Category</Text>
                            {categoryButtons(false)}
                        </View>
                    </ScrollView>}
                    <View style={styles.listRegion}>
                        <View style={styles.results}>
                            <Text accessibilityRole="header" style={styles.resultsText}>
                                {catalogData ? `${totalElements.toLocaleString()} ${totalElements === 1 ? 'part' : 'parts'}` : 'Results'}
                            </Text>
                            {hasFilters && <TouchableOpacity accessibilityRole="button" onPress={clearFilters}><Text style={styles.link}>Clear filters</Text></TouchableOpacity>}
                        </View>
                        {wide && parts.length > 0 && <View style={styles.columnHeading}>
                            <Text style={[styles.columnLabel, styles.name]}>Part</Text>
                            <Text style={[styles.columnLabel, styles.category]}>Category</Text>
                            <Text style={[styles.columnLabel, styles.price]}>Price</Text>
                            <View style={styles.detailsColumn} />
                        </View>}
                        {catalog.isRefetchError && parts.length > 0 && <RequestError error={catalog.error}
                            resource="the parts catalog" warnAboutDraft={hasUnsavedChanges} retry={refreshCatalog} recover={refreshCatalog} />}
                        <FlatList
                            style={styles.partsList} data={parts} keyExtractor={item => item.part_id} renderItem={renderPartRow}
                            contentContainerStyle={styles.list} onEndReached={loadNextPage} onEndReachedThreshold={0.5}
                            onScroll={event => handleCatalogScroll(event.nativeEvent.contentOffset.y)} scrollEventThrottle={16}
                            keyboardShouldPersistTaps="handled"
                            ListHeaderComponent={!wide && filtersOpen ? filterControls : undefined}
                            ListFooterComponent={catalog.isFetchingNextPage ? (
                                <View style={styles.message}><ActivityIndicator color={bench.cobalt} /><Text style={styles.muted}>Loading more parts...</Text></View>
                            ) : catalog.isFetchNextPageError ? (
                                <View style={styles.message}><RequestError error={catalog.error} resource="more catalog parts"
                                    warnAboutDraft={hasUnsavedChanges} retry={{ label: 'Retry loading more parts', onPress: loadNextPage }}
                                    recover={refreshCatalog} /></View>
                            ) : undefined}
                            ListEmptyComponent={(
                                <View style={styles.message}>
                                    {catalog.isLoading ? <>
                                        <ActivityIndicator color={bench.cobalt} /><Text style={styles.muted}>Loading catalog...</Text>
                                    </> : catalog.isError ? <RequestError error={catalog.error} resource="the parts catalog"
                                        warnAboutDraft={hasUnsavedChanges} retry={refreshCatalog} recover={refreshCatalog} /> : <Text style={styles.muted}>{hasFilters ? 'No parts match those filters.' : 'No parts are available in the catalog yet.'}</Text>}
                                </View>
                            )}
                        />
                    </View>
                </View>
            </View>
            <BenchDialog visible={selectedPart !== null} label={selectedPart ? `${selectedPart.name} details` : 'Part details'} onDismiss={() => setSelectedPart(null)}>
                {selectedPart && <View style={styles.dialog}>
                    <View style={styles.dialogHeader}>
                        <View style={styles.dialogHeading}>
                            <Text accessibilityRole="header" style={styles.dialogTitle}>{selectedPart.name}</Text>
                            <Text style={styles.categoryLabel}>{categoryName(selectedPart.category)}</Text>
                        </View>
                        <TouchableOpacity accessibilityRole="button" accessibilityLabel="Close part details" style={styles.closeButton} onPress={() => setSelectedPart(null)}>
                            <Text style={styles.closeButtonText}>Close</Text>
                        </TouchableOpacity>
                    </View>
                    <ScrollView style={styles.dialogScroll} contentContainerStyle={styles.dialogBody} showsVerticalScrollIndicator>
                        <View style={styles.detailList}>
                            <View style={styles.detailRow}>
                                <Text style={styles.detailLabel}>Category</Text>
                                <Text style={styles.detailValue}>{categoryName(selectedPart.category)}</Text>
                            </View>
                            <View style={styles.detailRow}>
                                <Text style={styles.detailLabel}>Listed price</Text>
                                <Text style={styles.detailValue}>{selectedPart.price == null ? 'Unavailable' : `$${selectedPart.price.toFixed(2)}`}</Text>
                            </View>
                        </View>
                        <View style={styles.specificationSection}>
                            <Text accessibilityRole="header" style={styles.specificationHeading}>Compatibility specifications</Text>
                            {partDetails.isLoading ? <View style={styles.specificationMessage}>
                                <ActivityIndicator accessibilityLabel="Loading compatibility specifications" color={bench.cobalt} />
                                <Text style={styles.muted}>Loading rule inputs…</Text>
                            </View> : partDetails.isError ? <View style={styles.specificationMessage}>
                                <RequestError error={partDetails.error} resource="this part's specifications"
                                    missingMessage="This part is no longer available in the catalog." warnAboutDraft={hasUnsavedChanges}
                                    retry={{ label: 'Retry specifications', onPress: () => { void partDetails.refetch(); } }}
                                    recover={refreshPartCatalog} />
                            </View> : compatibilitySpecifications.length ? <View style={styles.specificationList}>
                                {compatibilitySpecifications.map(specification => <View key={specification.label} style={styles.detailRow}>
                                    <Text style={styles.detailLabel}>{specification.label}</Text>
                                    <Text style={styles.detailValue}>{specification.value}</Text>
                                </View>)}
                            </View> : <Text style={styles.muted}>This catalog entry has no compatibility specifications yet.</Text>}
                            {partDetails.data?.specification_verified === false && <Text style={styles.unverifiedHint}>These catalog values have not been verified yet.</Text>}
                        </View>
                    </ScrollView>
                    {partUnavailable ? selectedParts.some(part => part.part_id === selectedPart.part_id) && (
                        <TouchableOpacity accessibilityRole="button" style={styles.dialogAction} onPress={() => {
                            removePart(selectedPart.part_id);
                            setSelectedPart(null);
                        }}>
                            <Text style={styles.dialogActionText}>Remove from build</Text>
                        </TouchableOpacity>
                    ) : user ? <TouchableOpacity accessibilityRole="button" style={[styles.dialogAction, addedPartId === selectedPart.part_id && styles.addedButton]} onPress={() => addToBuild(selectedPart)}>
                        <Text style={[styles.dialogActionText, addedPartId === selectedPart.part_id && styles.addedText]}>{addedPartId === selectedPart.part_id ? 'Added to Build' : 'Add to Build'}</Text>
                    </TouchableOpacity> : <Text style={styles.signInHint}>Sign in to add this part to your build.</Text>}
                </View>}
            </BenchDialog>
        </View>
    );
}

const styles = StyleSheet.create({
    container: { flex: 1, minHeight: 0, backgroundColor: bench.canvas },
    frame: { flex: 1, minHeight: 0, width: '100%', maxWidth: bench.contentWidth, alignSelf: 'center', paddingHorizontal: 14, paddingTop: 16, gap: 10 },
    frameWide: { paddingHorizontal: 28, paddingTop: 28, gap: 14 },
    heading: { gap: 8 },
    catalogChrome: { gap: 10 },
    headingWide: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 16 },
    headingText: { flexShrink: 1, gap: 4 },
    title: { fontSize: 29, lineHeight: 34, letterSpacing: -0.7, fontWeight: '800', color: bench.ink },
    muted: { color: bench.muted, fontSize: 14, lineHeight: 20 },
    buildLink: { alignSelf: 'flex-start', color: bench.ink, backgroundColor: bench.cobaltTint, paddingHorizontal: 12, paddingVertical: 9, borderRadius: 6 },
    buildLabel: { color: bench.cobalt, fontWeight: '700' },
    buildAmount: { color: bench.ink, fontWeight: '800', fontVariant: ['tabular-nums'] },
    searchBar: { flexDirection: 'row', gap: 8, alignItems: 'stretch' },
    input: { minHeight: 44, minWidth: 0, borderWidth: 1, borderColor: bench.line, borderRadius: 6, backgroundColor: bench.surface, color: bench.ink, paddingHorizontal: 12, paddingVertical: 8 },
    search: { flex: 1, fontSize: 16 },
    secondary: { minHeight: 40, justifyContent: 'center', paddingHorizontal: 12, borderRadius: 6, backgroundColor: bench.surface, borderColor: bench.line, borderWidth: 1 },
    secondaryActive: { backgroundColor: bench.cobaltTint, borderColor: bench.cobalt },
    link: { color: bench.cobalt, fontSize: 13, fontWeight: '700' },
    categoryRail: { flexGrow: 0, flexShrink: 0, height: 46 },
    quickFilters: { alignItems: 'flex-start', gap: 6 },
    filter: { minHeight: 38, justifyContent: 'center', paddingHorizontal: 9, borderRadius: 5 },
    quickFilter: { minHeight: 40, flexShrink: 0, backgroundColor: bench.surface, borderWidth: 1, borderColor: bench.line },
    activeFilter: { backgroundColor: bench.cobaltTint, borderColor: bench.cobalt },
    filterText: { color: bench.muted, fontSize: 13, fontWeight: '600' },
    activeFilterText: { color: bench.cobalt, fontWeight: '800' },
    catalogBody: { flex: 1, minHeight: 0, flexDirection: 'row', gap: 16, paddingBottom: 12 },
    sidebar: { width: 224, flexGrow: 0, backgroundColor: bench.surface, borderColor: bench.line, borderWidth: 1, borderRadius: 8 },
    sidebarContent: { padding: 12, gap: 12 },
    filterHeading: { color: bench.ink, fontSize: 15, fontWeight: '700' },
    filterControls: { backgroundColor: bench.panel, borderBottomWidth: 1, borderColor: bench.line, padding: 12, gap: 12 },
    specFields: { gap: 6 },
    listRegion: { flex: 1, minWidth: 0, minHeight: 0, backgroundColor: bench.surface, borderColor: bench.line, borderWidth: 1, borderRadius: 8, overflow: 'hidden' },
    results: { minHeight: 44, paddingHorizontal: 12, flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
    resultsText: { color: bench.ink, fontSize: 14, fontWeight: '700' },
    partsList: { flex: 1, minHeight: 0, width: '100%' },
    list: { flexGrow: 1 },
    columnHeading: { flexDirection: 'row', alignItems: 'center', gap: 12, paddingHorizontal: 12, minHeight: 36, backgroundColor: bench.panel, borderTopWidth: 1, borderColor: bench.line },
    partRow: { flexDirection: 'row', alignItems: 'center', gap: 12, padding: 12, minHeight: 60, borderTopWidth: 1, borderColor: bench.line },
    partRowNarrow: { flexWrap: 'wrap', columnGap: 8, rowGap: 8 },
    name: { flex: 1, minWidth: 0, color: bench.ink, fontSize: 15, lineHeight: 20, fontWeight: '700' },
    nameNarrow: { flexBasis: '100%' },
    category: { width: 120, color: bench.muted, fontSize: 13 },
    categoryNarrow: { flexGrow: 1, width: 'auto' },
    price: { width: 96, color: bench.ink, fontSize: 15, fontWeight: '700', fontVariant: ['tabular-nums'], textAlign: 'right' },
    priceNarrow: { width: 'auto' },
    columnLabel: { fontSize: 12, fontWeight: '700', color: bench.muted },
    detailsColumn: { width: 96 },
    detailsHint: { width: 96, color: bench.cobalt, fontSize: 13, fontWeight: '700', textAlign: 'right' },
    detailsHintNarrow: { width: 'auto', marginLeft: 'auto' },
    dialog: { width: '100%', maxWidth: 480, maxHeight: '86%', alignSelf: 'center', backgroundColor: bench.surface, borderRadius: 8, padding: 20, gap: 20 },
    dialogHeader: { flexDirection: 'row', alignItems: 'flex-start', justifyContent: 'space-between', gap: 12 },
    dialogHeading: { flex: 1, minWidth: 0, gap: 5 },
    dialogTitle: { color: bench.ink, fontSize: 21, lineHeight: 27, fontWeight: '800' },
    categoryLabel: { color: bench.cobalt, fontSize: 13, fontWeight: '700' },
    closeButton: { minHeight: 36, justifyContent: 'center', paddingHorizontal: 8, borderRadius: 6 },
    closeButtonText: { color: bench.cobalt, fontSize: 13, fontWeight: '700' },
    detailList: { borderTopWidth: 1, borderBottomWidth: 1, borderColor: bench.line },
    dialogScroll: { flexShrink: 1 },
    dialogBody: { gap: 20 },
    specificationSection: { gap: 10 },
    specificationHeading: { color: bench.ink, fontSize: 15, fontWeight: '800' },
    specificationList: { borderTopWidth: 1, borderBottomWidth: 1, borderColor: bench.line },
    specificationMessage: { minHeight: 48, justifyContent: 'center', gap: 8 },
    detailRow: { minHeight: 48, flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 16 },
    detailLabel: { color: bench.muted, fontSize: 14 },
    detailValue: { flexShrink: 1, color: bench.ink, fontSize: 15, fontWeight: '700', textAlign: 'right', fontVariant: ['tabular-nums'] },
    dialogAction: { minHeight: 46, backgroundColor: bench.cobalt, borderRadius: 6, alignItems: 'center', justifyContent: 'center' },
    dialogActionText: { color: bench.surface, fontSize: 15, fontWeight: '800' },
    addedButton: { backgroundColor: bench.cobaltTint },
    addedText: { color: bench.cobalt },
    signInHint: { color: bench.muted, fontSize: 14, lineHeight: 20 },
    unverifiedHint: { color: bench.warning, fontSize: 13, lineHeight: 18 },
    message: { alignItems: 'center', padding: 24, gap: 12 },
});
