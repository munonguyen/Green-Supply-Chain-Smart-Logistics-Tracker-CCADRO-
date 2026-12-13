import React from 'react';
import { Download, FileCheck2, PlusCircle } from 'lucide-react';

export default function CustomerPortalCarbonPanel({
  cardBg,
  cardBorder,
  userOwnShipments,
  subtleBg,
  setActiveTab,
  setSelectedCertificate,
  handleDownloadCertificate,
  selectedCertificate
}) {
  return (
    <div
      style={{
        padding: 24,
        borderRadius: 20,
        background: cardBg,
        border: cardBorder
      }}
    >
      <div style={{ marginBottom: 18 }}>
        <h2 style={{ fontSize: '1.2rem', fontWeight: 800, margin: '0 0 4px' }}>
          Dữ liệu carbon minh họa — chưa phải chứng nhận
        </h2>
        <p style={{ fontSize: '0.82rem', opacity: 0.78, margin: 0 }}>
          Dữ liệu demo để minh họa giao diện, không phải phép đo CO₂, mức giảm đã xác minh hoặc
          chứng nhận ISO/GLEC.
        </p>
      </div>

      {userOwnShipments.length === 0 ? (
        <div
          style={{
            padding: '44px 20px',
            textAlign: 'center',
            borderRadius: 16,
            background: subtleBg,
            border: '1px dashed rgba(148,163,184,0.3)'
          }}
        >
          <FileCheck2 size={34} color="#10b981" style={{ opacity: 0.6, marginBottom: 10 }} />
          <h3 style={{ fontSize: '1.05rem', fontWeight: 800, marginBottom: 6 }}>
            Chưa có chứng nhận ISO 14083 nào
          </h3>
          <p style={{ fontSize: '0.82rem', opacity: 0.75, marginBottom: 16 }}>
            Sau khi bạn đặt thuê xe xanh, hệ thống sẽ tự động băm mã SHA-256 và cấp chứng chỉ giảm
            phát thải CO2e tại đây.
          </p>
          <button
            type="button"
            onClick={() => setActiveTab('booking')}
            className="lp-btn lp-btn--primary lp-btn--sm"
          >
            <PlusCircle size={15} /> Tạo Vận Đơn Để Nhận Chứng Chỉ
          </button>
        </div>
      ) : (
        <>
          <div className="table-wrapper">
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.84rem' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid rgba(148,163,184,0.24)' }}>
                  <th style={{ padding: '12px 10px' }}>Mã Vận Đơn</th>
                  <th style={{ padding: '12px 10px' }}>Hành Lang Vận Tải</th>
                  <th style={{ padding: '12px 10px' }}>Phương Tiện</th>
                  <th style={{ padding: '12px 10px' }}>Mốc Diesel</th>
                  <th style={{ padding: '12px 10px' }}>Thực Tế WTW</th>
                  <th style={{ padding: '12px 10px' }}>CO2e Đã Giảm</th>
                  <th style={{ padding: '12px 10px' }}>Chứng Nhận ISO 14083</th>
                </tr>
              </thead>
              <tbody>
                {userOwnShipments.map((s) => (
                  <tr
                    key={s.shipmentCode}
                    style={{ borderBottom: '1px solid rgba(148,163,184,0.12)' }}
                  >
                    <td style={{ padding: '12px 10px', fontWeight: 800, color: '#10b981' }}>
                      {s.shipmentCode}
                    </td>
                    <td style={{ padding: '12px 10px' }}>
                      {s.originName} → {s.destinationName}
                    </td>
                    <td style={{ padding: '12px 10px' }}>{s.vehicleType}</td>
                    <td style={{ padding: '12px 10px' }}>{s.baselineCo2Kg} kg</td>
                    <td style={{ padding: '12px 10px', fontWeight: 700 }}>{s.actualCo2Kg} kg</td>
                    <td style={{ padding: '12px 10px', color: '#10b981', fontWeight: 800 }}>
                      -{s.co2SavedKg} kg (-{s.co2ReductionPct}%)
                    </td>
                    <td style={{ padding: '12px 10px' }}>
                      <div style={{ display: 'flex', gap: 8 }}>
                        <button
                          type="button"
                          onClick={() => setSelectedCertificate(s)}
                          style={{
                            padding: '5px 10px',
                            borderRadius: 8,
                            border: '1px solid rgba(56,189,248,0.35)',
                            background: 'rgba(56,189,248,0.12)',
                            color: '#38bdf8',
                            fontSize: '0.75rem',
                            fontWeight: 700,
                            cursor: 'pointer'
                          }}
                        >
                          Xem Chứng Chỉ
                        </button>
                        <button
                          type="button"
                          onClick={() => handleDownloadCertificate(s)}
                          style={{
                            padding: '5px 10px',
                            borderRadius: 8,
                            border: '1px solid rgba(16,185,129,0.35)',
                            background: 'rgba(16,185,129,0.12)',
                            color: '#10b981',
                            fontSize: '0.75rem',
                            fontWeight: 700,
                            cursor: 'pointer',
                            display: 'inline-flex',
                            alignItems: 'center',
                            gap: 4
                          }}
                        >
                          <Download size={12} /> Tải JSON
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {selectedCertificate && (
            <div
              style={{
                marginTop: 20,
                padding: 20,
                borderRadius: 16,
                background: 'linear-gradient(135deg, #042f2e 0%, #0f172a 100%)',
                border: '1.5px solid #10b981',
                color: '#f8fafc'
              }}
            >
              <div
                style={{
                  display: 'flex',
                  justifyContent: 'space-between',
                  marginBottom: 10
                }}
              >
                <strong style={{ color: '#6ee7b7', fontSize: '0.8rem' }}>
                  CHỨNG NHẬN KIỂM KÊ KHÍ NHÀ KÍNH ISO 14083:2023 •{' '}
                  {selectedCertificate.shipmentCode}
                </strong>
                <button
                  type="button"
                  onClick={() => setSelectedCertificate(null)}
                  style={{
                    background: 'transparent',
                    border: 'none',
                    color: '#cbd5e1',
                    cursor: 'pointer',
                    fontWeight: 800
                  }}
                >
                  Đóng ✕
                </button>
              </div>
              <div
                style={{
                  display: 'grid',
                  gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))',
                  gap: 12,
                  fontSize: '0.82rem'
                }}
              >
                <div>
                  <div style={{ color: '#94a3b8' }}>Doanh nghiệp thụ hưởng:</div>
                  <strong>{selectedCertificate.customerName}</strong>
                </div>
                <div>
                  <div style={{ color: '#94a3b8' }}>Lượng CO2e cắt giảm:</div>
                  <strong style={{ color: '#34d399' }}>
                    -{selectedCertificate.co2SavedKg} kg CO2e (-
                    {selectedCertificate.co2ReductionPct}%)
                  </strong>
                </div>
                <div>
                  <div style={{ color: '#94a3b8' }}>Mã xác thực SHA-256:</div>
                  <code style={{ color: '#38bdf8', fontSize: '0.74rem' }}>
                    {selectedCertificate.certificateHash}
                  </code>
                </div>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
}
