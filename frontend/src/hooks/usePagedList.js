import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api } from '../services/api';
import { LIST_PATHS } from '../config/listResources';

export function hasBackendListSession() {
  if (import.meta.env.VITE_DEMO_MODE === 'true') return false;
  try {
    return (window.localStorage.getItem('ccadro_token') || '').split('.').length === 3;
  } catch {
    return false;
  }
}

export const LIST_CHANGED_EVENT = 'verdant:list-changed';
const DEFAULT_SIZE = 20;
const RELATED = {
  companies: ['/api/v1/users'],
  branches: ['/api/v1/staff'],
  staff: ['/api/v1/branches'],
  containers: ['/api/v1/assets/drivers', '/api/v1/assets/vehicles'],
  emailJobs: ['/api/v1/contracts', '/api/v1/payments', '/api/v1/companies/onboarding']
};
const relevant = (resource, event) =>
  !event.detail?.endpoint ||
  [LIST_PATHS[resource], ...(RELATED[resource] || [])].some(
    (path) => path && event.detail.endpoint.startsWith(path)
  );

/** A filter owns its page position. Responses from an older query/session cannot replace it. */
export function useRemoteList(resource, filters = {}, { enabled = true, refreshMs = 0 } = {}) {
  const [position, setPosition] = useState({ key: '', page: 0 });
  const [size, setSize] = useState(DEFAULT_SIZE);
  const [revision, setRevision] = useState(0);
  const [state, setState] = useState({
    key: '',
    items: [],
    pagination: null,
    error: '',
    retryAt: null,
    loading: false
  });
  const [search, setSearch] = useState(filters.q || '');
  const identity = window.localStorage.getItem('ccadro_token') || '';
  const cooldown = useRef({ identity, until: 0 });
  if (cooldown.current.identity !== identity) cooldown.current = { identity, until: 0 };
  const pendingSearch = filters.q || '';
  useEffect(() => {
    const timer = setTimeout(() => setSearch(pendingSearch), 300);
    return () => clearTimeout(timer);
  }, [pendingSearch]);
  const query = { includeTotal: false, ...filters, q: search, size };
  const key = JSON.stringify([resource, query, identity]);
  const page = position.key === key ? position.page : 0;
  useEffect(() => {
    setPosition((old) => (old.key === key ? old : { key, page: 0 }));
  }, [key]);
  const cursorHistory = useRef({ key: '', values: {} });
  if (cursorHistory.current.key !== key) cursorHistory.current = { key, values: {} };
  const after = cursorHistory.current.values[page];
  const contextKey = JSON.stringify([key, page]);
  const requestKey = JSON.stringify([key, page, revision]);
  const generation = useRef(0);
  const serialized = JSON.stringify(query);
  useEffect(() => {
    if (!enabled) return undefined;
    const epoch = ++generation.current;
    const controller = new AbortController();
    let timeout;
    const send = () => {
      if (controller.signal.aborted) return;
      timeout = setTimeout(() => controller.abort(), 20000);
      setState((s) => ({
        ...s,
        key: requestKey,
        contextKey,
        items: s.contextKey === contextKey ? s.items : [],
        pagination: s.contextKey === contextKey ? s.pagination : null,
        loading: true,
        error: '',
        retryAt: null
      }));
      api
        .getListPage(
          resource,
          { ...JSON.parse(serialized), page, ...(after ? { after } : {}) },
          { signal: controller.signal }
        )
        .then((response) => {
          if (epoch !== generation.current || controller.signal.aborted) return;
          const last = Math.max(0, Number(response.pagination.totalPages) - 1);
          if (response.pagination.totalElements != null && page > last) {
            setPosition({ key, page: last });
            return;
          }
          if (
            response.pagination.totalElements == null &&
            page > 0 &&
            response.result.length === 0
          ) {
            setPosition({ key, page: page - 1 });
            return;
          }
          if (cursorHistory.current.key === key && response.pagination.nextCursor)
            cursorHistory.current.values[page + 1] = response.pagination.nextCursor;
          setState({
            key: requestKey,
            contextKey,
            items: response.result,
            pagination: response.pagination,
            loading: false,
            error: '',
            retryAt: null
          });
        })
        .catch((error) => {
          if (epoch !== generation.current) return;
          if (controller.signal.aborted && !error?.message) return;
          const retryAt = error.retryAt || (error.status === 429 ? Date.now() + 1000 : null);
          cooldown.current.until = Math.max(cooldown.current.until, retryAt || 0);
          setState({
            key: requestKey,
            contextKey,
            items: [],
            pagination: null,
            loading: false,
            retryAt,
            errorStatus: error.status,
            error: controller.signal.aborted
              ? 'Hết thời gian tải danh sách. Vui lòng thử lại.'
              : error.message
          });
        })
        .finally(() => clearTimeout(timeout));
    };
    const wait = Math.max(0, cooldown.current.until - Date.now());
    let deferred;
    if (wait > 0) {
      setState((old) => ({
        ...old,
        key: requestKey,
        contextKey,
        items: [],
        pagination: null,
        loading: false,
        retryAt: cooldown.current.until,
        error: old.error || 'Vui lòng chờ trước khi tải lại.'
      }));
      deferred = setTimeout(send, wait);
    } else send();
    return () => {
      generation.current += 1;
      clearTimeout(deferred);
      clearTimeout(timeout);
      controller.abort();
    };
  }, [enabled, key, contextKey, page, after, requestKey, resource, serialized]);
  const reload = useCallback(() => {
    if (Date.now() >= cooldown.current.until) setRevision((n) => n + 1);
  }, []);
  useEffect(() => {
    if (!enabled) return undefined;
    // Successful writes invalidate open lists, including their related summary queries.
    const handler = (event) => {
      if (relevant(resource, event)) reload();
    };
    window.addEventListener(LIST_CHANGED_EVENT, handler);
    const timer = refreshMs
      ? setInterval(() => {
          if (!document.hidden) reload();
        }, refreshMs)
      : null;
    return () => {
      window.removeEventListener(LIST_CHANGED_EVENT, handler);
      if (timer) clearInterval(timer);
    };
  }, [enabled, refreshMs, reload, resource]);
  const current = state.key === requestKey;
  const visible = state.contextKey === contextKey;
  const setPage = useCallback((next) => setPosition({ key, page: Math.max(0, next) }), [key]);
  const changeSize = useCallback((next) => {
    setSize(next);
    setPosition({ key: '', page: 0 });
  }, []);
  return {
    enabled,
    items: visible ? state.items : [],
    pagination: visible ? state.pagination : null,
    loading: enabled && (!current || state.loading || pendingSearch !== search),
    error: current ? state.error : '',
    retryAt: current ? state.retryAt : null,
    errorStatus: current ? state.errorStatus : null,
    page,
    size,
    setPage,
    setSize: changeSize,
    reload
  };
}

/** Static catalogs and demo fixtures use the same controls, without changing database totals. */
export function useListPage(items, remote, resetKey = '') {
  const [position, setPosition] = useState({ key: '', page: 0 });
  const [size, setSize] = useState(DEFAULT_SIZE);
  const key = JSON.stringify([resetKey, size]);
  const total = items.length;
  const maxPage = Math.max(0, Math.ceil(total / size) - 1);
  const page = Math.min(position.key === key ? position.page : 0, maxPage);
  const local = useMemo(
    () => ({
      content: items.slice(page * size, (page + 1) * size),
      page,
      size,
      totalElements: total,
      totalPages: Math.ceil(total / size),
      hasNext: (page + 1) * size < total
    }),
    [items, page, size, total]
  );
  if (remote?.enabled) return { ...remote, items, pagination: remote.pagination };
  return {
    items: local.content,
    pagination: local,
    page,
    size,
    setSize,
    setPage: (next) => setPosition({ key, page: Math.max(0, next) }),
    loading: false,
    error: '',
    reload: () => {}
  };
}

export function useListSummary(resource, enabled = true, filters = {}) {
  const serialized = JSON.stringify(filters);
  const identity = window.localStorage.getItem('ccadro_token') || '';
  const key = JSON.stringify([resource, serialized, identity]);
  const [state, setState] = useState({ data: null, error: '', loading: false });
  const [revision, setRevision] = useState(0);
  useEffect(() => {
    if (!enabled) return undefined;
    let current = true;
    setState((old) => ({ ...old, loading: true }));
    api
      .getListSummary(resource, JSON.parse(serialized))
      .then((r) => {
        if (current) setState({ key, data: r.result, error: '', loading: false });
      })
      .catch((e) => {
        if (current) setState({ key, data: null, error: e.message, loading: false });
      });
    return () => {
      current = false;
    };
  }, [resource, enabled, revision, serialized, key]);
  useEffect(() => {
    if (!enabled) return undefined;
    const changed = (event) => {
      if (relevant(resource, event)) setRevision((n) => n + 1);
    };
    window.addEventListener(LIST_CHANGED_EVENT, changed);
    return () => window.removeEventListener(LIST_CHANGED_EVENT, changed);
  }, [enabled, resource]);
  return { ...state, data: state.key === key ? state.data : null };
}
