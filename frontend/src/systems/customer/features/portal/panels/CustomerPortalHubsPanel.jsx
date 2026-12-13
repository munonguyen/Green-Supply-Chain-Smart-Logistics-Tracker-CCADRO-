import React from 'react';
import { MapPin, Thermometer, Zap } from 'lucide-react';
import { HUB_CORRIDOR_DIRECTORY } from '../../../../../services/logisticsReferenceData';

export default function CustomerPortalHubsPanel({
  cardBg,
  cardBorder,
  subtleBg,
  setBookingForm,
  setActiveTab
}) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
      <div
        style={{
          padding: 24,
          borderRadius: 20,
          background: cardBg,
          border: cardBorder
        }}
      >
        <div style={{ marginBottom: 16 }}>
          <div
            style={{
              fontSize: '0.72rem',
              fontWeight: 800,
              color: '#10b981',
              textTransform: 'uppercase'
            }}
          >
            MẠNG LƯỚI 7 TRUNG TÂM LOGISTICS &amp; CẢNG BIỂN PHÍA NAM
          </div>
          <h2 style={{ fontSize: '1.22rem', fontWeight: 800, margin: '2px 0 4px' }}>
            Danh Mục Hạ Tầng Cảng Biển, Trạm Sạc DC &amp; Kho Chuỗi Lạnh
          </h2>
          <p style={{ fontSize: '0.82rem', opacity: 0.78, margin: 0 }}>
            Dữ liệu vị trí GPS chuẩn xác, hạ tầng sạc điện công suất cao và liên kết cao tốc kết nối
            các vùng kinh tế trọng điểm.
          </p>
        </div>

        <div
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))',
            gap: 16
          }}
        >
          {HUB_CORRIDOR_DIRECTORY.map((hub) => (
            <div
              key={hub.id}
              style={{
                padding: 18,
                borderRadius: 16,
                background: subtleBg,
                border: '1px solid rgba(148, 163, 184, 0.2)',
                display: 'flex',
                flexDirection: 'column',
                justifyContent: 'space-between',
                gap: 12
              }}
            >
              <div>
                <div
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    marginBottom: 4
                  }}
                >
                  <span
                    style={{
                      fontSize: '0.7rem',
                      fontWeight: 800,
                      color: '#38bdf8',
                      background: 'rgba(56, 189, 248, 0.12)',
                      padding: '2px 8px',
                      borderRadius: 6
                    }}
                  >
                    {hub.code}
                  </span>
                  <span style={{ fontSize: '0.74rem', opacity: 0.75 }}>
                    Tải trọng tối đa: <strong>{hub.maxWeightTons}T</strong>
                  </span>
                </div>

                <h3 style={{ fontSize: '1.1rem', fontWeight: 800, margin: '4px 0 6px' }}>
                  {hub.label}
                </h3>

                <div style={{ fontSize: '0.78rem', opacity: 0.85, marginBottom: 8 }}>
                  <MapPin size={13} style={{ display: 'inline', verticalAlign: '-2px' }} />{' '}
                  {hub.address}
                </div>

                <div style={{ display: 'grid', gap: 5, fontSize: '0.75rem' }}>
                  <div>
                    <span style={{ opacity: 0.7 }}>Trục giao thông:</span>{' '}
                    <strong>{hub.primaryHighways}</strong>
                  </div>
                  <div>
                    <span style={{ opacity: 0.7 }}>Hải quan:</span> <span>{hub.customsGate}</span>
                  </div>
                  <div style={{ color: '#10b981' }}>
                    <Zap size={12} style={{ display: 'inline', verticalAlign: '-1px' }} />{' '}
                    <strong>{hub.evChargers}</strong>
                  </div>
                  <div style={{ color: '#38bdf8' }}>
                    <Thermometer size={12} style={{ display: 'inline', verticalAlign: '-1px' }} />{' '}
                    {hub.coldChainSupport}
                  </div>
                </div>
              </div>

              <div style={{ display: 'flex', gap: 8, marginTop: 4 }}>
                <button
                  type="button"
                  onClick={() => {
                    setBookingForm((prev) => ({ ...prev, originId: hub.id }));
                    setActiveTab('booking');
                  }}
                  style={{
                    flex: 1,
                    padding: '7px 10px',
                    borderRadius: 8,
                    border: '1px solid #10b981',
                    background: 'rgba(16, 185, 129, 0.12)',
                    color: '#10b981',
                    fontSize: '0.75rem',
                    fontWeight: 700,
                    cursor: 'pointer'
                  }}
                >
                  Xuất phát từ đây
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setBookingForm((prev) => ({ ...prev, destinationId: hub.id }));
                    setActiveTab('booking');
                  }}
                  style={{
                    flex: 1,
                    padding: '7px 10px',
                    borderRadius: 8,
                    border: '1px solid rgba(56, 189, 248, 0.4)',
                    background: 'rgba(56, 189, 248, 0.12)',
                    color: '#38bdf8',
                    fontSize: '0.75rem',
                    fontWeight: 700,
                    cursor: 'pointer'
                  }}
                >
                  Giao hàng đến đây
                </button>
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
