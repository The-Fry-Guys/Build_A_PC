import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useBuild } from './useBuild';
import { useSession } from '@/auth/session-provider';
import { previewCompatibility } from '@/lib/api';

/** Shares debounced, cancellable results scoped to the account and exact draft selection. */
export function useBuildCompatibility() {
  const { selectedParts } = useBuild();
  const { user } = useSession();
  const selection = JSON.stringify(selectedParts.map(part => ({ partId: part.part_id, quantity: part.quantity ?? 1 }))
    .sort((a, b) => a.partId.localeCompare(b.partId)));
  const [settled, setSettled] = useState('');
  useEffect(() => {
    const timer = setTimeout(() => setSettled(selection), 300);
    return () => clearTimeout(timer);
  }, [selection]);
  const query = useQuery({
    queryKey: ['build-compatibility', user?.id, selection],
    queryFn: ({ signal }) => previewCompatibility(JSON.parse(selection), signal),
    enabled: !!user && selectedParts.length > 0 && selection === settled,
    staleTime: 30_000,
  });
  const empty = selectedParts.length === 0;
  const checking = !empty && (selection !== settled || query.isPending || query.isFetching);
  return { ...query, empty, checking, data: checking || empty || query.isError ? undefined : query.data };
}
