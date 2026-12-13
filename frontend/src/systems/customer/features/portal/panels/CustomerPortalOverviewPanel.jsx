import React from 'react';
import {
  Activity,
  BarChart3,
  Box,
  Navigation,
  PieChart,
  PlusCircle,
  ShieldCheck
} from 'lucide-react';
import MapView from '../../../../../shared/map/MapView';
import RoutePolyline from '../../../../../shared/map/RoutePolyline';
import OriginMarker from '../../../../../shared/map/OriginMarker';
import DestinationMarker from '../../../../../shared/map/DestinationMarker';
import VehicleMarker from '../../../../../shared/map/VehicleMarker';
import { LogisticsHubMarkers } from '../customerPortalModel';

export default function CustomerPortalOverviewPanel({
  isDark,
  user,
  kpiStats,
  setActiveTab,
  containerKpi,
  cardBg,
  cardBorder,
  userOwnShipments,
  subtleBg,
  activeShipment,
  trackingVehiclePosition,
  trackingWaypoints,
  trackingOriginLabel,
  trackingDestLabel,
  trackingSource,
  trackingSpeedKmh
}) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 22 }}>
      {/* Welcome & Quick Action Banner */}
      <div
        style={{
          padding: '22px 24px',
          borderRadius: 18,
          background: isDark
            ? 'linear-gradient(135deg, rgba(6, 78, 59, 0.42) 0%, rgba(15, 23, 42, 0.88) 100%)'
            : 'linear-gradient(135deg, rgba(209, 250, 229, 0.85) 0%, #ffffff 100%)',
          border: '1px solid rgba(16, 185, 129, 0.3)',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          flexWrap: 'wrap',
          gap: 16
        }}
      >
        <div>
          <div
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: 7,
              fontSize: '0.73rem',
              fontWeight: 800,
              color: '#10b981',
              textTransform: 'uppercase',
              letterSpacing: '0.06em',
              marginBottom: 4
            }}
          >
            <ShieldCheck size={15} /> KHÔNG GIAN DỮ LIỆU THỜI GIAN THỰC • TÀI KHOẢN @
            {user?.username || 'customer'}
          </div>
          <h2 style={{ fontSize: '1.35rem', fontWeight: 800, margin: '0 0 6px' }}>
            Xin chào, {user?.fullName || 'Đại Diện Chủ Hàng'} •{' '}
            <span style={{ color: '#10b981' }}>
              {user?.companyName || user?.customerId || 'Đối Tác B2B'}
            </span>
          </h2>
          <p style={{ fontSize: '0.85rem', opacity: 0.84, margin: 0, maxWidth: 760 }}>
            {kpiStats.totalOrders === 0
              ? 'Tài khoản của bạn mới được khởi tạo và hiện chưa có đơn thuê vận chuyển nào. Mọi chỉ số, sơ đồ thống kê và bản đồ 3D sẽ cập nhật theo thời gian thực ngay khi bạn đặt chuyến xe đầu tiên.'
              : `Doanh nghiệp của bạn đang có ${kpiStats.totalOrders} vận đơn thực tế (${kpiStats.inTransitCount} chuyến đang lưu thông, CO₂ được xem ở báo cáo nhiên liệu khai báo).`}
          </p>
        </div>

        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
          <button
            type="button"
            onClick={() => setActiveTab('containers')}
            className="lp-btn lp-btn--ghost lp-btn--sm"
            style={{
              color: '#38bdf8',
              borderColor: 'rgba(56, 189, 248, 0.45)',
              background: 'rgba(56, 189, 248, 0.08)'
            }}
          >
            <Box size={15} /> DS Container ({containerKpi.inTransit} Đi / {containerKpi.completed}{' '}
            Tới)
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('booking')}
            className="lp-btn lp-btn--primary lp-btn--sm"
          >
            <PlusCircle size={16} /> Đặt Thuê Xe Xanh Ngay
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('tracking')}
            className="lp-btn lp-btn--ghost lp-btn--sm"
            style={{
              color: isDark ? '#fff' : '#064e3b',
              borderColor: 'rgba(16, 185, 129, 0.4)'
            }}
          >
            <Navigation size={15} /> Xem Bản Đồ 3D
          </button>
        </div>
      </div>

      {/* ── 3 REAL-TIME CHARTS & DIAGRAMS GRID ── */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(min(100%, 300px), 1fr))',
          gap: 20
        }}
      >
        {/* CHART 1: Real-time CO2e Baseline vs Actual Bar Chart per Order */}
        <div
          style={{
            padding: 22,
            borderRadius: 18,
            background: cardBg,
            border: cardBorder
          }}
        >
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              marginBottom: 14
            }}
          >
            <div>
              <span
                style={{
                  fontSize: '0.7rem',
                  fontWeight: 800,
                  color: '#10b981',
                  textTransform: 'uppercase'
                }}
              >
                SƠ ĐỒ 01 • ĐỐI CHỨNG CARBON THEO VẬN ĐƠN
              </span>
              <h3 style={{ fontSize: '1.02rem', fontWeight: 800, margin: '2px 0 0' }}>
                Phát Thải Thực Tế vs. Mốc Diesel (kg CO2e)
              </h3>
            </div>
            <BarChart3 size={20} color="#10b981" />
          </div>

          {userOwnShipments.length === 0 ? (
            <div
              style={{
                padding: '32px 16px',
                textAlign: 'center',
                borderRadius: 14,
                background: subtleBg,
                border: '1px dashed rgba(148, 163, 184, 0.3)'
              }}
            >
              <BarChart3 size={28} color="#10b981" style={{ opacity: 0.55, marginBottom: 8 }} />
              <div style={{ fontWeight: 700, fontSize: '0.86rem', marginBottom: 4 }}>
                Chưa có dữ liệu phát thải vận đơn
              </div>
              <p style={{ fontSize: '0.76rem', opacity: 0.72, margin: '0 0 12px' }}>
                Biểu đồ so sánh CO2e sẽ tự động vẽ theo thời gian thực ngay khi bạn tạo vận đơn đầu
                tiên.
              </p>
              <button
                type="button"
                onClick={() => setActiveTab('booking')}
                style={{
                  padding: '6px 12px',
                  borderRadius: 8,
                  border: '1px solid #10b981',
                  background: 'rgba(16, 185, 129, 0.14)',
                  color: '#10b981',
                  fontSize: '0.76rem',
                  fontWeight: 700,
                  cursor: 'pointer'
                }}
              >
                + Tạo vận đơn đầu tiên
              </button>
            </div>
          ) : (
            <div style={{ display: 'grid', gap: 12 }}>
              {userOwnShipments.slice(0, 5).map((s) => {
                const ratio = Math.min(
                  100,
                  Math.round((s.actualCo2Kg / Math.max(1, s.baselineCo2Kg)) * 100)
                );
                return (
                  <div key={s.shipmentCode} style={{ fontSize: '0.78rem' }}>
                    <div
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        marginBottom: 4
                      }}
                    >
                      <strong>
                        {s.shipmentCode} ({s.originName.split(',')[0]} →{' '}
                        {s.destinationName.split(',')[0]})
                      </strong>
                      <span style={{ color: '#10b981', fontWeight: 800 }}>
                        -{s.co2SavedKg} kg (-{s.co2ReductionPct}%)
                      </span>
                    </div>
                    <div
                      style={{
                        height: 9,
                        borderRadius: 999,
                        background: 'rgba(148, 163, 184, 0.2)',
                        overflow: 'hidden'
                      }}
                    >
                      <div
                        style={{
                          width: `${ratio}%`,
                          height: '100%',
                          borderRadius: 999,
                          background: 'linear-gradient(90deg, #10b981, #38bdf8)'
                        }}
                      />
                    </div>
                    <div
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        fontSize: '0.7rem',
                        opacity: 0.7,
                        marginTop: 2
                      }}
                    >
                      <span>Thực tế WTW: {s.actualCo2Kg} kg</span>
                      <span>Mốc Diesel: {s.baselineCo2Kg} kg</span>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {/* CHART 2: Fleet Powertrain & Cargo Breakdown Donut Diagram */}
        <div
          style={{
            padding: 22,
            borderRadius: 18,
            background: cardBg,
            border: cardBorder
          }}
        >
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              marginBottom: 14
            }}
          >
            <div>
              <span
                style={{
                  fontSize: '0.7rem',
                  fontWeight: 800,
                  color: '#38bdf8',
                  textTransform: 'uppercase'
                }}
              >
                SƠ ĐỒ 02 • CƠ CẤU ĐỘI XE ĐÃ THUÊ
              </span>
              <h3 style={{ fontSize: '1.02rem', fontWeight: 800, margin: '2px 0 0' }}>
                Phân Bổ Loại Phương Tiện &amp; Tải Trọng
              </h3>
            </div>
            <PieChart size={20} color="#38bdf8" />
          </div>

          {userOwnShipments.length === 0 ? (
            <div
              style={{
                padding: '32px 16px',
                textAlign: 'center',
                borderRadius: 14,
                background: subtleBg,
                border: '1px dashed rgba(148, 163, 184, 0.3)'
              }}
            >
              <PieChart size={28} color="#38bdf8" style={{ opacity: 0.55, marginBottom: 8 }} />
              <div style={{ fontWeight: 700, fontSize: '0.86rem', marginBottom: 4 }}>
                0 phương tiện đang được thuê
              </div>
              <p style={{ fontSize: '0.76rem', opacity: 0.72, margin: 0 }}>
                Khi bạn chọn thuê Xe đầu kéo điện (EV) hoặc Xe tải chuẩn Euro 5, tỷ lệ đội xe xanh
                sẽ hiển thị trực tiếp tại đây.
              </p>
            </div>
          ) : (
            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: 18,
                flexWrap: 'wrap'
              }}
            >
              <svg viewBox="0 0 120 120" width="115" height="115">
                <circle
                  cx="60"
                  cy="60"
                  r="46"
                  fill="none"
                  stroke="rgba(148,163,184,0.2)"
                  strokeWidth="14"
                />
                <circle
                  cx="60"
                  cy="60"
                  r="46"
                  fill="none"
                  stroke="#10b981"
                  strokeWidth="14"
                  strokeDasharray={`${(kpiStats.evCount / Math.max(1, kpiStats.totalOrders)) * 289} 289`}
                  transform="rotate(-90 60 60)"
                />
                <text
                  x="60"
                  y="58"
                  textAnchor="middle"
                  fill="currentColor"
                  fontSize="18"
                  fontWeight="800"
                >
                  {kpiStats.totalOrders}
                </text>
                <text
                  x="60"
                  y="73"
                  textAnchor="middle"
                  fill="#10b981"
                  fontSize="9"
                  fontWeight="700"
                >
                  CHUYẾN XE
                </text>
              </svg>

              <div style={{ flex: 1, display: 'grid', gap: 8, fontSize: '0.8rem' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                  <span>● Xe đầu kéo điện (EV):</span>
                  <strong style={{ color: '#10b981' }}>{kpiStats.evCount} chuyến</strong>
                </div>
                <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                  <span>● Xe tải chuẩn Euro 5:</span>
                  <strong style={{ color: '#38bdf8' }}>{kpiStats.euro5Count} chuyến</strong>
                </div>
                <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                  <span>● Tổng sản lượng luân chuyển:</span>
                  <strong>{kpiStats.totalTonneKm} tấn·km</strong>
                </div>
                <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                  <span>● Tổng cước phí tạm tính:</span>
                  <strong>{kpiStats.totalCostVnd.toLocaleString('vi-VN')} ₫</strong>
                </div>
              </div>
            </div>
          )}
        </div>

        {/* CHART 3: Live Progress & Corridor Status Diagram */}
        <div
          style={{
            padding: 22,
            borderRadius: 18,
            background: cardBg,
            border: cardBorder
          }}
        >
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              marginBottom: 14
            }}
          >
            <div>
              <span
                style={{
                  fontSize: '0.7rem',
                  fontWeight: 800,
                  color: '#f59e0b',
                  textTransform: 'uppercase'
                }}
              >
                SƠ ĐỒ 03 • TIẾN ĐỘ GIAO NHẬN REAL-TIME
              </span>
              <h3 style={{ fontSize: '1.02rem', fontWeight: 800, margin: '2px 0 0' }}>
                Trạng Thái Hành Trình &amp; SLA Giao Hàng
              </h3>
            </div>
            <Activity size={20} color="#f59e0b" />
          </div>

          {userOwnShipments.length === 0 ? (
            <div
              style={{
                padding: '32px 16px',
                textAlign: 'center',
                borderRadius: 14,
                background: subtleBg,
                border: '1px dashed rgba(148, 163, 184, 0.3)'
              }}
            >
              <Activity size={28} color="#f59e0b" style={{ opacity: 0.55, marginBottom: 8 }} />
              <div style={{ fontWeight: 700, fontSize: '0.86rem', marginBottom: 4 }}>
                Chưa có hành trình đang hoạt động
              </div>
              <p style={{ fontSize: '0.76rem', opacity: 0.72, margin: 0 }}>
                Tiến độ % quãng đường, vận tốc GPS và thời gian dự kiến đến (ETA) của từng chuyến sẽ
                cập nhật từng giây tại đây.
              </p>
            </div>
          ) : (
            <div style={{ display: 'grid', gap: 10 }}>
              {userOwnShipments.slice(0, 4).map((s) => (
                <div
                  key={s.shipmentCode}
                  style={{
                    padding: '10px 12px',
                    borderRadius: 10,
                    background: subtleBg,
                    fontSize: '0.78rem'
                  }}
                >
                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      marginBottom: 5
                    }}
                  >
                    <strong>
                      {s.shipmentCode} • {s.licensePlate}
                    </strong>
                    <span style={{ color: '#10b981', fontWeight: 700 }}>
                      {Number(s.progress || 0).toFixed(1)}% ({s.speedKmh} km/h)
                    </span>
                  </div>
                  <div
                    style={{
                      height: 6,
                      borderRadius: 999,
                      background: 'rgba(148,163,184,0.2)',
                      overflow: 'hidden'
                    }}
                  >
                    <div
                      style={{
                        width: `${s.progress}%`,
                        height: '100%',
                        background: '#10b981',
                        transition: 'width 0.5s ease'
                      }}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Embedded Live 3D Map Preview on Overview */}
      <div
        style={{
          padding: 22,
          borderRadius: 20,
          background: cardBg,
          border: cardBorder
        }}
      >
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            marginBottom: 14,
            flexWrap: 'wrap',
            gap: 10
          }}
        >
          <div>
            <span
              style={{
                fontSize: '0.72rem',
                fontWeight: 800,
                color: '#10b981',
                textTransform: 'uppercase'
              }}
            >
              BẢN ĐỒ 3D GOOGLE MAPS TRỰC TUYẾN CỦA DOANH NGHIỆP
            </span>
            <h3 style={{ fontSize: '1.12rem', fontWeight: 800, margin: '2px 0 0' }}>
              {activeShipment
                ? `Đang định vị chuyến ${activeShipment.shipmentCode}: ${activeShipment.originName} → ${activeShipment.destinationName}`
                : 'Mạng Lưới 7 Cảng Biển & Khu Công Nghiệp Phía Nam (Chờ Lệnh Đặt Xe)'}
            </h3>
          </div>

          <button
            type="button"
            onClick={() => setActiveTab(activeShipment ? 'tracking' : 'booking')}
            className="lp-btn lp-btn--primary lp-btn--sm"
          >
            {activeShipment ? (
              <>
                <Navigation size={15} /> Mở Trạm Giám Sát 3D Chi Tiết
              </>
            ) : (
              <>
                <PlusCircle size={15} /> Đặt Thuê Xe Xanh Để Kích Hoạt GPS
              </>
            )}
          </button>
        </div>

        <MapView
          center={trackingVehiclePosition || [10.785, 106.765]}
          zoom={activeShipment ? 11 : 10}
          height="360px"
          defaultTile="google_hybrid"
          default3D={true}
          defaultPitch={36}
          overlayTitle={
            activeShipment
              ? `${activeShipment.shipmentCode} • ${activeShipment.licensePlate} (${activeShipment.speedKmh} km/h)`
              : 'Hệ thống 7 Cảng & KCN sẵn sàng phục vụ • Hiện có 0 chuyến đang thuê'
          }
        >
          <LogisticsHubMarkers />
          {trackingWaypoints.length > 0 && (
            <>
              <RoutePolyline
                positions={trackingWaypoints}
                color="#10b981"
                weight={5}
                showCorridorBuffer={true}
              />
              <OriginMarker position={trackingWaypoints[0]} label={trackingOriginLabel} />
              <DestinationMarker
                position={trackingWaypoints[trackingWaypoints.length - 1]}
                label={trackingDestLabel}
              />
              <VehicleMarker
                position={trackingVehiclePosition}
                vehicleCode={
                  trackingSource === 'shipment' && activeShipment
                    ? activeShipment.licensePlate
                    : '51C-ECO.99'
                }
                speedKmh={trackingSpeedKmh}
                status="ON_ROUTE"
                label={
                  trackingSource === 'shipment' && activeShipment
                    ? activeShipment.vehicleType
                    : 'Xe đầu kéo điện (EV)'
                }
              />
            </>
          )}
        </MapView>
      </div>
    </div>
  );
}
