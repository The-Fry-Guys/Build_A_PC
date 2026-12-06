import React, { createContext, useMemo, useState, type ReactNode } from 'react';
import type { Part } from '@/types/build';

/** Holds the user's in-progress component selection across catalog and build routes. */
export interface BuildState {
  buildId: string | null;
  budget: number | null;
  selectedParts: Part[];
  buildName: string;
  setBuildId: (id: string | null) => void;
  setBudget: (budget: number | null) => void;
  setBuildName: (name: string) => void;
  loadBuild: (id: string, name: string, budget: number | null, parts: Part[]) => void;
  addPart: (part: Part) => void;
  removePart: (partId: string) => void;
  setQuantity: (partId: string, quantity: number) => void;
  clearBuild: () => void;
  getTotalPrice: () => number;
}

/** Categories whose physical quantities are evaluated by the compatibility rules. */
export function supportsMultiple(category: string): boolean {
  return ['internal-hard-drive', 'memory', 'case-fan', 'video-card'].includes(normalizeCategory(category));
}

function normalizeCategory(category: string): string {
  return category.trim().toLowerCase().replace(/[ _]+/g, '-');
}

export const BuildContext = createContext<BuildState | null>(null);

/** Creates the state and actions shared by a build provider. */
export function useBuildState(): BuildState {
  const [buildId, setBuildId] = useState<string | null>(null);
  const [budget, setBudget] = useState<number | null>(null);
  const [selectedParts, setSelectedParts] = useState<Part[]>([]);
  const [buildName, setBuildName] = useState('My Custom PC');

  return useMemo(() => ({
    buildId,
    budget,
    selectedParts,
    buildName,
    setBuildId,
    setBudget,
    setBuildName,
    loadBuild: (id: string, name: string, nextBudget: number | null, parts: Part[]) => {
      setBuildId(id);
      setBuildName(name);
      setBudget(nextBudget ?? null);
      setSelectedParts(parts);
    },
    addPart: (part: Part) => setSelectedParts((previous) => {
      if (supportsMultiple(part.category)) {
        const existing = previous.find((item) => item.part_id === part.part_id);
        return existing
          ? previous.map((item) => item.part_id === part.part_id ? { ...item, quantity: (item.quantity ?? 1) + (part.quantity ?? 1) } : item)
          : [...previous, { ...part, quantity: part.quantity ?? 1 }];
      }
      return [...previous.filter((existing) => normalizeCategory(existing.category) !== normalizeCategory(part.category)), part];
    }),
    setQuantity: (partId: string, quantity: number) => {
      if (!Number.isInteger(quantity) || quantity < 1 || quantity > 2147483647) return;
      setSelectedParts((previous) => previous.map((part) => part.part_id === partId && supportsMultiple(part.category) ? { ...part, quantity } : part));
    },
    removePart: (partId: string) => setSelectedParts((previous) => previous.filter((part) => part.part_id !== partId)),
    clearBuild: () => { setBuildId(null); setBudget(null); setSelectedParts([]); setBuildName('My Custom PC'); },
    getTotalPrice: () => selectedParts.reduce((total, part) => total + (part.price ?? 0) * (part.quantity ?? 1), 0),
  }), [buildId, budget, selectedParts, buildName]);
}

/** Makes one active build available to every descendant route. */
export function BuildProvider({ children }: { children: ReactNode }) {
  const build = useBuildState();
  return <BuildContext.Provider value={build}>{children}</BuildContext.Provider>;
}
