import { useCallback, useEffect, useRef, useState } from 'react';
import { getJob, type Job } from '@/graphql/pdbs';

const POLL_INTERVAL_MS = 2_000;

export type UseJobReturn = {
  job: Job | null;
  isRunning: boolean;
  isDone: boolean;
  isFailed: boolean;
  error: string | null;
};

type TrackOptions = {
  /** Called once when the job reaches DONE */
  onDone?: () => void;
  /** Called once when the job reaches FAILED */
  onFailed?: (job: Job) => void;
};

/**
 * useJob — tracks a single Job by id, polling every 2s until DONE or FAILED.
 * Returns { job, isRunning, isDone, isFailed, error }.
 *
 * Usage:
 *   const { track } = useJob({ onDone: refetch });
 *   const job = await openPdb(...);
 *   track(job.id);
 */
export function useJob(options?: TrackOptions) {
  const [job, setJob] = useState<Job | null>(null);
  const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const mountedRef = useRef(true);
  const optionsRef = useRef(options);
  useEffect(() => {
    optionsRef.current = options;
  });

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      if (timerRef.current) clearTimeout(timerRef.current);
    };
  }, []);

  const track = useCallback((jobId: string) => {
    if (timerRef.current) clearTimeout(timerRef.current);

    const poll = async () => {
      try {
        const fetched = await getJob(jobId);
        if (!mountedRef.current) return;
        setJob(fetched);

        if (fetched.status === 'RUNNING') {
          timerRef.current = setTimeout(poll, POLL_INTERVAL_MS);
        } else if (fetched.status === 'DONE') {
          optionsRef.current?.onDone?.();
        } else if (fetched.status === 'FAILED') {
          optionsRef.current?.onFailed?.(fetched);
        }
      } catch {
        // Polling errors are transient — retry
        if (mountedRef.current) {
          timerRef.current = setTimeout(poll, POLL_INTERVAL_MS);
        }
      }
    };

    poll();
  }, []);

  const reset = useCallback(() => {
    if (timerRef.current) clearTimeout(timerRef.current);
    setJob(null);
  }, []);

  return {
    job,
    isRunning: job?.status === 'RUNNING',
    isDone: job?.status === 'DONE',
    isFailed: job?.status === 'FAILED',
    error: job?.status === 'FAILED' ? (job.errorMessage ?? job.message ?? 'Operation failed') : null,
    track,
    reset,
  };
}
