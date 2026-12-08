import { useState } from 'react';
import { Alert, Platform, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { useSession } from '@/auth/session-provider';
import BenchAction from '@/components/bench-action';
import { benchLayout } from '@/constants/bench-layout';
import { bench } from '@/constants/parts-bench';
import { updateProfile, deleteAccount, ApiError } from '@/lib/api';

/** Edits the active account and provides sign-out and account deletion. */
export default function UserProfile() {
    const { user } = useSession();
    if (!user) return null;
    return <ProfileForm key={user.id} />;
}

function ProfileForm() {
    const { user, refresh, logout } = useSession();
    const [displayName, setDisplayName] = useState(user?.display_name ?? '');
    const [savedName, setSavedName] = useState(user?.display_name ?? '');
    const [isSaving, setIsSaving] = useState(false);
    const [isDeleting, setIsDeleting] = useState(false);
    const [message, setMessage] = useState('');
    const [error, setError] = useState('');
    if (!user) return null;

    const handleSave = async () => {
        setIsSaving(true);
        setMessage('');
        setError('');
        try {
            const updated = await updateProfile(displayName);
            const name = updated.display_name ?? '';
            setDisplayName(name);
            setSavedName(name);
            setMessage('Profile updated successfully!');
            await refresh();
        } catch (failure) {
            setError(failure instanceof ApiError ? failure.message : 'Failed to update profile.');
        } finally {
            setIsSaving(false);
        }
    };

    const executeDelete = async () => {
        setIsDeleting(true);
        setError('');
        try {
            await deleteAccount();
            await logout();
        } catch (failure) {
            setError(failure instanceof ApiError ? failure.message : 'Failed to delete account.');
            setIsDeleting(false);
        }
    };

    const confirmDelete = () => {
        const warning = 'This permanently deletes your account and all saved PC builds.';
        if (Platform.OS === 'web') {
            if (window.confirm(warning)) void executeDelete();
        } else {
            Alert.alert('Delete account?', warning, [
                { text: 'Cancel', style: 'cancel' },
                { text: 'Delete account', style: 'destructive', onPress: () => { void executeDelete(); } },
            ]);
        }
    };

    return (
        <ScrollView style={benchLayout.screen} contentContainerStyle={[benchLayout.frame, styles.profile]}
            keyboardShouldPersistTaps="handled">
            <View style={styles.header}>
                <Text accessibilityRole="header" style={benchLayout.title}>Your Profile</Text>
                <BenchAction label="Log out" tone="secondary" disabled={isSaving || isDeleting} onPress={() => { void logout(); }} />
            </View>
            {error && <Text accessibilityRole="alert" style={benchLayout.error}>{error}</Text>}
            {message && <Text accessibilityLiveRegion="polite" style={styles.success}>{message}</Text>}
            <View style={benchLayout.panel}>
                <Text accessibilityRole="header" style={benchLayout.subtitle}>Account details</Text>
                <Text style={styles.label}>Email address</Text>
                <Text selectable style={benchLayout.text}>{user.email}</Text>
                <Text style={styles.label}>Display name</Text>
                <TextInput accessibilityLabel="Display name" style={benchLayout.input}
                    value={displayName} onChangeText={setDisplayName} placeholder="Enter display name"
                    placeholderTextColor={bench.muted} selectionColor={bench.cobalt} editable={!isSaving && !isDeleting} />
                <View style={styles.actions}>
                    <BenchAction label={isSaving ? 'Saving…' : 'Save Changes'} onPress={() => { void handleSave(); }}
                        disabled={isSaving || isDeleting || displayName === savedName} />
                </View>
            </View>
            <View style={[benchLayout.panel, styles.dangerPanel]}>
                <Text accessibilityRole="header" style={styles.dangerTitle}>Delete account</Text>
                <Text style={benchLayout.text}>This permanently deletes your account and all saved PC builds.</Text>
                <View style={styles.actions}>
                    <BenchAction label={isDeleting ? 'Deleting…' : 'Delete Account'} tone="danger"
                        onPress={confirmDelete} disabled={isDeleting || isSaving} />
                </View>
            </View>
        </ScrollView>
    );
}

const styles = StyleSheet.create({
    profile: { maxWidth: 720 },
    header: { flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', justifyContent: 'space-between', gap: 8 },
    label: { color: bench.muted, fontSize: 14, fontWeight: '700' },
    actions: { alignItems: 'flex-start' },
    success: { color: bench.success, fontSize: 14 },
    dangerPanel: { backgroundColor: bench.dangerTint },
    dangerTitle: { color: bench.danger, fontSize: 17, fontWeight: '800' },
});
