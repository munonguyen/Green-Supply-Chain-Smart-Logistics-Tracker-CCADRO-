import React from 'react';
import { HANDOVER_STATUS_META } from '../shipperPortalModel';

export default function ShipperPortalContainersPanel({
  cardBg,
  cardBorder,
  handovers,
  subtleBg,
  textMuted,
  canIngestAndDispatch,
  handleIngestManifestToHub,
  setSelectedHubCode,
  setActiveTab,
  handleAutoDispatchByProximity,
  demoIdentity,
  openDriverChat,
  textPrimary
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
            color: '#0284c7',
            textTransform: 'uppercase'
          }}
        >
          DANH SÁCH CONTAINER MIDDLE-MILE BÀN GIAO DỮ LIỆU VỀ TRỤ SỞ
        </div>
        <div style={{ fontSize: '1rem', fontWeight: 800, marginTop: 2 }}>
          Container cập bãi & trạng thái truyền dữ liệu Manifest sang hệ thống Trụ sở
        </div>
      </div>

      <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        {handovers.map((h) => {
          const meta =
            HANDOVER_STATUS_META[h.handoverStatus] || HANDOVER_STATUS_META.AWAITING_ARRIVAL;
          return (
            <div
              key={h.containerCode}
              style={{
                padding: '16px 18px',
                borderRadius: 14,
                background: subtleBg,
                border: cardBorder,
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: 12
              }}
            >
              <div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                  <span style={{ fontSize: '0.96rem', fontWeight: 800 }}>
                    Container {h.containerCode}
                  </span>
                  <span
                    style={{
                      fontSize: '0.72rem',
                      fontWeight: 800,
                      padding: '3px 9px',
                      borderRadius: 999,
                      color: meta.color,
                      background: meta.bg
                    }}
                  >
                    {meta.label}
                  </span>
                </div>
                <div style={{ fontSize: '0.78rem', color: textMuted, marginTop: 4 }}>
                  Trụ sở nhận: <strong>{h.hubCode}</strong> ({h.destinationHub}) • Cổng:{' '}
                  {h.dockGate} • Tài xế: {h.driverName} ({h.vehiclePlate})
                </div>
              </div>

              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                {canIngestAndDispatch && (
                  <>
                    <button
                      type="button"
                      onClick={() => handleIngestManifestToHub(h.containerCode)}
                      style={{
                        padding: '7px 12px',
                        borderRadius: 9,
                        border: '1px solid rgba(217, 119, 6, 0.4)',
                        background: 'rgba(245, 158, 11, 0.14)',
                        color: '#d97706',
                        fontSize: '0.75rem',
                        fontWeight: 800,
                        cursor: 'pointer'
                      }}
                    >
                      1. Gửi dữ liệu Manifest sang {h.hubCode}
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setSelectedHubCode(h.hubCode);
                        setActiveTab('dispatch');
                        handleAutoDispatchByProximity(h.hubCode, h.containerCode);
                      }}
                      style={{
                        padding: '7px 12px',
                        borderRadius: 9,
                        border: 'none',
                        background: 'linear-gradient(135deg, #10b981, #059669)',
                        color: '#fff',
                        fontSize: '0.75rem',
                        fontWeight: 800,
                        cursor: 'pointer'
                      }}
                    >
                      {demoIdentity
                        ? `2. Tự động chia đơn cho Shipper ${h.hubCode}`
                        : '2. Giao dải mã cho Shipper'}
                    </button>
                  </>
                )}
                <button
                  type="button"
                  onClick={() => openDriverChat(h)}
                  style={{
                    padding: '7px 12px',
                    borderRadius: 9,
                    border: cardBorder,
                    background: cardBg,
                    color: textPrimary,
                    fontSize: '0.75rem',
                    fontWeight: 700,
                    cursor: 'pointer'
                  }}
                >
                  Chat Tài xế
                </button>
              </div>
            </div>
          );
        })}
      </div>
    </section>
  );
}
