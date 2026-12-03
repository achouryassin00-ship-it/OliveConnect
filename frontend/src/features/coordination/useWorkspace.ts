import { useEffect, useRef, useState } from "react";
import { useAuth } from "../../auth/context";
import { ApiError } from "../../api/client";

export function useWorkspace<T>(
  token: string,
  load: (token: string, signal: AbortSignal) => Promise<T>,
) {
  const { expire } = useAuth();
  const [data, setData] = useState<T>();
  const [revision, setRevision] = useState(0);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);
  const lock = useRef(false);
  function reload() {
    setData(undefined);
    setError("");
    setRevision((n) => n + 1);
  }
  useEffect(() => {
    const controller = new AbortController();
    load(token, controller.signal)
      .then((result) => {
        if (!controller.signal.aborted) setData(result);
      })
      .catch((e) => {
        if (controller.signal.aborted) return;
        if (e instanceof ApiError && e.status === 401) expire();
        else setError(e.message);
      });
    return () => controller.abort();
  }, [load, token, revision, expire]);
  async function save(action: () => Promise<unknown>, success: string) {
    if (lock.current) return;
    lock.current = true;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await action();
      setNotice(success);
      reload();
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) expire();
      else setError(e instanceof Error ? e.message : "Service indisponible.");
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }
  return { data, error, notice, busy, save, reload };
}
