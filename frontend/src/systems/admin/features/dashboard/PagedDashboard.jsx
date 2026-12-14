import { useAuth } from '../../../../context/AuthContext';
import SearchField from '../../../../shared/components/search/SearchField';
import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { RefreshCw, Plus, Package, Truck, Bell, Wallet, ArrowUpRight } from 'lucide-react';
import { api } from '../../../../services/api';
import { identityProfile } from '../../../../hooks/useLiveIdentity';
import { useListPage, useRemoteList } from '../../../../hooks/usePagedList';
import Pagination from '../../../../shared/components/pagination/Pagination';
import RealTimeFleetMap3D from '../../../../shared/map/RealTimeFleetMap3D';
import './paged-dashboard.css';

const TABS = [
  ['shipments', 'Vận đơn', '/shipments'],
  ['vehicles', 'Phương tiện', '/governance'],
  ['containers', 'Container', '/containers'],
  ['payments', 'Thanh toán', '/customer'],
  ['contracts', 'Hợp đồng', '/admin/data'],
  ['companies', 'Doanh nghiệp', '/admin/companies'],
  ['staff', 'Nhân sự', '/admin/staff'],
  ['branches', 'Chi nhánh', '/admin/branches'],
  ['users', 'Tài khoản', '/admin/users'],
  ['incidents', 'Sự cố', '/governance'],
  ['notifications', 'Thông báo', '/admin/data']
];
const COLUMNS = {
  shipments: [
    ['shipmentCode', 'Vận đơn'],
    ['customerId', 'Khách hàng'],
    ['originName', 'Điểm đi'],
    ['destinationName', 'Điểm đến'],
    ['status', 'Trạng thái']
  ],
  vehicles: [
    ['vehicleCode', 'Phương tiện'],
    ['plateNumber', 'Biển số'],
    ['fuelType', 'Nhiên liệu'],
    ['status', 'Trạng thái']
  ],
  containers: [
    ['containerCode', 'Container'],
    ['assignedShipmentCode', 'Vận đơn'],
    ['driverName', 'Tài xế'],
    ['status', 'Trạng thái']
  ],
  payments: [
    ['transactionCode', 'Giao dịch'],
    ['customerName', 'Doanh nghiệp'],
    ['shipmentCode', 'Vận đơn'],
    ['totalAmountVnd', 'Phải thu'],
    ['paymentStatus', 'Trạng thái']
  ],
  contracts: [
    ['contractNumber', 'Hợp đồng'],
    ['customerName', 'Doanh nghiệp'],
    ['contractType', 'Loại'],
    ['contractStatus', 'Trạng thái']
  ],
  companies: [
    ['companyCode', 'Mã'],
    ['companyName', 'Doanh nghiệp'],
    ['taxCode', 'Mã số thuế'],
    ['activeUserCount', 'Tài khoản'],
    ['kycStatus', 'Xác minh']
  ],
  staff: [
    ['employeeCode', 'Mã nhân sự'],
    ['fullName', 'Họ tên'],
    ['roleCode', 'Vai trò'],
    ['branchName', 'Chi nhánh'],
    ['verificationStatus', 'Hồ sơ']
  ],
  branches: [
    ['branchCode', 'Mã'],
    ['branchName', 'Chi nhánh'],
    ['city', 'Tỉnh thành'],
    ['activeStaffCount', 'Nhân sự']
  ],
  users: [
    ['username', 'Tài khoản'],
    ['fullName', 'Họ tên'],
    ['role', 'Vai trò'],
    ['companyName', 'Doanh nghiệp'],
    ['status', 'Trạng thái']
  ],
  incidents: [
    ['incidentCode', 'Sự cố'],
    ['incidentType', 'Loại'],
    ['severity', 'Mức độ'],
    ['status', 'Trạng thái']
  ],
  notifications: [
    ['title', 'Thông báo'],
    ['severity', 'Mức độ'],
    ['status', 'Trạng thái']
  ]
};
const LABELS = {
  PAID: 'Đã thanh toán',
  PENDING: 'Đang chờ',
  PLANNED: 'Chờ điều phối',
  IN_TRANSIT: 'Đang vận chuyển',
  EN_ROUTE: 'Đang chạy',
  COMPLETED: 'Hoàn tất',
  AVAILABLE: 'Sẵn sàng',
  MAINTENANCE: 'Bảo trì',
  ASSIGNED: 'Đã phân công',
  DRAFT: 'Dự thảo',
  SIGNED_ACTIVE: 'Đang hiệu lực',
  SETTLED: 'Đã quyết toán',
  APPROVED: 'Đã duyệt',
  VERIFIED: 'Đã xác minh',
  ACTIVE: 'Hoạt động',
  ACKNOWLEDGED: 'Đã xác nhận',
  PENDING_REVIEW: 'Chờ thẩm định',
  MASTER_MSA: 'Hợp tác chính thức',
  SPOT_TRIP: 'Hợp đồng chuyến',
  NET30_CREDIT: 'Công nợ 30 ngày'
};
const money = (value) => `${Number(value || 0).toLocaleString('vi-VN')} ₫`;

export default function PagedDashboard() {
  const { user } = useAuth();
  const isAdmin = user?.role === 'ADMIN';
  const tabs = isAdmin
    ? TABS
    : TABS.filter(([key]) =>
        ['shipments', 'vehicles', 'containers', 'incidents', 'notifications'].includes(key)
      );
  const [selectedResource, setResource] = useState('shipments');
  const resource = tabs.some(([key]) => key === selectedResource) ? selectedResource : 'shipments';
  const [search, setSearch] = useState('');
  const [mapOpen, setMapOpen] = useState(false);
  const [snapshot, setSnapshot] = useState(null);
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);
  const [busy, setBusy] = useState(false);
  const remote = useRemoteList(resource, { q: search }, { enabled: true, refreshMs: 30000 });
  const rows =
    resource === 'users' ? remote.items.map((row) => identityProfile(row)) : remote.items;
  const list = useListPage(rows, remote, search);
  useEffect(() => {
    let current = true;
    let running = false;
    const load = async () => {
      if (running || document.hidden) return;
      running = true;
      setBusy(true);
      try {
        const response = await api.getDashboardSummary(!isAdmin);
        if (current) {
          setSnapshot(response.result);
          setError('');
        }
      } catch (e) {
        if (current) setError(e.message);
      } finally {
        running = false;
        if (current) setBusy(false);
      }
    };
    load();
    const timer = setInterval(load, 30000);
    const changed = () => load();
    window.addEventListener('verdant:list-changed', changed);
    return () => {
      current = false;
      clearInterval(timer);
      window.removeEventListener('verdant:list-changed', changed);
    };
  }, [revision, isAdmin]);
  const counts = snapshot?.counts;
  const cards = [
    ['Vận đơn', counts?.shipments, Package, `${counts?.completed_shipments ?? '—'} hoàn tất`],
    ['Phương tiện', counts?.vehicles, Truck, `${counts?.containers ?? '—'} container`],
    [
      'Cảnh báo cần xử lý',
      counts ? Number(counts.open_incidents) + Number(counts.unacked_notifications) : null,
      Bell,
      `${counts?.open_incidents ?? '—'} sự cố đang mở`
    ],
    isAdmin
      ? [
          'Doanh thu đã ghi nhận',
          snapshot ? money(snapshot.finance.paid_vnd) : null,
          Wallet,
          `${snapshot?.finance.transactions ?? '—'} giao dịch`
        ]
      : ['Chuyến vận tải', counts?.trips, Truck, 'Dữ liệu vận hành toàn hệ thống']
  ];
  const current = tabs.find(([key]) => key === resource);
  return (
    <main className="page-body lv-dashboard paged-dashboard">
      <section className="lv-hero">
        <div className="lv-hero-copy">
          <span className="lv-hero-date">{new Date().toLocaleDateString('vi-VN')}</span>
          <h2>Điều hành vận tải</h2>
          <p>Theo dõi đội xe, vận đơn và các hồ sơ cần xử lý.</p>
          <div className="lv-actions">
            <Link className="lv-primary" to="/shipments/new">
              <Plus size={17} /> Tạo vận đơn
            </Link>
            <button
              type="button"
              className="lv-refresh"
              disabled={busy}
              onClick={() => {
                setRevision((n) => n + 1);
                remote.reload();
              }}
            >
              <RefreshCw size={16} /> Cập nhật
            </button>
          </div>
        </div>
      </section>
      <p className="lv-sync" role="status">
        {snapshot
          ? `Cập nhật ${new Date(snapshot.checkedAt).toLocaleTimeString('vi-VN')} · làm mới mỗi 30 giây khi mở`
          : 'Đang tải thống kê toàn hệ thống…'}
      </p>
      {error && (
        <p className="lv-warning" role="alert">
          {error}. Số liệu trước đó có thể đã cũ.
        </p>
      )}
      <section className="paged-dashboard-metrics">
        {cards.map(([label, value, Icon, detail]) => (
          <article key={label} className="card">
            <Icon size={21} />
            <span>{label}</span>
            <strong>{value ?? '—'}</strong>
            <small>{detail}</small>
          </article>
        ))}
      </section>
      <section className="card paged-dashboard-list">
        <div className="paged-dashboard-tabs" role="tablist" aria-label="Danh sách điều hành">
          {tabs.map(([key, label]) => (
            <button
              key={key}
              role="tab"
              aria-selected={resource === key}
              onClick={() => {
                setResource(key);
                setSearch('');
              }}
            >
              {label}
            </button>
          ))}
        </div>
        <div className="paged-dashboard-toolbar">
          <SearchField
            label={`Tìm kiếm ${current[1].toLowerCase()}`}
            value={search}
            onValueChange={setSearch}
            placeholder="Nhập mã hoặc tên…"
          />
          <Link to={current[2]}>
            Quản lý {current[1].toLowerCase()} <ArrowUpRight size={15} />
          </Link>
        </div>
        <div className="paged-dashboard-table">
          <table>
            <thead>
              <tr>
                {COLUMNS[resource].map(([key, label]) => (
                  <th key={key}>{label}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {rows.length === 0 && (
                <tr>
                  <td colSpan={COLUMNS[resource].length} role="status">
                    {remote.loading
                      ? 'Đang tải danh sách…'
                      : remote.error
                        ? 'Chưa tải được dữ liệu. Xem lỗi và thử lại bên dưới.'
                        : 'Chưa có dữ liệu phù hợp với bộ lọc.'}
                  </td>
                </tr>
              )}
              {rows.map((row) => (
                <tr key={row.id || row.transactionCode || row.contractNumber}>
                  {COLUMNS[resource].map(([key]) => (
                    <td key={key}>
                      {key.endsWith('Vnd')
                        ? money(row[key])
                        : LABELS[row[key]] || (row[key] ?? '—')}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <Pagination {...list} label={current[1].toLowerCase()} />
      </section>{' '}
      <section className="card paged-dashboard-map">
        <header>
          <button
            type="button"
            className="dashboard-map-toggle"
            aria-expanded={mapOpen}
            aria-controls="dashboard-fleet-map"
            onClick={() => setMapOpen((open) => !open)}
          >
            {mapOpen ? 'Thu gọn bản đồ đội xe' : 'Xem bản đồ đội xe'}
          </button>
          <Link to="/operations/tracking">
            Mở giám sát <ArrowUpRight size={15} />
          </Link>
        </header>
        {mapOpen && (
          <div id="dashboard-fleet-map">
            <RealTimeFleetMap3D height={320} />
          </div>
        )}
      </section>
      {isAdmin && snapshot && (
        <section className="paged-dashboard-finance">
          <p>
            Chờ thu <strong>{money(snapshot.finance.pending_vnd)}</strong>
          </p>
          <p>
            Công nợ <strong>{money(snapshot.finance.net30_vnd)}</strong>
          </p>
          <p>
            Doanh nghiệp <strong>{counts.companies}</strong>
          </p>
          <p>
            Nhân sự <strong>{counts.staff}</strong>
          </p>
        </section>
      )}
      {isAdmin && snapshot && (
        <section className="paged-dashboard-monthly card" aria-label="Doanh thu theo tháng">
          <h3>Doanh thu đã ghi nhận theo tháng</h3>
          {snapshot.monthlyRevenue.length ? (
            snapshot.monthlyRevenue.map((month) => (
              <p key={month.month}>
                <span>{month.month}</span>
                <strong>{money(month.paid_vnd)}</strong>
              </p>
            ))
          ) : (
            <p>Chưa có doanh thu trong 6 tháng gần đây.</p>
          )}
        </section>
      )}
    </main>
  );
}
