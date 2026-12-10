import React, { useRef, useState, type ComponentRef } from 'react';
import { useRouter, type Href } from 'expo-router';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ScrollView, StyleSheet, Text, TextInput, TouchableOpacity, View, useWindowDimensions } from 'react-native';

import { useBuild } from '@/hooks/useBuild';
import { useSession } from '@/auth/session-provider';
import { ApiError, createSavedBuild, getSavedBuild, updateSavedBuild } from '@/lib/api';
import BuildCompatibilityPanel, { issueLabel } from '@/components/build-compatibility';
import { useBuildCompatibility } from '@/hooks/use-build-compatibility';
import { supportsMultiple } from '@/hooks/build-context';
import type { Part } from '@/types/build';
import { bench, categoryName } from '@/constants/parts-bench';
import RequestError from '@/components/request-error';
import BenchDialog from '@/components/bench-dialog';

/** Shows the active PC build, its budget status, and saved-build actions. */
export default function ActiveBuild() {
    const router = useRouter();
    const queryClient = useQueryClient();
    const { user } = useSession();
    const { buildId, budget, selectedParts, buildName, setBudget, loadBuild, removePart, setQuantity, getTotalPrice, hasUnsavedChanges } = useBuild();
    const compatibility = useBuildCompatibility();
    const issues = compatibility.data?.checks.filter(check => check.outcome !== 'COMPATIBLE') ?? [];
    const wide = useWindowDimensions().width >= bench.wideAt;
    const scroll = useRef<ComponentRef<typeof ScrollView>>(null);
    const compatibilityTop = useRef(0);
    const issuePositions = useRef<Record<string, number>>({});
    const [budgetOpen, setBudgetOpen] = useState(false);
    const [budgetText, setBudgetText] = useState(budget === null ? '' : String(budget));
    const [budgetError, setBudgetError] = useState('');
    const [finalizeOpen, setFinalizeOpen] = useState(false);
    const [nameText, setNameText] = useState(buildName);
    const [saveError, setSaveError] = useState('');
    const total = getTotalPrice();
    const remaining = budget === null ? null : Number((budget - total).toFixed(2));
    const hasUnpricedParts = selectedParts.some(part => part.price == null);
    // Keep a subscribed baseline while editing; inactive queries are collected immediately.
    const savedBuild = useQuery({
        queryKey: ['saved-build', user?.id, buildId],
        queryFn: () => getSavedBuild(buildId!),
        enabled: user !== null && buildId !== null,
    });
    const saveBuild = useMutation({
        mutationFn: ({ name, asNew }: { name: string; asNew: boolean }) => {
            const input = {
                name,
                budget,
                parts: selectedParts.map((part) => ({ partId: part.part_id, quantity: part.quantity ?? 1 })),
            };
            return buildId && !asNew
                ? updateSavedBuild(buildId, input, savedBuild.data)
                : createSavedBuild(input);
        },
        onSuccess: (saved) => {
            loadBuild(saved.id, saved.name, saved.budget, saved.parts);
            setFinalizeOpen(false);
            setSaveError('');
            void queryClient.invalidateQueries({ queryKey: ['saved-builds'] });
            void queryClient.invalidateQueries({ queryKey: ['saved-build', user?.id, saved.id] });
            router.push('/builds' as Href);
        },
    });

    /** Validates and stores a budget before it is persisted with the next build save. */
    const submitBudget = () => {
        const value = budgetText.trim();
        if (!/^\d{1,8}(\.\d{1,2})?$/.test(value)) {
            setBudgetError('Enter a budget with up to 8 whole digits and 2 decimal places.');
            return;
        }
        setBudget(Number(value));
        setBudgetError('');
        setBudgetOpen(false);
    };

    const saveStatus = saveBuild.error instanceof ApiError ? saveBuild.error.status : undefined;
    const missingSavedBuild = saveStatus === 404 && buildId !== null && !saveBuild.variables?.asNew;
    const showSubmit = saveStatus !== 401 && saveStatus !== 403 && saveStatus !== 404;

    /** Saves the build under its chosen name and opens the saved-build directory. */
    const submitBuild = (asNew = false) => {
        const name = nameText.trim();
        if (!name || name.length > 255) {
            setSaveError('Enter a build name with 1 to 255 characters.');
            return;
        }
        setSaveError('');
        saveBuild.mutate({ name, asNew });
    };

    /** Renders one selected part with quantities and links to the checks that reference it. */
    const renderSelectedPart = (item: Part) => {
        const quantity = item.quantity ?? 1;
        return (
            <View key={item.part_id} style={[styles.partRow, !wide && styles.partRowNarrow]}>
                <View style={[styles.partInfo, !wide && styles.partInfoNarrow]}>
                    <Text style={styles.category}>{categoryName(item.category)}</Text>
                    <Text style={styles.name}>{item.name}</Text>
                    {issues.map((issue, index) => issue.part_ids.includes(item.part_id) && (
                        <TouchableOpacity key={issue.code} accessibilityRole="button"
                            accessibilityLabel={`View ${issueLabel(issue, index)} for ${item.name}`}
                            style={styles.issueButton} onPress={() => scroll.current?.scrollTo({
                                y: compatibilityTop.current + (issuePositions.current[issue.code] ?? 0), animated: false,
                            })}>
                            <Text style={[styles.issueText, issue.outcome === 'INCOMPATIBLE' && issue.impact === 'HARD_CONFLICT' && styles.conflictText]}>
                                {issueLabel(issue, index)}
                            </Text>
                        </TouchableOpacity>
                    ))}
                </View>
                <View style={styles.quantityCell}>
                    {supportsMultiple(item.category) ? (
                        <View style={styles.quantityControls}>
                            <TouchableOpacity accessibilityRole="button" accessibilityLabel={`Decrease quantity of ${item.name}`}
                                disabled={quantity <= 1} style={[styles.stepper, quantity <= 1 && styles.disabled]}
                                onPress={() => setQuantity(item.part_id, quantity - 1)}>
                                <Text style={styles.secondaryButtonText}>−</Text>
                            </TouchableOpacity>
                            <Text style={styles.quantity}>{quantity}</Text>
                            <TouchableOpacity accessibilityRole="button" accessibilityLabel={`Increase quantity of ${item.name}`}
                                disabled={quantity >= 2147483647} style={[styles.stepper, quantity >= 2147483647 && styles.disabled]}
                                onPress={() => setQuantity(item.part_id, quantity + 1)}>
                                <Text style={styles.secondaryButtonText}>+</Text>
                            </TouchableOpacity>
                        </View>
                    ) : <Text style={styles.quantity}>Qty {quantity}</Text>}
                    {item.category.toLowerCase() === 'memory' && <Text style={styles.category}>Memory kits</Text>}
                </View>
                <Text style={[styles.price, !wide && styles.priceNarrow]}>
                    {item.price == null ? 'Price unavailable' : `$${(item.price * quantity).toFixed(2)}`}
                </Text>
                <TouchableOpacity accessibilityRole="button" style={styles.removeButton} onPress={() => removePart(item.part_id)}>
                    <Text style={styles.removeButtonText}>Remove</Text>
                </TouchableOpacity>
            </View>
        );
    };

    const summary = (
        <View style={[styles.summary, !wide && styles.summaryNarrow]}>
            <View style={[styles.summaryContents, !wide && styles.summaryContentsNarrow]}>
                <View style={styles.summaryNumbers}>
                    <Text accessibilityRole="header" style={styles.summaryLabel}>Build total{hasUnpricedParts ? ' · listed prices' : ''}</Text>
                    <Text accessibilityLabel={budget === null ? `Build total ${total.toFixed(2)} dollars, no budget set` : `Build spending ${total.toFixed(2)} of ${budget.toFixed(2)} dollars`}
                        style={[styles.totalText, !wide && styles.totalTextNarrow]}>
                        {budget === null ? `$${total.toFixed(2)}` : `$${total.toFixed(2)}/$${budget.toFixed(2)}`}
                    </Text>
                    <Text style={[styles.summaryNote, remaining !== null && remaining < 0 && styles.overBudget]}>{remaining === null
                        ? 'No budget set'
                        : `$${Math.abs(remaining).toFixed(2)} ${remaining < 0 ? 'over budget' : 'remaining'}`}</Text>
                </View>
                <View style={[styles.summaryActions, !wide && styles.summaryActionsNarrow]}>
                    {selectedParts.length > 0 && <TouchableOpacity accessibilityRole="button" style={[styles.primaryButton, styles.saveButton]} onPress={() => {
                        setNameText(buildName);
                        saveBuild.reset();
                        setSaveError('');
                        setFinalizeOpen(true);
                    }}>
                        <Text style={styles.buttonText}>{buildId ? 'Save Build' : 'Finalize Build'}</Text>
                    </TouchableOpacity>}
                    <TouchableOpacity accessibilityRole="button" accessibilityState={{ expanded: budgetOpen }} style={styles.summarySecondary} onPress={() => {
                        setBudgetText(budget === null ? '' : String(budget));
                        setBudgetError('');
                        setBudgetOpen(open => !open);
                    }}>
                        <Text style={styles.summarySecondaryText}>{budget === null ? 'Set Budget' : 'Edit Budget'}</Text>
                    </TouchableOpacity>
                </View>
            </View>
            {budgetOpen && <View style={styles.budgetPanel}>
                <Text style={styles.label}>Maximum budget ($)</Text>
                <TextInput accessibilityLabel="Maximum budget" value={budgetText} onChangeText={setBudgetText} keyboardType="decimal-pad"
                    selectionColor={bench.cobalt} placeholderTextColor={bench.muted} placeholder="e.g. 1500.00" style={styles.input} />
                {budgetError ? <Text accessibilityRole="alert" style={styles.error}>{budgetError}</Text> : null}
                <View style={styles.actions}>
                    <TouchableOpacity accessibilityRole="button" style={styles.primaryButton} onPress={submitBudget}><Text style={styles.buttonText}>Submit budget</Text></TouchableOpacity>
                    <TouchableOpacity accessibilityRole="button" style={styles.secondaryButton} onPress={() => { setBudgetError(''); setBudgetOpen(false); }}><Text style={styles.secondaryButtonText}>Cancel</Text></TouchableOpacity>
                </View>
            </View>}
        </View>
    );

    return <View style={styles.container}>
        <View style={[styles.frame, wide && styles.frameWide]}>
            <Text accessibilityRole="header" style={styles.title}>{buildName}</Text>
            <View style={[styles.workspace, wide && styles.workspaceWide]}>
                <ScrollView ref={scroll} style={styles.scroll} contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
                    <View onLayout={event => { compatibilityTop.current = event.nativeEvent.layout.y; }}>
                        <BuildCompatibilityPanel onIssueLayout={(code, top) => { issuePositions.current[code] = top; }} />
                    </View>
                    <View style={styles.partList}>
                        <View style={styles.partsHeading}>
                            <Text accessibilityRole="header" style={styles.sectionTitle}>Selected parts</Text>
                            <Text style={styles.category}>{selectedParts.length} {selectedParts.length === 1 ? 'component' : 'components'}</Text>
                        </View>
                        {selectedParts.length === 0
                            ? <Text style={styles.emptyText}>No parts selected yet. Go to the catalog to add parts.</Text>
                            : selectedParts.map(renderSelectedPart)}
                    </View>
                </ScrollView>
                {wide ? <ScrollView style={styles.summaryRail} contentContainerStyle={styles.summaryRailContent} keyboardShouldPersistTaps="handled">{summary}</ScrollView> : summary}
            </View>
        </View>

        <BenchDialog visible={finalizeOpen} label={buildId ? 'Save your changes' : 'Name your build'} onDismiss={() => setFinalizeOpen(false)}>
                <View style={styles.modalCard}>
                    <Text style={styles.modalTitle}>{buildId ? 'Save your changes' : 'Name your build'}</Text>
                    <Text style={styles.label}>Build name</Text>
                    <TextInput accessibilityLabel="Build name" value={nameText} onChangeText={value => { setNameText(value); setSaveError(''); }} maxLength={255} style={styles.input} />
                    {saveError && <Text accessibilityRole="alert" style={styles.error}>{saveError}</Text>}
                    {saveBuild.error && <RequestError error={saveBuild.error} resource="this build"
                            missingMessage={missingSavedBuild ? 'This saved build is no longer available. You can save your changes as a new build.' : undefined}
                            warnAboutDraft={hasUnsavedChanges || nameText.trim() !== buildName}
                            recover={missingSavedBuild
                                ? { label: 'Save as new build', onPress: () => submitBuild(true) }
                                : { label: 'Return to build', onPress: () => setFinalizeOpen(false) }} />}
                    <View style={styles.actions}>
                        {(showSubmit || saveBuild.isPending) && <TouchableOpacity accessibilityRole="button"
                            disabled={saveBuild.isPending} style={styles.primaryButton} onPress={() => submitBuild(saveBuild.variables?.asNew)}>
                            <Text style={styles.buttonText}>{saveBuild.isPending ? 'Saving…' : saveBuild.error ? 'Retry save' : 'Submit'}</Text>
                        </TouchableOpacity>}
                        <TouchableOpacity accessibilityRole="button" disabled={saveBuild.isPending} style={styles.secondaryButton} onPress={() => setFinalizeOpen(false)}>
                            <Text style={styles.secondaryButtonText}>Cancel</Text>
                        </TouchableOpacity>
                    </View>
                </View>
        </BenchDialog>
    </View>;
}

const styles = StyleSheet.create({
    container: { flex: 1, minHeight: 0, backgroundColor: bench.canvas },
    frame: { flex: 1, minHeight: 0, width: '100%', maxWidth: bench.contentWidth, alignSelf: 'center', paddingHorizontal: 14, paddingTop: 16, gap: 12 },
    frameWide: { paddingHorizontal: 28, paddingTop: 28, gap: 16 },
    title: { color: bench.ink, fontSize: 29, lineHeight: 34, letterSpacing: -0.7, fontWeight: '800' },
    workspace: { flex: 1, minHeight: 0, gap: 8 },
    workspaceWide: { flexDirection: 'row', gap: 16 },
    scroll: { flex: 1, minWidth: 0, minHeight: 0 },
    content: { gap: 12, paddingBottom: 12 },
    summaryRail: { width: 300, flexGrow: 0 },
    summaryRailContent: { paddingBottom: 12 },
    summary: { backgroundColor: bench.navy, padding: 16, gap: 10, borderRadius: 8 },
    summaryNarrow: { padding: 10, marginBottom: 10 },
    summaryContents: { gap: 16 },
    summaryContentsNarrow: { flexDirection: 'row', alignItems: 'center', gap: 8 },
    summaryNumbers: { flexShrink: 1, minWidth: 0, gap: 4 },
    summaryLabel: { fontSize: 13, color: bench.onNavy, fontWeight: '700' },
    totalText: { fontSize: 25, fontWeight: '800', color: bench.surface, fontVariant: ['tabular-nums'] },
    totalTextNarrow: { fontSize: 18 },
    summaryNote: { color: bench.onNavy, fontSize: 13 },
    overBudget: { color: '#ffbcaf' },
    summaryActions: { gap: 6 },
    summaryActionsNarrow: { marginLeft: 'auto', flexShrink: 0 },
    saveButton: { minHeight: 42 },
    summarySecondary: { alignItems: 'center', justifyContent: 'center', minHeight: 36, paddingHorizontal: 8 },
    summarySecondaryText: { color: bench.onNavy, fontWeight: '700', fontSize: 13 },
    label: { fontSize: 14, fontWeight: '700', color: bench.ink },
    emptyText: { fontSize: 14, color: bench.muted, textAlign: 'center', padding: 24 },
    budgetPanel: { backgroundColor: bench.surface, borderRadius: 6, padding: 12, gap: 8 },
    input: { borderWidth: 1, borderColor: bench.line, borderRadius: 6, backgroundColor: bench.surface, color: bench.ink, paddingHorizontal: 10, minHeight: 42 },
    actions: { flexDirection: 'row', flexWrap: 'wrap', gap: 8 },
    primaryButton: { backgroundColor: bench.cobalt, paddingHorizontal: 12, paddingVertical: 9, minHeight: 40, borderRadius: 6, alignItems: 'center', justifyContent: 'center' },
    secondaryButton: { backgroundColor: bench.cobaltTint, paddingHorizontal: 12, minHeight: 40, borderRadius: 6, justifyContent: 'center' },
    secondaryButtonText: { color: bench.cobalt, fontWeight: '700' },
    buttonText: { color: bench.surface, fontWeight: '700', fontSize: 13 },
    error: { color: bench.danger },
    partList: { backgroundColor: bench.surface, borderRadius: 8, borderWidth: 1, borderColor: bench.line, overflow: 'hidden' },
    partsHeading: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', padding: 12, gap: 8 },
    sectionTitle: { fontSize: 16, fontWeight: '800', color: bench.ink },
    partRow: { padding: 12, flexDirection: 'row', alignItems: 'center', gap: 10, borderTopWidth: 1, borderColor: bench.line },
    partRowNarrow: { flexWrap: 'wrap', rowGap: 6 },
    partInfo: { flex: 1, minWidth: 0, gap: 3 },
    partInfoNarrow: { flexBasis: '100%' },
    category: { fontSize: 12, color: bench.muted, fontWeight: '600' },
    name: { fontSize: 15, lineHeight: 20, fontWeight: '700', color: bench.ink },
    issueButton: { paddingVertical: 6, alignSelf: 'flex-start' },
    issueText: { color: bench.warning, fontWeight: '700', fontSize: 13, textDecorationLine: 'underline' },
    conflictText: { color: bench.danger },
    price: { width: 92, fontSize: 14, color: bench.ink, fontWeight: '700', fontVariant: ['tabular-nums'], textAlign: 'right' },
    priceNarrow: { flex: 1, minWidth: 65, width: 'auto' },
    quantityCell: { width: 112, alignItems: 'center', gap: 3 },
    quantityControls: { flexDirection: 'row', alignItems: 'center', gap: 5 },
    quantity: { fontSize: 13, color: bench.ink, fontVariant: ['tabular-nums'] },
    stepper: { minWidth: 36, height: 40, borderRadius: 5, backgroundColor: bench.cobaltTint, justifyContent: 'center', alignItems: 'center' },
    disabled: { opacity: 0.5 },
    removeButton: { minHeight: 40, justifyContent: 'center', paddingHorizontal: 8 },
    removeButtonText: { color: bench.danger, fontWeight: '700', fontSize: 13 },
    modalCard: { width: '100%', maxWidth: 480, alignSelf: 'center', backgroundColor: bench.surface, borderRadius: 8, padding: 20, gap: 12 },
    modalTitle: { fontSize: 20, fontWeight: '800', color: bench.ink },
});
