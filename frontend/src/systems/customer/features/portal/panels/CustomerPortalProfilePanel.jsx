import React from 'react';
import { Bell, UserCheck } from 'lucide-react';

export default function CustomerPortalProfilePanel({
  cardBg,
  cardBorder,
  user,
  kpiStats,
  subtleBg,
  notifPrefs,
  setNotifPrefs
}) {
  return (
    <div
      style={{
        display: 'grid',
        gridTemplateColumns: 'repeat(auto-fit, minmax(min(100%, 300px), 1fr))',
        gap: 24
      }}
    >
      <div
        style={{
          padding: 24,
          borderRadius: 20,
          background: cardBg,
          border: cardBorder
        }}
      >
        <h2
          style={{
            fontSize: '1.14rem',
            fontWeight: 800,
            marginBottom: 16,
            display: 'flex',
            alignItems: 'center',
            gap: 8
          }}
        >
          <UserCheck size={19} color="#10b981" /> Hồ Sơ Tài Khoản Doanh Nghiệp B2B
        </h2>

        <div style={{ display: 'grid', gap: 12, fontSize: '0.85rem' }}>
          {[
            { label: 'Người đại diện', value: user?.fullName || 'Đại Diện Chủ Hàng' },
            {
              label: 'Tên doanh nghiệp',
              value: user?.companyName || 'Doanh Nghiệp Đối Tác B2B'
            },
            {
              label: 'Mã định danh Đối tác',
              value: user?.customerId || 'B2B_PARTNER'
            },
            { label: 'Tài khoản đăng nhập', value: `@${user?.username || 'user'}` },
            { label: 'Email nhận chứng từ ESG', value: user?.email || 'Chưa cập nhật' },
            { label: 'Số điện thoại điều phối', value: user?.phone || 'Chưa cập nhật' },
            { label: 'Tổng số đơn đã thuê', value: `${kpiStats.totalOrders} vận đơn` }
          ].map((row) => (
            <div
              key={row.label}
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                paddingBottom: 10,
                borderBottom: '1px solid rgba(148, 163, 184, 0.14)'
              }}
            >
              <span style={{ opacity: 0.75 }}>{row.label}</span>
              <strong>{row.value}</strong>
            </div>
          ))}
        </div>
      </div>

      <div
        style={{
          padding: 24,
          borderRadius: 20,
          background: cardBg,
          border: cardBorder
        }}
      >
        <h2
          style={{
            fontSize: '1.14rem',
            fontWeight: 800,
            marginBottom: 16,
            display: 'flex',
            alignItems: 'center',
            gap: 8
          }}
        >
          <Bell size={19} color="#38bdf8" /> Cấu Hình Nhận Cảnh Báo &amp; Chứng Từ Tự Động
        </h2>

        <div style={{ display: 'grid', gap: 12 }}>
          {[
            {
              key: 'deviationAlert',
              title: 'Cảnh báo khi phương tiện lệch hành lang an toàn (> 200m)',
              desc: 'Nhận thông báo tức thì khi xe chở hàng của doanh nghiệp có dấu hiệu lệch lộ trình.'
            },
            {
              key: 'etaArrivalAlert',
              title: 'Thông báo trước 15 phút khi xe sắp cập cảng / kho đích',
              desc: 'Giúp bộ phận kho bãi chủ động bố trí cầu nâng và nhân sự bốc dỡ.'
            },
            {
              key: 'autoEpodEmail',
              title: 'Tự động gửi biên bản ePOD & chứng nhận CO2e ISO 14083 qua Email',
              desc: 'Gửi ngay sau khi hoàn tất bàn giao lô hàng.'
            },
            {
              key: 'monthlyEsgDigest',
              title: 'Báo cáo tổng hợp phát thải Scope 3 định kỳ hàng tháng',
              desc: 'Tổng hợp dữ liệu phục vụ kiểm toán ESG và khai báo hải quan xanh CBAM.'
            }
          ].map((item) => (
            <label
              key={item.key}
              style={{
                display: 'flex',
                alignItems: 'flex-start',
                gap: 12,
                padding: 12,
                borderRadius: 12,
                background: subtleBg,
                cursor: 'pointer'
              }}
            >
              <input
                type="checkbox"
                checked={notifPrefs[item.key]}
                onChange={(e) =>
                  setNotifPrefs((prev) => ({ ...prev, [item.key]: e.target.checked }))
                }
                style={{ marginTop: 4, accentColor: '#10b981' }}
              />
              <div>
                <strong style={{ display: 'block', fontSize: '0.84rem', marginBottom: 2 }}>
                  {item.title}
                </strong>
                <span style={{ fontSize: '0.75rem', opacity: 0.78 }}>{item.desc}</span>
              </div>
            </label>
          ))}
        </div>
      </div>
    </div>
  );
}
