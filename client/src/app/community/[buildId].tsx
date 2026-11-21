import { useLocalSearchParams } from 'expo-router';
import BuildReviews from '../../screens/BuildReviews';
import { useSession } from '../../auth/session-provider'; // adjust hook name if different

export default function BuildReviewsRoute() {
    const { buildId, buildName, author } = useLocalSearchParams<{
        buildId: string;
        buildName?: string;
        author?: string;
    }>();
    const { user } = useSession();

    if (!buildId) return null;

    return (
        <BuildReviews
            buildId = {buildId}
            buildName = {buildName}
            author = {author}
            currentUser = {user}
        />
    );
}