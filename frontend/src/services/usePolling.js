import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from './api.js';

/** Replaces "last-24h" in an address with the real time, so a graph always ends at this moment. */
const withTime = (path) => path.replace(/last-(\d+)h/, (_, hours) => new Date(Date.now() - hours * 3600000).toISOString());

/**
 * Loads data and repeats every few seconds, which keeps the pages live.
 * - path: address after /api, or null to load nothing
 * - seconds: how often to repeat (0 = only once)
 * If a refresh fails, the last data stays visible and `error` explains the problem.
 */
export function usePolling(path, seconds = 5) {
  const [state, setState] = useState({ path: null, data: null, error: null, updatedAt: null });
  const reloadRef = useRef(() => {});

  useEffect(() => {
    if (!path) return undefined;
    const controller = new AbortController();
    let timer;

    async function load() {
      clearTimeout(timer);
      try {
        const data = await api.get(withTime(path), controller.signal);
        setState({ path, data, error: null, updatedAt: new Date() });
      } catch (error) {
        if (controller.signal.aborted) return;
        // Not allowed or not found will not fix itself, so stop asking
        setState((old) => ({ ...(old.path === path ? old : { data: null, updatedAt: null }), path, error }));
        if ([400, 401, 403, 404].includes(error.status)) return;
      }
      if (seconds > 0 && !controller.signal.aborted) timer = setTimeout(tick, seconds * 1000);
    }

    // A hidden browser tab does not need fresh data
    function tick() {
      if (document.hidden) timer = setTimeout(tick, 1000);
      else load();
    }

    reloadRef.current = load;
    load();
    return () => {
      controller.abort();
      clearTimeout(timer);
    };
  }, [path, seconds]);

  const reload = useCallback(() => reloadRef.current(), []);
  const current = state.path === path;
  return {
    data: current ? state.data : null,
    error: current ? state.error : null,
    updatedAt: current ? state.updatedAt : null,
    loading: Boolean(path) && (!current || (!state.data && !state.error)),
    reload,
  };
}
