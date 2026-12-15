import Pagination from '../../../shared/components/pagination/Pagination';
import { useRemoteList, useListPage, hasBackendListSession } from '../../../hooks/usePagedList';
import React, { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '../../../services/api';
import './workflow-monitor.css';
import PaymentReconciliationPanel from './PaymentReconciliationPanel';

const SEVERITY = {
  CRITICAL: 'Cần xử lý ngay',
  WARNING: 'Cần kiểm tra',
  WAITING: 'Chờ bước tiếp theo'
};
const STAGES = {
  COMPANY_REGISTRATION: 'Đăng ký doanh nghiệp',
  MASTER_MSA: 'Hợp tác chính thức',
  SPOT_TRIP: 'Hợp đồng chuyến',
  PAYMENT: 'Thanh toán',
  RECEIPT: 'Email biên nhận'
};
const STATUS = {
  PENDING_REVIEW: 'Chờ thẩm định',
  APPROVED: 'Đã duyệt',
  REJECTED: 'Cần bổ sung',
  DRAFT: 'Dự thảo',
  SIGNED_ACTIVE: 'Đang hiệu lực',
  SETTLED: 'Đã quyết toán',
  PENDING: 'Đang chờ',
  PAID: 'Đã thanh toán',
  REFUNDED: 'Đã hoàn tiền',
  CANCELLED: 'Đã hủy hóa đơn',
  NET30_CREDIT: 'Công nợ theo hợp đồng',
  PROVIDER_ACCEPTED: 'Nhà cung cấp đã tiếp nhận',
  DELIVERED: 'Đã giao email',
  REVIEW_REQUIRED: 'Cần đối soát',
  UNKNOWN: 'Chưa rõ kết quả nhà cung cấp',
  MATCHED: 'Đã đối soát khớp',
  FAILED: 'Lỗi',
  NOT_ISSUED: 'Chưa phát hành',
  INVITED: 'Đã phát hành',
  PUBLISHED: 'Đã chuyển Kafka',
  PROCESSING: 'Đang xử lý',
  KAFKA_PUBLISHED: 'Đã chuyển Kafka'
};
const REFRESH_MS = 30000;

export default function WorkflowMonitorPanel() {
  const [open, setOpen] = useState(false);
  const [data, setData] = useState(null);
  const [gateway, setGateway] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [severity, setSeverity] = useState('ALL');
  const live=hasBackendListSession();
  const remote=useRemoteList('findings',{severity},{enabled:live&&open,refreshMs:30000});
  const inFlight = useRef(false);
  const mounted = useRef(true);
  const load = useCallback(async () => {
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    try {
      const [snapshot, payment] = await Promise.all([
        api.getWorkflowMonitor(live),
        api.getPaymentGatewayStatus()
      ]);
      if (mounted.current) {
        setData(snapshot.result);
        setGateway(payment.result);
        setError('');
      }
    } catch (e) {
      if (mounted.current) setError(e.message || 'Chưa lấy được dữ liệu giám sát.');
    } finally {
      inFlight.current = false;
      if (mounted.current) setBusy(false);
    }
  },[live]);
  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);
  useEffect(() => {
    if (!open) return;
    load();
    const timer = setInterval(load, REFRESH_MS);
    return () => clearInterval(timer);
  }, [open,load]);
  const count = (key) => Number(data?.counts.find((row) => row.severity === key)?.count || 0);
  const localFindings =
    data?.findings.filter((row) => severity === 'ALL' || row.severity === severity) || [];
  const findingsPage=useListPage(remote.enabled?remote.items:localFindings,remote,severity);
  const findings=findingsPage.items;
  return (
    <details
      className="workflow-monitor contract-verification"
      onToggle={(e) => setOpen(e.currentTarget.open)}
    >
      <summary>Giám sát quy trình doanh nghiệp và thanh toán</summary>
      <p>
        Theo dõi đăng ký doanh nghiệp, hợp tác chính thức, từng hợp đồng chuyến, đối soát và email.
      </p>
      <div className="workflow-monitor-toolbar">
        <button type="button" disabled={busy} onClick={load}>
          {busy ? 'Đang cập nhật…' : 'Cập nhật giám sát'}
        </button>
        {data && (
          <span>
            Cập nhật {new Date(data.observedAt).toLocaleString('vi-VN')} · tự làm mới mỗi 30 giây
            khi mở
          </span>
        )}
      </div>
      {open && <PaymentReconciliationPanel />}
      {error && <p role="alert">{error} Dữ liệu hiển thị trước đó có thể đã cũ.</p>}
      {data && (
        <>
          <div className="workflow-monitor-metrics">
            {Object.entries(SEVERITY).map(([key, label]) => (
              <button
                type="button"
                key={key}
                className={`workflow-monitor-metric ${key.toLowerCase()}`}
                onClick={() => setSeverity(key)}
                aria-pressed={severity === key}
              >
                <strong>{count(key)}</strong>
                <span>{label}</span>
              </button>
            ))}
          </div>
          <div className="workflow-monitor-readiness" role="status">
            <p>
              {data.emailConfigured
                ? 'Email đã có cấu hình gửi, cần kiểm tra giao nhận từ nhà cung cấp.'
                : 'Email chưa đủ cấu hình gửi thật.'}
            </p>
            <p>
              {gateway?.payosConfigured
                ? 'PayOS đã có cấu hình, chưa chứng minh kết nối ngân hàng thực tế.'
                : 'PayOS chưa đủ cấu hình thu tiền thật.'}
            </p>
            <p>
              Hợp đồng được thẩm định độc lập có biên bản. Xác thực chứng thư số tự động chưa được
              tích hợp.
            </p>
          </div>
          <div className="workflow-monitor-stages">
            {Object.entries(STAGES).map(([key, label]) => (
              <section key={key}>
                <h4>{label}</h4>
                {data.stages
                  .filter((row) => row.stage === key)
                  .map((row) => (
                    <p key={row.status}>
                      {STATUS[row.status] || row.status}
                      <strong>{row.count}</strong>
                    </p>
                  ))}
                {!data.stages.some((row) => row.stage === key) && <p>Chưa có dữ liệu</p>}
              </section>
            ))}
          </div>
          <label>
            Mức độ{' '}
            <select value={severity} onChange={(e) => setSeverity(e.target.value)}>
              <option value="ALL">Tất cả</option>
              {Object.entries(SEVERITY).map(([key, label]) => (
                <option key={key} value={key}>
                  {label}
                </option>
              ))}
            </select>
          </label>
          <div className="workflow-monitor-table">
            <table>
              <thead>
                <tr>
                  <th>Mức độ</th>
                  <th>Tham chiếu</th>
                  <th>Trạng thái</th>
                  <th>Việc cần làm</th>
                </tr>
              </thead>
              <tbody>
                {findings.map((row, i) => (
                  <tr key={`${row.category}-${row.reference}-${i}`}>
                    <td>{SEVERITY[row.severity]}</td>
                    <td>{row.reference}</td>
                    <td>{STATUS[row.status] || row.status}</td>
                    <td>{row.next_action}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination {...findingsPage} label="cảnh báo nghiệp vụ"/>
          {!findings.length && (
            <p>
              Chưa ghi nhận mục cần xử lý trong danh sách đang hiển thị. Kết quả này chưa xác nhận
              tính hợp lệ pháp lý hoặc thu tiền thực tế.
            </p>
          )}
          <p>
            Danh sách được phân trang; tổng số tính trên toàn bộ dữ liệu. Cảnh báo thẩm
            định sau {data.reviewAlertHours} giờ, chuyển sự kiện và email sau{' '}
            {data.deliveryAlertSeconds} giây.
          </p>
        </>
      )}
    </details>
  );
}
