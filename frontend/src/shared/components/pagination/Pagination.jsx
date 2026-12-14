import React from 'react';
import './pagination.css';
import { useRetryDelay } from '../../../hooks/useRetryDelay';

export default function Pagination({
  pagination,
  page = 0,
  size = 20,
  setPage,
  setSize,
  loading = false,
  error = '',
  reload,
  retryAt = null,
  label = 'danh sách'
}) {
  const retrySeconds = useRetryDelay(retryAt);
  const exact = pagination?.totalElements != null;
  const count = pagination?.content?.length ?? pagination?.numberOfElements ?? 0;
  const total = Number(pagination?.totalElements || 0);
  const pages = Number(pagination?.totalPages || 0);
  return (
    <nav className="list-pagination" aria-label={`Phân trang ${label}`} aria-busy={loading}>
      <div className="list-pagination-summary" role="status" aria-live="polite">
        {loading
          ? 'Đang tải trang…'
          : !exact && pagination
            ? `Trang ${page + 1} · ${count} dòng${pagination.hasNext ? ' · còn trang sau' : ''}`
            : total
              ? `${page * size + 1}–${Math.min((page + 1) * size, total)} / ${total.toLocaleString('vi-VN')} kết quả`
              : 'Không có kết quả'}
        {error && (
          <span role="alert">
            {error}{' '}
            {reload && (
              <button type="button" onClick={reload} disabled={retrySeconds > 0}>
                {retrySeconds > 0 ? `Thử lại sau ${retrySeconds}s` : 'Thử lại'}
              </button>
            )}
          </span>
        )}
      </div>
      <div className="list-pagination-controls">
        {setSize && (
          <label>
            Số dòng
            <select
              aria-label={`Số dòng ${label}`}
              value={size}
              disabled={loading}
              onChange={(e) => setSize(Number(e.target.value))}
            >
              {[10, 20, 50, 100].map((n) => (
                <option key={n} value={n}>
                  {n}
                </option>
              ))}
            </select>
          </label>
        )}
        <button
          type="button"
          aria-label={`Trang trước ${label}`}
          disabled={loading || page === 0}
          onClick={() => setPage(page - 1)}
        >
          Trước
        </button>
        <span>
          Trang {exact ? (total ? page + 1 : 0) : page + 1}
          {exact ? `/${pages}` : ''}
        </span>
        <button
          type="button"
          aria-label={`Trang sau ${label}`}
          disabled={loading || !pagination?.hasNext}
          onClick={() => setPage(page + 1)}
        >
          Sau
        </button>
      </div>
    </nav>
  );
}
