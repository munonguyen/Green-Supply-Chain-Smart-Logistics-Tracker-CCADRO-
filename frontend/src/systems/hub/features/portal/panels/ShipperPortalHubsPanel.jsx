import React from 'react';

export default function ShipperPortalHubsPanel({
  cardBg,
  cardBorder,
  hubs,
  subtleBg,
  selectedHubCode,
  textMuted,
  setSelectedHubCode,
  setActiveTab
}) {
  return (
    <section
      style={{
        background: cardBg,
        border: cardBorder,
        borderRadius: 16,
        padding: '20px 22px'
      }}
    >
      <div style={{ marginBottom: 16 }}>
        <div
          style={{
            fontSize: '0.7rem',
            fontWeight: 800,
            color: '#059669',
            textTransform: 'uppercase'
          }}
        >
          MẠNG LƯỚI 4 TRỤ SỞ ĐIỀU PHỐI KHU VỰC (LOCAL DISTRIBUTION HUBS)
        </div>
        <div style={{ fontSize: '1rem', fontWeight: 800, marginTop: 2 }}>
          Danh sách Trụ sở tiếp nhận dữ liệu từ Container và điều phối Shipper nội khu
        </div>
      </div>

      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(min(100%, 290px), 1fr))',
          gap: 16
        }}
      >
        {hubs.map((hub) => (
          <div
            key={hub.hubCode}
            style={{
              padding: 18,
              borderRadius: 14,
              background: subtleBg,
              border: selectedHubCode === hub.hubCode ? '2px solid #10b981' : cardBorder
            }}
          >
            <div style={{ fontSize: '0.95rem', fontWeight: 800 }}>{hub.hubName}</div>
            <div style={{ fontSize: '0.76rem', color: '#059669', fontWeight: 700, marginTop: 3 }}>
              Mã Trụ sở: {hub.hubCode} • Hệ thống: {hub.externalSystemName}
            </div>
            <div style={{ fontSize: '0.76rem', color: textMuted, marginTop: 6 }}>
              Địa chỉ: {hub.address}
            </div>
            <div style={{ fontSize: '0.74rem', color: textMuted, marginTop: 4 }}>
              Tọa độ tâm: ({hub.centerLat.toFixed(4)}, {hub.centerLng.toFixed(4)}) • Bán kính điều
              phối: {hub.coverageRadiusKm} km
            </div>
            <button
              type="button"
              onClick={() => {
                setSelectedHubCode(hub.hubCode);
                setActiveTab('dispatch');
              }}
              style={{
                marginTop: 12,
                padding: '7px 13px',
                borderRadius: 9,
                border: 'none',
                background: 'linear-gradient(135deg, #10b981, #059669)',
                color: '#fff',
                fontSize: '0.75rem',
                fontWeight: 800,
                cursor: 'pointer'
              }}
            >
              Mở Bảng Điều Phối Trụ Sở Này
            </button>
          </div>
        ))}
      </div>
    </section>
  );
}
