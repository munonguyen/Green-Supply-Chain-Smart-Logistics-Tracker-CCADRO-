import React, { useId, useState } from 'react';
import SearchField from '../search/SearchField';
import Pagination from './Pagination';
import { useRemoteList } from '../../../hooks/usePagedList';

/** Search and page a catalog on demand; retain the selected record across catalog pages. */
export default function PagedSelect({
  resource,
  value,
  onSelect,
  label,
  placeholder = 'Chọn bản ghi',
  emptyValue = '',
  emptyLabel = 'Bỏ chọn',
  initialLabel,
  getLabel
}) {
  const [open, setOpen] = useState(false);
  const [search, setSearch] = useState('');
  const [selected, setSelected] = useState(null);
  const panelId = useId();
  const remote = useRemoteList(resource, { q: search }, { enabled: open });
  const select = (record) => {
    setSelected(record);
    onSelect(record);
    setOpen(false);
  };
  const caption =
    value && value !== emptyValue
      ? selected?.id === value
        ? getLabel(selected)
        : initialLabel || 'Đã liên kết — mở để thay đổi'
      : placeholder;
  return (
    <div className="paged-select">
      <button
        className="form-input"
        type="button"
        aria-label={label}
        aria-expanded={open}
        aria-controls={panelId}
        onClick={() => setOpen(!open)}
      >
        {caption}
      </button>
      {open && (
        <div id={panelId} className="paged-select-panel">
          <SearchField
            value={search}
            onValueChange={setSearch}
            label={`Tìm ${label}`}
            placeholder="Tìm theo mã hoặc tên…"
          />
          <div className="paged-select-options" role="group" aria-label={`Lựa chọn ${label}`}>
            <button type="button" onClick={() => select(null)}>
              {emptyLabel}
            </button>
            {remote.items.map((record) => (
              <button
                key={record.id}
                type="button"
                aria-pressed={record.id === value}
                onClick={() => select(record)}
              >
                {getLabel(record)}
              </button>
            ))}
          </div>
          <Pagination {...remote} label={label} />
          <button className="btn btn-secondary" type="button" onClick={() => setOpen(false)}>
            Đóng
          </button>
        </div>
      )}
    </div>
  );
}
