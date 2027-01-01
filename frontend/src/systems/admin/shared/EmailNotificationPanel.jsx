import Pagination from '../../../shared/components/pagination/Pagination';
import { useRemoteList, useListPage, hasBackendListSession } from '../../../hooks/usePagedList';
import React, { useState } from 'react';
import { api } from '../../../services/api';

const STATUS = {
  PENDING: 'Đang chờ gửi',
  PROCESSING: 'Đang gửi',
  SENT: 'Nhà cung cấp đã tiếp nhận',
  PROVIDER_ACCEPTED: 'Nhà cung cấp đã tiếp nhận',
  PUBLISHED: 'Đã chuyển qua Kafka',
  FAILED: 'Gửi lỗi',
  REVIEW_REQUIRED: 'Cần đối soát nhà cung cấp'
};
const EVENTS = {
  CONTRACT_INVITATION: 'Email PDF hợp đồng',
  PAYMENT_RECEIPT: 'Email biên nhận thanh toán',
  COMPANY_APPLICATION_RECEIVED: 'Tiếp nhận đăng ký doanh nghiệp',
  COMPANY_APPLICATION_APPROVED: 'Duyệt đăng ký doanh nghiệp',
  COMPANY_APPLICATION_REJECTED: 'Bổ sung đăng ký doanh nghiệp',
  CONTRACT_SIGNED_COPY_RECEIVED: 'Nhận hợp đồng có chữ ký',
  CONTRACT_APPROVED: 'Xác nhận hợp đồng gửi lại',
  CONTRACT_REJECTED: 'Yêu cầu gửi lại hợp đồng'
};
export default function EmailNotificationPanel() {
  const [open, setOpen] = useState(false);
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [selected, setSelected] = useState('');
  const [kind, setKind] = useState('BUSINESS');
  const [reference, setReference] = useState('');
  const [checked, setChecked] = useState(false);
  const live = typeof hasBackendListSession === 'function' && hasBackendListSession();
  const remote = useRemoteList('emailJobs', {}, { enabled: live && open, refreshMs:30000 });
  const emailPage = useListPage(remote.enabled ? remote.items : data?.jobs || [], remote);
  const getConfiguration = () => live ? api.getListSummary('emailJobs') : api.getBusinessEmailJobs();

  const load = async () => {
    setBusy(true);
    setError('');
    try {
      setData((await getConfiguration()).result);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  const retry = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      await api.retryBusinessEmail(selected, {
        providerChecked: checked,
        evidenceReference: reference,
        ...(kind !== 'BUSINESS' ? { kind } : {})
      });
      setSelected('');
      setReference('');
      setChecked(false);
      setData((await getConfiguration()).result);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  return (
    <details
      className="contract-verification"
      onToggle={(e) => {
        setOpen(e.currentTarget.open);
        if (e.currentTarget.open && !data && !busy) void load();
      }}
    >
      <summary>Thông báo email doanh nghiệp</summary>
      <p>Theo dõi email đăng ký doanh nghiệp, PDF hợp đồng và biên nhận thanh toán.</p>
      <button onClick={load} disabled={busy}>
        {busy ? 'Đang tải…' : 'Cập nhật trạng thái email'}
      </button>
      {error && <p role="alert">{error}</p>}
      {data && (
        <>
          <p role="status">
            {data.provider.configured && data.portalConfigured
              ? 'Đã có cấu hình gửi email.'
              : 'Email đang chờ cấu hình gửi thật.'}
          </p>
          {!!data.provider.missingConfiguration?.length && (
            <p>Cần cấu hình {data.provider.missingConfiguration.join(', ')}</p>
          )}
          {!data.portalConfigured && <p>Cần cấu hình URL HTTPS của cổng khách hàng.</p>}
          <div style={{ maxWidth: '100%', overflowX: 'auto' }}>
            <table>
              <thead>
                <tr>
                  <th>Sự kiện</th>
                  <th>Mã tham chiếu</th>
                  <th>Người nhận</th>
                  <th>Trạng thái</th>
                  <th>Số lần gửi</th>
                  <th>Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {emailPage.items.map((row) => (
                  <tr key={`${row.kind || 'BUSINESS'}-${row.id}`}>
                    <td>{EVENTS[row.event_type] || row.event_type}</td>
                    <td>{row.aggregate_reference}</td>
                    <td>{row.recipient_email}</td>
                    <td>
                      {STATUS[row.status] || row.status}
                      {row.last_error && <p>{row.last_error}</p>}
                    </td>
                    <td>{row.attempts}</td>
                    <td>
                      {['FAILED', 'REVIEW_REQUIRED'].includes(row.status) && (
                        <button
                          onClick={() => {
                            setSelected(row.id);
                            setKind(row.kind || 'BUSINESS');
                            setReference('');
                            setChecked(false);
                          }}
                        >
                          Đối soát và gửi lại
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination {...emailPage} label="email"/>
          {!emailPage.items.length && <p>Chưa có email nghiệp vụ trong hộp thư xử lý.</p>}
          {!!(data.outboxCount || data.outbox?.length) && (
            <p>
              {data.outboxCount || data.outbox?.length} sự kiện đang chờ chuyển qua Kafka hoặc cần xử lý lỗi phát sự
              kiện.
            </p>
          )}
        </>
      )}
      {selected && (
        <form onSubmit={retry}>
          <label className="contract-verification-check">
            <input
              required
              type="checkbox"
              checked={checked}
              onChange={(e) => setChecked(e.target.checked)}
            />
            Đã đối soát nhà cung cấp và xác nhận cần gửi lại
          </label>
          <label>
            Biên bản / tham chiếu đối soát
            <textarea
              required
              maxLength={2000}
              value={reference}
              onChange={(e) => setReference(e.target.value)}
            />
          </label>
          <button disabled={busy || !checked} type="submit">
            Xếp hàng gửi lại
          </button>
          <button type="button" onClick={() => setSelected('')}>
            Hủy
          </button>
        </form>
      )}
    </details>
  );
}
