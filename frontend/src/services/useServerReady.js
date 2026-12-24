import { useEffect, useState } from 'react';
import { api } from './api.js';

/**
 * A free online server sleeps when nobody visits. This wakes it up and asks again until it answers.
 * Returns false while the visitor has to wait.
 */
export function useServerReady() {
  const [ready, setReady] = useState(true);

  useEffect(() => {
    // On your own computer nothing sleeps
    if (import.meta.env.DEV) return undefined;
    const controller = new AbortController();
    const slow = setTimeout(() => setReady(false), 3000);
    let timer;

    async function ask() {
      try {
        await api.get('/health', controller.signal);
      } catch (error) {
        if (controller.signal.aborted) return;
        if (error.unreachable) {
          setReady(false);
          timer = setTimeout(ask, 5000);
          return;
        }
      }
      clearTimeout(slow);
      setReady(true);
    }

    ask();
    return () => {
      controller.abort();
      clearTimeout(slow);
      clearTimeout(timer);
    };
  }, []);

  return ready;
}
