import React, { useEffect, useState } from 'react';
import { api } from '../../../../../services/api';
import { useRetryDelay } from '../../../../../hooks/useRetryDelay';
import Pagination from '../../../../../shared/components/pagination/Pagination';
import ModalDialog from '../../../../../shared/components/ui/ModalDialog';
import { Button, DataTable, Input, Select } from '../../../../../shared/components/ui/Controls';
import './live-customer-drivers.css';

const STATUS = { ON_TRIP: 'Đang vận chuyển', AVAILABLE: 'Sẵn sàng', INACTIVE: 'Ngưng hoạt động' };
const REVIEW_STATUS = { OPEN: 'Mới nhận', IN_PROGRESS: 'Đang xử lý', RESOLVED: 'Đã giải quyết' };
const validId = (id) =>
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id || '');

export default function LiveCustomerDrivers({
  list,
  search,
  setSearch,
  status,
  setStatus,
  onSelect
}) {
  return (
    <section className="live-customer-drivers" aria-labelledby="customer-drivers-title">
      <h2 id="customer-drivers-title">Tài xế phụ trách đơn hàng</h2>
      <p>
        Chỉ hiển thị tài xế đã được gán vận đơn của doanh nghiệp. Điều hành phụ trách việc phân công
        và quản lý tài xế.
      </p>
      <div className="customer-drivers-filters">
        <div className="customer-driver-field">
          <label htmlFor="customer-driver-search">Tìm tài xế</label>
          <Input
            id="customer-driver-search"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Tên, mã hoặc biển số"
          />
        </div>
        <div className="customer-driver-field">
          <label htmlFor="customer-driver-status">Trạng thái</label>
          <Select
            id="customer-driver-status"
            value={status}
            onChange={(e) => setStatus(e.target.value)}
          >
            <option value="ALL">Tất cả</option>
            {Object.entries(STATUS).map(([code, text]) => (
              <option key={code} value={code}>
                {text}
              </option>
            ))}
          </Select>
        </div>
      </div>
      <DataTable caption="Tài xế thuộc các vận đơn của doanh nghiệp">
        <thead>
          <tr>
            <th>Tài xế</th>
            <th>Biển số</th>
            <th>Hạng GPLX</th>
            <th>Trạng thái</th>
            <th>Thao tác</th>
          </tr>
        </thead>
        <tbody>
          {list.items.map((driver) => (
            <tr key={driver.id}>
              <td>
                <strong>{driver.fullName}</strong>
                <small>{driver.driverCode}</small>
              </td>
              <td>{driver.assignedVehiclePlate || 'Chưa có'}</td>
              <td>{driver.licenseClass || 'Chưa cung cấp'}</td>
              <td>{STATUS[driver.liveStatus] || driver.liveStatus || 'Chưa có dữ liệu'}</td>
              <td>
                <Button variant="secondary" onClick={() => onSelect(driver)}>
                  Chi tiết & đánh giá
                </Button>
              </td>
            </tr>
          ))}
          {!list.items.length && (
            <tr>
              <td colSpan={5}>
                {list.loading
                  ? 'Đang tải tài xế…'
                  : list.error
                    ? 'Chưa tải được danh sách.'
                    : 'Chưa có tài xế được gán cho vận đơn của doanh nghiệp.'}
              </td>
            </tr>
          )}
        </tbody>
      </DataTable>
      <Pagination {...list} label="tài xế" />
    </section>
  );
}

export function LiveCustomerDriverDialog({ driver, authorName, onClose, onChanged }) {
  const id = driver.backendId || driver.id;
  const [reviews, setReviews] = useState([]);
  const [trips, setTrips] = useState([]);
  const [tripId, setTripId] = useState('');
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [revision, setRevision] = useState(0);
  const [rating, setRating] = useState(5);
  const [comment, setComment] = useState('');
  const [saving, setSaving] = useState(false);
  const [notice, setNotice] = useState(null);
  const [retryAt, setRetryAt] = useState(null);
  const [uncertain, setUncertain] = useState(false);
  const wait = useRetryDelay(retryAt);
  useEffect(() => {
    let current = true;
    setReviews([]);
    setTrips([]);
    setTripId('');
    setLoadError('');
    setLoading(true);
    if (!validId(id)) {
      setLoadError('Chưa có mã hồ sơ tài xế hợp lệ. Vui lòng mở lại từ danh sách tài xế.');
      setLoading(false);
      return undefined;
    }
    Promise.all([api.getDriverReviews(id), api.getDriverReviewableTrips(id)])
      .then(([response, eligible]) => {
        if (!Array.isArray(eligible?.result))
          throw new Error('Chưa tải được chuyến đủ điều kiện đánh giá.');
        if (!Array.isArray(response?.result)) throw new Error('Phản hồi đánh giá chưa hợp lệ.');
        if (current) {
          setReviews(response.result);
          setTrips(eligible.result);
          setTripId(eligible.result[0]?.tripId || '');
          setUncertain(false);
        }
      })
      .catch((error) => {
        if (current) {
          setLoadError(error.message || 'Không tải được đánh giá.');
          setRetryAt(error.retryAt || null);
        }
      })
      .finally(() => {
        if (current) setLoading(false);
      });
    return () => {
      current = false;
    };
  }, [id, revision]);
  async function submit(event) {
    event.preventDefault();
    if (saving || wait > 0 || uncertain || !validId(id) || !validId(tripId)) return;
    setSaving(true);
    setNotice(null);
    try {
      const response = await api.submitDriverReview(id, {
        tripId,
        authorName,
        rating: Number(rating),
        comment: comment.trim()
      });
      if (response?.code !== 1000 || !response.result?.id)
        throw new Error('Máy chủ chưa xác nhận kết quả.');
      setReviews((old) => [response.result, ...old.filter((row) => row.id !== response.result.id)]);
      setComment('');
      setTrips((old) => old.filter((row) => row.tripId !== tripId));
      setTripId('');
      setNotice({ ok: true, text: 'Đã lưu đánh giá. Bộ phận kiểm duyệt sẽ tiếp nhận phản hồi.' });
      onChanged?.();
    } catch (error) {
      setRetryAt(error.retryAt || null);
      const unknown = !error.status || error.status >= 500;
      setUncertain(unknown);
      setNotice({
        ok: false,
        text: unknown
          ? 'Chưa xác nhận kết quả gửi. Tải lại đánh giá để kiểm tra trước khi gửi tiếp.'
          : error.message
      });
    } finally {
      setSaving(false);
    }
  }
  const average = reviews.length
    ? (reviews.reduce((sum, row) => sum + Number(row.rating), 0) / reviews.length).toFixed(2)
    : null;
  return (
    <ModalDialog
      title={driver.fullName || 'Thông tin tài xế'}
      subtitle={driver.driverCode}
      onClose={onClose}
      maxWidth={760}
    >
      <div className="live-customer-driver-dialog">
        <dl>
          <div>
            <dt>Biển số</dt>
            <dd>{driver.assignedVehiclePlate || 'Chưa cung cấp'}</dd>
          </div>
          <div>
            <dt>Hạng GPLX</dt>
            <dd>{driver.licenseClass || 'Chưa cung cấp'}</dd>
          </div>
          <div>
            <dt>Trạng thái</dt>
            <dd>{STATUS[driver.liveStatus] || driver.liveStatus || 'Chưa có dữ liệu'}</dd>
          </div>
          <div>
            <dt>Liên hệ</dt>
            <dd>
              {driver.phone ? <a href={`tel:${driver.phone}`}>{driver.phone}</a> : 'Chưa cung cấp'}
            </dd>
          </div>
        </dl>
        <section aria-label="Đánh giá đã lưu">
          <h3>Đánh giá chất lượng</h3>
          <p>
            {loading
              ? 'Đang tải đánh giá…'
              : loadError
                ? 'Chưa tải được đánh giá.'
                : average
                  ? `★ ${average}/5 · từ ${reviews.length} đánh giá đã tải`
                  : 'Chưa có đánh giá.'}
          </p>
          {loadError && <p role="alert">{loadError}</p>}
          <Button
            variant="secondary"
            disabled={loading || wait > 0}
            onClick={() => setRevision((value) => value + 1)}
          >
            {wait > 0 ? `Thử lại sau ${wait}s` : 'Tải lại đánh giá'}
          </Button>
          <ul>
            {reviews.slice(0, 20).map((row) => (
              <li key={row.id}>
                <strong>
                  {row.rating}/5 · {row.authorName}
                </strong>
                <small>
                  {new Date(row.createdAt).toLocaleString('vi-VN')} ·{' '}
                  {REVIEW_STATUS[row.handlingStatus] || 'Mới nhận'}
                </small>
                <p>{row.comment || 'Không có nhận xét bằng chữ.'}</p>
                {row.resolution && (
                  <p>
                    <strong>Phản hồi:</strong> {row.resolution}
                  </p>
                )}
              </li>
            ))}
          </ul>
        </section>
        <form onSubmit={submit} aria-label="Gửi đánh giá tài xế">
          <h3>Gửi phản hồi của bạn</h3>
          <div className="customer-driver-field">
            <label htmlFor="customer-review-trip">Chuyến đã giao</label>
            <Select
              id="customer-review-trip"
              required
              value={tripId}
              onChange={(e) => setTripId(e.target.value)}
            >
              <option value="">Chọn chuyến đã giao</option>
              {trips.map((row) => (
                <option key={row.tripId} value={row.tripId}>
                  {row.shipmentCode}
                </option>
              ))}
            </Select>
            {!loading && !loadError && !trips.length && (
              <p>Chưa có chuyến đã giao chưa được đánh giá.</p>
            )}
          </div>
          {notice && <p role={notice.ok ? 'status' : 'alert'}>{notice.text}</p>}
          <div className="customer-driver-field">
            <label htmlFor="customer-review-rating">Điểm đánh giá</label>
            <Select
              id="customer-review-rating"
              value={rating}
              onChange={(e) => setRating(Number(e.target.value))}
            >
              {[5, 4, 3, 2, 1].map((value) => (
                <option key={value} value={value}>
                  {value}/5
                </option>
              ))}
            </Select>
          </div>
          <div className="customer-driver-field">
            <label htmlFor="customer-review-comment">Nhận xét</label>
            <textarea
              id="customer-review-comment"
              value={comment}
              onChange={(e) => setComment(e.target.value)}
              rows={3}
              maxLength={2000}
              placeholder="Mô tả trải nghiệm để chúng tôi có thể xác minh và hỗ trợ."
            />
          </div>
          <div className="customer-driver-dialog-actions">
            <Button variant="secondary" type="button" onClick={onClose}>
              Đóng
            </Button>
            <Button
              type="submit"
              busy={saving}
              disabled={!validId(id) || !validId(tripId) || loading || wait > 0 || uncertain}
            >
              {wait > 0 ? `Chờ ${wait}s` : 'Gửi đánh giá'}
            </Button>
          </div>
        </form>
      </div>
    </ModalDialog>
  );
}
