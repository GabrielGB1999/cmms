const controllers = new Map<string, AbortController>();

/**
 * Runs a request under `key`, aborting any earlier in-flight request with the same key
 * so a stale response can't overwrite a newer one. An aborted request resolves quietly
 * (no throw, so no error snackbar) and leaves the loading flag to the newer request.
 */
export async function cancellableFetch<T>(
  key: string,
  apiCall: (signal: AbortSignal) => Promise<T>,
  onSuccess: (data: T) => void,
  setLoading?: (loading: boolean) => void
): Promise<void> {
  controllers.get(key)?.abort();
  const controller = new AbortController();
  controllers.set(key, controller);
  let cancelled = false;
  try {
    setLoading?.(true);
    const data = await apiCall(controller.signal);
    onSuccess(data);
  } catch (error) {
    if (error?.name !== 'AbortError') throw error;
    cancelled = true;
  } finally {
    if (!cancelled) setLoading?.(false);
  }
}
