import { useCallback, useState } from 'react';

const STORAGE_KEY = 'ccadro_soft_deleted_cp_v1';
const EMPTY_ARCHIVES = Object.freeze({ contracts: Object.freeze([]), payments: Object.freeze([]) });
const emptyArchives = () => ({ contracts: [], payments: [] });

function loadArchives(enabled) {
  if (!enabled) return emptyArchives();
  try {
    const stored = JSON.parse(localStorage.getItem(STORAGE_KEY));
    return {
      contracts: Array.isArray(stored?.contracts) ? stored.contracts : [],
      payments: Array.isArray(stored?.payments) ? stored.payments : []
    };
  } catch {
    return emptyArchives();
  }
}

/** Local archives are presentation-only demo data. Live records come exclusively from the API. */
export default function useDemoArchives(enabled) {
  const [archives, setArchives] = useState(() => loadArchives(enabled));
  const setArchived = useCallback(
    (collection, id, archived) => {
      if (!enabled || !id || !['contracts', 'payments'].includes(collection)) return;
      setArchives((previous) => {
        const values = previous[collection].filter((value) => value !== id);
        const next = { ...previous, [collection]: archived ? [...values, id] : values };
        try {
          localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
        } catch {
          // Demo state remains usable when browser storage is unavailable.
        }
        return next;
      });
    },
    [enabled]
  );
  return { archives: enabled ? archives : EMPTY_ARCHIVES, setArchived };
}
