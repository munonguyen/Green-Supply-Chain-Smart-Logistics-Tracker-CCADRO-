import React, { useState } from 'react';
import { api } from '../../services/api';
import { useRemoteList } from '../../hooks/usePagedList';
import Pagination from '../../shared/components/pagination/Pagination';
import { Badge, Button, Input, Select } from '../../shared/components/ui/Controls';

const STATUS = { OPEN: 'Mới nhận', IN_PROGRESS: 'Đang xử lý', RESOLVED: 'Đã giải quyết' };
const ACTIONS = [
  'Liên hệ khách hàng để xác minh nội dung phản ánh và thống nhất phương án hỗ trợ.',
  'Đối chiếu thời gian giao hàng, chứng từ và trao đổi với bộ phận điều hành.',
  'Trao đổi với tài xế, hướng dẫn lại quy trình giao nhận và theo dõi chuyến tiếp theo.'
];
const date = (value) => (value ? new Date(value).toLocaleString('vi-VN') : '—');

export default function QualityReviewsTab() {
  const [status, setStatus] = useState('ALL');
  const [q, setQ] = useState('');
  const list = useRemoteList('qualityReviews', { status, q });
  const [selected, setSelected] = useState(null);
  const [form, setForm] = useState({ status: 'IN_PROGRESS', correctiveAction: '', resolution: '' });
  const [saving, setSaving] = useState(false);
  const [notice, setNotice] = useState(null);
  const [conflict, setConflict] = useState(false);

  function select(row) {
    setSelected(row);
    setNotice(null);
    setConflict(false);
    setForm({
      status: row.handlingStatus === 'OPEN' ? 'IN_PROGRESS' : row.handlingStatus,
      correctiveAction: row.correctiveAction || '',
      resolution: row.resolution || ''
    });
  }
  async function save(event) {
    event.preventDefault();
    setSaving(true);
    setNotice(null);
    try {
      const response = await api.handleQualityReview(selected.id, {
        ...form,
        version: selected.version
      });
      if (!response?.result || response.code !== 1000)
        throw new Error('Máy chủ chưa xác nhận lưu kết quả.');
      setSelected(response.result);
      setForm((old) => ({ ...old, status: response.result.handlingStatus }));
      setNotice({ ok: true, text: 'Đã lưu biện pháp và trạng thái xử lý.' });
      list.reload();
    } catch (error) {
      setNotice({ ok: false, text: error.message || 'Không lưu được kết quả. Vui lòng thử lại.' });
      if (error.status === 409) {
        setConflict(true);
        list.reload();
      }
    } finally {
      setSaving(false);
    }
  }
  const closed = selected?.handlingStatus === 'RESOLVED';
  return (
    <section aria-labelledby="quality-title">
      <h2 id="quality-title">Đánh giá chất lượng tài xế</h2>
      <p className="review-description">
        Đánh giá thấp cần được xác minh trước khi kết luận. Biện pháp được ghi nhận để nhân viên
        thực hiện, không tự động phạt tài xế.
      </p>
      <div className="quality-filters">
        <label>
          Tìm đánh giá
          <Input
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="Khách hàng, mã tài xế, vận đơn"
          />
        </label>
        <div className="quality-field">
          <label htmlFor="quality-status-filter">Trạng thái</label>
          <Select
            id="quality-status-filter"
            value={status}
            onChange={(e) => setStatus(e.target.value)}
          >
            <option value="ALL">Tất cả trạng thái</option>
            {Object.entries(STATUS).map(([code, label]) => (
              <option key={code} value={code}>
                {label}
              </option>
            ))}
          </Select>
        </div>
        <Button variant="secondary" type="button" onClick={list.reload} disabled={list.loading}>
          Tải lại
        </Button>
      </div>
      <div className="quality-layout">
        <div>
          <div className="quality-list" aria-busy={list.loading}>
            {!list.loading && !list.error && list.items.length === 0 && (
              <p>Chưa có đánh giá phù hợp.</p>
            )}
            {list.items.map((row) => (
              <button
                type="button"
                key={row.id}
                className={`quality-item ${selected?.id === row.id ? 'selected' : ''}`}
                onClick={() => select(row)}
              >
                <span className="quality-item-top">
                  <strong>{row.rating}/5 ★</strong>
                  <Badge variant={row.handlingStatus === 'RESOLVED' ? 'success' : 'info'}>
                    {STATUS[row.handlingStatus]}
                  </Badge>
                </span>
                <strong>
                  {row.driverName || row.driverCode || 'Tài xế'} · {row.driverCode}
                </strong>
                <span>
                  {row.authorName} · {date(row.createdAt)}
                </span>
                <p>{row.comment || 'Không có nhận xét bằng chữ.'}</p>
                {row.rating <= 2 && row.handlingStatus !== 'RESOLVED' && (
                  <span className="quality-priority">Cần ưu tiên xác minh</span>
                )}
              </button>
            ))}
          </div>
          <Pagination {...list} label="đánh giá chất lượng" />
        </div>
        <aside className="card quality-detail" aria-label="Chi tiết xử lý đánh giá">
          {!selected ? (
            <p>Chọn một đánh giá để xem nội dung và ghi nhận biện pháp xử lý.</p>
          ) : (
            <>
              <h3>Xử lý đánh giá</h3>
              <dl>
                <dt>Tài xế</dt>
                <dd>
                  {selected.driverName} · {selected.driverCode}
                </dd>
                <dt>Người đánh giá</dt>
                <dd>{selected.authorName}</dd>
                <dt>Vận đơn khai báo</dt>
                <dd>{selected.shipmentCode || 'Không khai báo'}</dd>
                <dt>Nhận xét</dt>
                <dd>{selected.comment || 'Không có nhận xét bằng chữ.'}</dd>
              </dl>
              {notice && (
                <p
                  role={notice.ok ? 'status' : 'alert'}
                  className={notice.ok ? 'review-success' : 'review-error'}
                >
                  {notice.text}
                </p>
              )}
              {conflict && (
                <p role="alert">
                  Chọn lại đánh giá trong danh sách để lấy phiên bản mới nhất trước khi lưu.
                </p>
              )}
              <form onSubmit={save}>
                <div className="quality-field">
                  <label htmlFor="quality-handling-status">Trạng thái xử lý</label>
                  <Select
                    id="quality-handling-status"
                    disabled={closed || saving || conflict}
                    value={form.status}
                    onChange={(e) => setForm({ ...form, status: e.target.value })}
                  >
                    <option value="IN_PROGRESS">Đang xử lý</option>
                    {selected.handlingStatus !== 'OPEN' && (
                      <option value="RESOLVED">Đã giải quyết</option>
                    )}
                  </Select>
                </div>
                {!closed && (
                  <div className="quality-field">
                    <label htmlFor="quality-action-template">Gợi ý biện pháp</label>
                    <Select
                      id="quality-action-template"
                      disabled={saving || conflict}
                      value=""
                      onChange={(e) => setForm({ ...form, correctiveAction: e.target.value })}
                    >
                      <option value="">Chọn gợi ý để chỉnh sửa…</option>
                      {ACTIONS.map((action, i) => (
                        <option value={action} key={action}>
                          {i + 1}. {action}
                        </option>
                      ))}
                    </Select>
                  </div>
                )}
                <div className="quality-field">
                  <label htmlFor="quality-action">Biện pháp xử lý *</label>
                  <textarea
                    className="ds-input"
                    id="quality-action"
                    required
                    maxLength={2000}
                    rows={4}
                    disabled={closed || saving || conflict}
                    value={form.correctiveAction}
                    onChange={(e) => setForm({ ...form, correctiveAction: e.target.value })}
                  />
                </div>
                <div className="quality-field">
                  <label htmlFor="quality-resolution">
                    Kết quả phản hồi cho khách hàng{form.status === 'RESOLVED' ? ' *' : ''}
                  </label>
                  <textarea
                    className="ds-input"
                    id="quality-resolution"
                    required={form.status === 'RESOLVED'}
                    maxLength={2000}
                    rows={4}
                    disabled={closed || saving || conflict}
                    value={form.resolution}
                    onChange={(e) => setForm({ ...form, resolution: e.target.value })}
                  />
                </div>
                <p className="review-description">
                  Kết quả được hiển thị cùng đánh giá cho khách hàng. Không nhập thông tin nhân sự
                  nội bộ vào phần này.
                </p>
                {!closed && (
                  <Button type="submit" disabled={saving || conflict}>
                    {saving ? 'Đang lưu…' : 'Lưu xử lý'}
                  </Button>
                )}
              </form>
              {selected.handledBy && (
                <p className="review-description">
                  Cập nhật bởi {selected.handledBy} · {date(selected.handledAt)}
                </p>
              )}
            </>
          )}
        </aside>
      </div>
    </section>
  );
}
