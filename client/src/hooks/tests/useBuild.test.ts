import { renderHook, act } from '@testing-library/react-native';
import { useBuild } from '@/hooks/useBuild';
import { CpuDetails, MotherboardDetails } from '@/types/build';

describe('useBuild Hook', () => {
    const mockCpu: CpuDetails = {
        part_id: 'cpu-1',
        category: 'CPU',
        name: 'Test CPU',
        price: 300.00,
        socket: 'AM5',
        estimated_wattage: 100,
        created_at: new Date().toISOString()
    };

    const mockMobo: MotherboardDetails = {
        part_id: 'mobo-1',
        category: 'Motherboard',
        name: 'Test Motherboard',
        price: 200.00,
        socket: 'AM5',
        memory_slots: 'DDR5',
        created_at: new Date().toISOString()
    };

    it('initializes with an empty build', async () => {
        const { result } = await renderHook(() => useBuild());
        expect(result.current.selectedParts.length).toBe(0);
        expect(result.current.getTotalPrice()).toBe(0);
    });

    it('adds parts and calculates total price correctly', async () => {
        const { result } = await renderHook(() => useBuild());

        await act(async () => {
            result.current.addPart(mockCpu);
        });
        expect(result.current.selectedParts.length).toBe(1);
        expect(result.current.getTotalPrice()).toBe(300.00);

        await act(async () => {
            result.current.addPart(mockMobo);
        });
        expect(result.current.selectedParts.length).toBe(2);
        expect(result.current.getTotalPrice()).toBe(500.00);
    });

    it('keeps nullable prices safe in the build total', async () => {
        const { result } = await renderHook(() => useBuild());
        const unpricedCpu = { ...mockCpu, part_id: 'cpu-unpriced', price: null };

        await act(async () => {
            result.current.addPart(unpricedCpu);
        });

        expect(result.current.selectedParts).toEqual([unpricedCpu]);
        expect(result.current.getTotalPrice()).toBe(0);
    });

    it('removes parts by ID', async () => {
        const { result } = await renderHook(() => useBuild());

        await act(async () => {
            result.current.addPart(mockCpu);
            result.current.addPart(mockMobo);
        });

        await act(async () => {
            result.current.removePart('cpu-1');
        });

        expect(result.current.selectedParts.length).toBe(1);
        expect(result.current.selectedParts[0].part_id).toBe('mobo-1');
        expect(result.current.getTotalPrice()).toBe(200.00);
    });

    it('replaces a selected part with another in the same category', async () => {
        const { result } = await renderHook(() => useBuild());
        const replacementCpu = { ...mockCpu, part_id: 'cpu-2', price: 400 };
        await act(async () => {
            result.current.addPart(mockCpu);
            result.current.addPart(replacementCpu);
        });

        expect(result.current.selectedParts).toEqual([replacementCpu]);
        expect(result.current.getTotalPrice()).toBe(400);
    });

    it('clears selected parts and resets the total', async () => {
        const { result } = await renderHook(() => useBuild());
        await act(async () => {
            result.current.addPart(mockCpu);
            result.current.addPart(mockMobo);
        });
        await act(async () => {
            result.current.clearBuild();
        });
        expect(result.current.selectedParts).toEqual([]);
        expect(result.current.getTotalPrice()).toBe(0);
    });
    it('keeps distinct drives, increments repeated drives and round-trips quantities', async () => {
        const { result } = await renderHook(() => useBuild());
        const first = { part_id: 'ssd-1', category: 'internal-hard-drive', name: 'SSD 1', price: 50 };
        const second = { ...first, part_id: 'ssd-2', name: 'SSD 2' };
        await act(async () => { result.current.addPart(first); result.current.addPart(first); result.current.addPart(second); });
        expect(result.current.selectedParts).toHaveLength(2);
        expect(result.current.selectedParts[0].quantity).toBe(2);
        expect(result.current.getTotalPrice()).toBe(150);
        await act(async () => result.current.setQuantity('ssd-1', 3));
        expect(result.current.getTotalPrice()).toBe(200);
        const selected = result.current.selectedParts;
        await act(async () => { result.current.clearBuild(); result.current.loadBuild('saved', 'Restored', 500, selected); });
        expect(result.current.selectedParts).toEqual(selected);
        expect(result.current.buildId).toBe('saved');
        await act(async () => result.current.setQuantity('ssd-1', 0));
        expect(result.current.selectedParts[0].quantity).toBe(3);
    });

    it.each(['memory', 'case-fan', 'video-card'])('supports quantities for %s', async category => {
        const { result } = await renderHook(() => useBuild());
        const part = { part_id: 'repeat', category, name: category, price: 10 };
        await act(async () => { result.current.addPart(part); result.current.addPart(part); });
        expect(result.current.selectedParts[0].quantity).toBe(2);
        expect(result.current.getTotalPrice()).toBe(20);
    });

});
