import { useEffect, useRef, useState } from 'react';
import { getCdbInfo, getPdbs, type CdbInfo, type Pdb } from '@/graphql/pdbs';

export type UsePdbsReturn = {
  pdbs: Pdb[];
  pdbsLoading: boolean;
  pdbsError: string | null;
  cdbInfo: CdbInfo | null;
  cdbLoading: boolean;
  cdbError: string | null;
  refetch: () => void;
  autoRefresh: boolean;
  setAutoRefresh: (on: boolean) => void;
};

const AUTO_REFRESH_INTERVAL_MS = 10_000;

export function usePdbs(serverId: string): UsePdbsReturn {
  const [pdbs, setPdbs] = useState<Pdb[]>([]);
  const [pdbsLoading, setPdbsLoading] = useState(true);
  const [pdbsError, setPdbsError] = useState<string | null>(null);

  const [cdbInfo, setCdbInfo] = useState<CdbInfo | null>(null);
  const [cdbLoading, setCdbLoading] = useState(true);
  const [cdbError, setCdbError] = useState<string | null>(null);

  const [autoRefresh, setAutoRefresh] = useState(false);
  // Bumping this counter triggers a refetch via the effect below
  const [fetchTick, setFetchTick] = useState(0);

  const timerRef = useRef<ReturnType<typeof setInterval> | null>(null);

  // Trigger a manual refetch (stable reference)
  function refetch() {
    setFetchTick((n) => n + 1);
  }

  // Data fetching — runs whenever fetchTick changes
  useEffect(() => {
    let cancelled = false;

    const fetchPdbs = async () => {
      try {
        const data = await getPdbs(serverId);
        if (!cancelled) { setPdbs(data); setPdbsError(null); }
      } catch (err: unknown) {
        if (!cancelled) setPdbsError(err instanceof Error ? err.message : 'Failed to load PDBs.');
      } finally {
        if (!cancelled) setPdbsLoading(false);
      }
    };

    const fetchCdb = async () => {
      try {
        const data = await getCdbInfo(serverId);
        if (!cancelled) { setCdbInfo(data); setCdbError(null); }
      } catch (err: unknown) {
        if (!cancelled) setCdbError(err instanceof Error ? err.message : 'Failed to load CDB info.');
      } finally {
        if (!cancelled) setCdbLoading(false);
      }
    };

    // Run both in parallel; failures are independent
    void Promise.allSettled([fetchPdbs(), fetchCdb()]);

    return () => { cancelled = true; };
  }, [fetchTick,serverId]);

  // Auto-refresh timer
  useEffect(() => {
    if (timerRef.current) clearInterval(timerRef.current);
    if (!autoRefresh) return;
    timerRef.current = setInterval(() => {
      setFetchTick((n) => n + 1);
    }, AUTO_REFRESH_INTERVAL_MS);
    return () => {
      if (timerRef.current) clearInterval(timerRef.current);
    };
  }, [autoRefresh]);

  return {
    pdbs,
    pdbsLoading,
    pdbsError,
    cdbInfo,
    cdbLoading,
    cdbError,
    refetch,
    autoRefresh,
    setAutoRefresh,
  };
}
