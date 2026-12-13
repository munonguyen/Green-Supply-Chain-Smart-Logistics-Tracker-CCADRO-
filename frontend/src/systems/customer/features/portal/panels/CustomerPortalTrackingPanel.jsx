import React from 'react';
import {
  Activity,
  ArrowLeftRight,
  CheckCircle2,
  Clock,
  Cpu,
  Crosshair,
  Gauge,
  Leaf,
  Lock,
  PlusCircle,
  Radio,
  RefreshCw,
  RotateCcw,
  Thermometer
} from 'lucide-react';
import MapView from '../../../../../shared/map/MapView';
import RoutePolyline from '../../../../../shared/map/RoutePolyline';
import OriginMarker from '../../../../../shared/map/OriginMarker';
import DestinationMarker from '../../../../../shared/map/DestinationMarker';
import VehicleMarker from '../../../../../shared/map/VehicleMarker';
import { HUB_CORRIDOR_DIRECTORY } from '../../../../../services/logisticsReferenceData';

export default function CustomerPortalTrackingPanel({
  cardBg,
  userOwnShipments,
  subtleBg,
  setTrackingSource,
  trackingSource,
  liveOriginId,
  handleSelectRoute,
  liveDestId,
  isDark,
  handleSwapRoute,
  handleBookCurrentRoute,
  cardBorder,
  activeShipment,
  setSelectedCode,
  setLiveOriginId,
  setLiveDestId,
  trackingOriginLabel,
  trackingDestLabel,
  trackingVehiclePosition,
  trackingTraveledKm,
  trackingDistanceKm,
  trackingProgress,
  dbSyncState,
  setFollowVehicle,
  followVehicle,
  syncContainersFromDb,
  handleResetCurrentProgress,
  handleCompleteOrderEpod,
  trackingOriginNode,
  trackingDestNode,
  mapInstanceRef,
  trackingWaypoints,
  trackingSpeedKmh,
  trackingEtaMinutes,
  setSelectedESealModal,
  currentESealNumber,
  currentContainerCode,
  setSelectedIoTModal,
  currentSupplyAirTempC,
  currentReturnAirTempC,
  currentHumidityPct,
  currentShockG,
  trackingCheckpoints
}) {
  return (
    <div style={{ display: 'grid', gap: 20 }}>
      {/* TOP: Interactive Origin & Destination Controller */}
      <div
        style={{
          padding: '20px 24px',
          borderRadius: 20,
          background: cardBg,
          border: '1px solid rgba(16, 185, 129, 0.35)',
          boxShadow: '0 4px 20px rgba(0,0,0,0.12)'
        }}
      >
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            flexWrap: 'wrap',
            gap: 12,
            marginBottom: 16
          }}
        >
          <div>
            <div
              style={{
                fontSize: '0.72rem',
                fontWeight: 800,
                color: '#10b981',
                letterSpacing: '0.06em',
                textTransform: 'uppercase'
              }}
            >
              BỘ ĐIỀU KHIỂN ĐỊNH VỊ REAL-TIME DO NGƯỜI DÙNG QUYẾT ĐỊNH
            </div>
            <h2 style={{ fontSize: '1.24rem', fontWeight: 800, margin: '3px 0' }}>
              Tùy Chọn Điểm Bắt Đầu &amp; Điểm Tới Trên Bản Đồ Vệ Tinh 3D
            </h2>
            <p style={{ fontSize: '0.8rem', opacity: 0.8, margin: 0 }}>
              Xem tuyến và trạng thái vận chuyển hiện có trên máy chủ. Kết quả CO₂ TTW được báo cáo
              riêng từ nhiên liệu khai báo sau chuyến.
            </p>
          </div>

          {/* Mode switcher if user has booked shipments */}
          {userOwnShipments.length > 0 && (
            <div
              style={{
                display: 'inline-flex',
                background: subtleBg,
                padding: 3,
                borderRadius: 10,
                border: '1px solid rgba(148,163,184,0.2)'
              }}
            >
              <button
                type="button"
                onClick={() => setTrackingSource('interactive')}
                style={{
                  padding: '6px 12px',
                  borderRadius: 7,
                  border: 'none',
                  fontSize: '0.76rem',
                  fontWeight: 700,
                  cursor: 'pointer',
                  background: trackingSource === 'interactive' ? '#10b981' : 'transparent',
                  color: trackingSource === 'interactive' ? '#042f2e' : 'inherit'
                }}
              >
                ● Tuyến Tự Chọn ({HUB_CORRIDOR_DIRECTORY.length} Hubs)
              </button>
              <button
                type="button"
                onClick={() => setTrackingSource('shipment')}
                style={{
                  padding: '6px 12px',
                  borderRadius: 7,
                  border: 'none',
                  fontSize: '0.76rem',
                  fontWeight: 700,
                  cursor: 'pointer',
                  background: trackingSource === 'shipment' ? '#10b981' : 'transparent',
                  color: trackingSource === 'shipment' ? '#042f2e' : 'inherit'
                }}
              >
                📦 Vận Đơn Của Bạn ({userOwnShipments.length})
              </button>
            </div>
          )}
        </div>

        {/* Origin & Destination Dropdown Selectors */}
        <div
          style={{
            display: 'grid',
            gridTemplateColumns:
              'repeat(auto-fit, minmax(240px, 1fr)) auto repeat(auto-fit, minmax(240px, 1fr)) auto',
            gap: 12,
            alignItems: 'end'
          }}
        >
          {/* Origin */}
          <div>
            <label
              style={{
                display: 'block',
                fontSize: '0.76rem',
                fontWeight: 700,
                marginBottom: 6,
                color: '#10b981'
              }}
            >
              🚩 Điểm Bắt Đầu (Origin) *
            </label>
            <select
              value={liveOriginId}
              onChange={(e) => handleSelectRoute(e.target.value, liveDestId)}
              style={{
                width: '100%',
                padding: '10px 12px',
                borderRadius: 10,
                background: isDark ? '#0f172a' : '#f8fafc',
                border: '1px solid rgba(16, 185, 129, 0.4)',
                color: 'inherit',
                fontSize: '0.85rem',
                fontWeight: 600
              }}
            >
              {HUB_CORRIDOR_DIRECTORY.map((h) => (
                <option key={h.id} value={h.id}>
                  {h.label} — {h.area}
                </option>
              ))}
            </select>
          </div>

          {/* Swap Button */}
          <button
            type="button"
            onClick={handleSwapRoute}
            title="Đảo chiều hành trình (Swap Origin & Destination)"
            style={{
              height: 42,
              padding: '0 14px',
              borderRadius: 10,
              border: '1px solid rgba(16,185,129,0.35)',
              background: 'rgba(16,185,129,0.12)',
              color: '#10b981',
              cursor: 'pointer',
              display: 'inline-flex',
              alignItems: 'center',
              justifyContent: 'center'
            }}
          >
            <ArrowLeftRight size={16} />
          </button>

          {/* Destination */}
          <div>
            <label
              style={{
                display: 'block',
                fontSize: '0.76rem',
                fontWeight: 700,
                marginBottom: 6,
                color: '#38bdf8'
              }}
            >
              🏁 Điểm Tới (Destination) *
            </label>
            <select
              value={liveDestId}
              onChange={(e) => handleSelectRoute(liveOriginId, e.target.value)}
              style={{
                width: '100%',
                padding: '10px 12px',
                borderRadius: 10,
                background: isDark ? '#0f172a' : '#f8fafc',
                border: '1px solid rgba(56, 189, 248, 0.4)',
                color: 'inherit',
                fontSize: '0.85rem',
                fontWeight: 600
              }}
            >
              {HUB_CORRIDOR_DIRECTORY.map((h) => (
                <option key={h.id} value={h.id}>
                  {h.label} — {h.area}
                </option>
              ))}
            </select>
          </div>

          {/* Quick Book Button */}
          <button
            type="button"
            onClick={handleBookCurrentRoute}
            className="lp-btn lp-btn--primary"
            style={{
              height: 42,
              padding: '0 18px',
              whiteSpace: 'nowrap',
              display: 'inline-flex',
              alignItems: 'center',
              gap: 6
            }}
            title="Chuyển sang form đặt xe với điểm bắt đầu và điểm tới vừa chọn"
          >
            <PlusCircle size={16} /> Đặt Thuê Tuyến Này
          </button>
        </div>

        {/* Quick Corridor Selection Chips */}
        <div
          style={{
            display: 'flex',
            gap: 6,
            flexWrap: 'wrap',
            alignItems: 'center',
            marginTop: 14,
            paddingTop: 12,
            borderTop: '1px solid rgba(148,163,184,0.15)'
          }}
        >
          <span style={{ fontSize: '0.72rem', opacity: 0.75, fontWeight: 700 }}>
            Hành lang gợi ý:
          </span>
          {[
            { o: 'catlai', d: 'vsip', label: 'Cát Lái → VSIP 1 (28.9 km)' },
            { o: 'catlai', d: 'songthan', label: 'Cát Lái → Sóng Thần (18.6 km)' },
            { o: 'catlai', d: 'caimep', label: 'Cát Lái → Cái Mép (67.4 km)' },
            { o: 'tanbinh', d: 'vsip', label: 'Tân Bình → VSIP 1 (24.2 km)' },
            { o: 'hiepphuoc', d: 'nhontrach', label: 'Hiệp Phước → Nhơn Trạch (39.8 km)' },
            { o: 'caimep', d: 'vsip2', label: 'Cái Mép → VSIP 2 (82.1 km)' },
            { o: 'amata', d: 'catlai', label: 'Amata → Cát Lái (34.5 km)' },
            { o: 'longhau', d: 'vsip', label: 'Long Hậu → VSIP 1 (38.2 km)' }
          ].map((corr) => {
            const isActive = liveOriginId === corr.o && liveDestId === corr.d;
            return (
              <button
                key={`${corr.o}-${corr.d}`}
                type="button"
                onClick={() => handleSelectRoute(corr.o, corr.d)}
                style={{
                  fontSize: '0.72rem',
                  fontWeight: isActive ? 800 : 600,
                  padding: '4px 9px',
                  borderRadius: 8,
                  border: isActive ? '1.5px solid #10b981' : '1px solid rgba(148,163,184,0.25)',
                  background: isActive ? 'rgba(16,185,129,0.18)' : subtleBg,
                  color: isActive ? '#10b981' : 'inherit',
                  cursor: 'pointer',
                  transition: 'all 0.15s'
                }}
              >
                {corr.label}
              </button>
            );
          })}
        </div>
      </div>

      {/* MAIN CONTENT: Shipment Selector (if any) + 3D Map & Telemetry Inspector */}
      <div
        className={
          trackingSource === 'shipment' && userOwnShipments.length > 0
            ? 'split-map-grid'
            : undefined
        }
        style={{
          display: 'grid',
          gap: 20,
          alignItems: 'start'
        }}
      >
        {/* Left Column: Shipment List (only when tracking user shipments) */}
        {trackingSource === 'shipment' && userOwnShipments.length > 0 && (
          <div
            style={{
              padding: 18,
              borderRadius: 20,
              background: cardBg,
              border: cardBorder
            }}
          >
            <div style={{ marginBottom: 14 }}>
              <div
                style={{
                  fontSize: '0.74rem',
                  fontWeight: 800,
                  color: '#10b981',
                  textTransform: 'uppercase'
                }}
              >
                Vận Đơn Thực Tế Của Bạn ({userOwnShipments.length})
              </div>
              <div style={{ fontSize: '0.78rem', opacity: 0.75 }}>
                Chọn vận đơn để khóa camera 3D theo xe trên bản đồ Google Maps
              </div>
            </div>

            <div style={{ display: 'grid', gap: 10 }}>
              {userOwnShipments.map((s) => {
                const isSelected = activeShipment?.shipmentCode === s.shipmentCode;
                return (
                  <div
                    key={s.shipmentCode}
                    onClick={() => {
                      setSelectedCode(s.shipmentCode);
                      if (s.originId && s.destinationId) {
                        setLiveOriginId(s.originId);
                        setLiveDestId(s.destinationId);
                      }
                    }}
                    style={{
                      padding: 13,
                      borderRadius: 14,
                      background: isSelected ? 'rgba(16, 185, 129, 0.14)' : subtleBg,
                      border: isSelected
                        ? '1.5px solid #10b981'
                        : '1px solid rgba(148, 163, 184, 0.2)',
                      cursor: 'pointer',
                      transition: 'all 0.18s'
                    }}
                  >
                    <div
                      style={{
                        display: 'flex',
                        justifySelf: 'space-between',
                        justifyContent: 'space-between',
                        alignItems: 'center',
                        marginBottom: 6
                      }}
                    >
                      <code
                        style={{
                          fontSize: '0.82rem',
                          fontWeight: 800,
                          color: isSelected ? '#10b981' : 'inherit'
                        }}
                      >
                        {s.shipmentCode}
                      </code>
                      <span
                        style={{
                          fontSize: '0.7rem',
                          fontWeight: 700,
                          padding: '2px 8px',
                          borderRadius: 999,
                          background:
                            s.status === 'IN_TRANSIT'
                              ? 'rgba(16, 185, 129, 0.18)'
                              : 'rgba(56, 189, 248, 0.18)',
                          color: s.status === 'IN_TRANSIT' ? '#10b981' : '#38bdf8'
                        }}
                      >
                        {s.status === 'IN_TRANSIT' ? '● Đang di chuyển' : '✓ Đã hoàn tất'}
                      </span>
                    </div>

                    <div style={{ fontSize: '0.84rem', fontWeight: 700, marginBottom: 6 }}>
                      {s.originName} → {s.destinationName}
                    </div>

                    <div
                      style={{
                        height: 6,
                        borderRadius: 999,
                        background: 'rgba(148,163,184,0.2)',
                        overflow: 'hidden',
                        marginBottom: 6
                      }}
                    >
                      <div
                        style={{
                          width: `${s.progress}%`,
                          height: '100%',
                          background: 'linear-gradient(90deg, #10b981, #38bdf8)'
                        }}
                      />
                    </div>

                    <div
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        fontSize: '0.74rem',
                        opacity: 0.78
                      }}
                    >
                      <span>
                        {s.vehicleType} • <strong>{s.licensePlate}</strong>
                      </span>
                      <span>
                        {s.speedKmh ? `${s.speedKmh} km/h • ` : ''}Tiến độ:{' '}
                        {Number(s.progress || 0).toFixed(1)}%
                      </span>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {/* Right Column: 3D Map, Telemetry Gauges & Checkpoints */}
        <div
          style={{
            padding: 22,
            borderRadius: 20,
            background: cardBg,
            border: '1px solid rgba(16, 185, 129, 0.32)'
          }}
        >
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'flex-start',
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
                BẢN ĐỒ VỆ TINH 3D GOOGLE HYBRID •{' '}
                {trackingSource === 'shipment' && activeShipment
                  ? activeShipment.shipmentCode
                  : 'GIÁM SÁT TUYẾN THEO YÊU CẦU'}
              </span>
              <h3 style={{ fontSize: '1.18rem', fontWeight: 800, margin: '3px 0' }}>
                {trackingOriginLabel} → {trackingDestLabel}
              </h3>
              <div style={{ fontSize: '0.8rem', opacity: 0.85, marginTop: 4 }}>
                Tọa độ xe thực tế:{' '}
                <code style={{ color: '#10b981', fontWeight: 700 }}>
                  {trackingVehiclePosition[0].toFixed(4)}°N, {trackingVehiclePosition[1].toFixed(4)}
                  °E
                </code>
                <span style={{ margin: '0 8px', opacity: 0.5 }}>•</span>
                <span>
                  Đã đi: <strong style={{ color: '#38bdf8' }}>{trackingTraveledKm} km</strong> /{' '}
                  {trackingDistanceKm} km ({trackingProgress.toFixed(1)}%)
                </span>
                <span style={{ margin: '0 8px', opacity: 0.5 }}>•</span>
                <span style={{ color: '#10b981', fontWeight: 600 }}>
                  Bám sát tim đường cao tốc (Độ lệch buffer &lt; 50m)
                </span>
              </div>
            </div>

            <div
              style={{
                display: 'flex',
                gap: 8,
                flexWrap: 'wrap',
                alignItems: 'center'
              }}
            >
              {/* Simulation Speed Multipliers */}
              <div
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  background: 'rgba(15,23,42,0.6)',
                  borderRadius: 9,
                  padding: '2px 4px',
                  border: '1px solid rgba(148,163,184,0.25)',
                  gap: 2
                }}
              >
                <span
                  style={{
                    fontSize: '0.72rem',
                    padding: '2px 8px',
                    fontWeight: 700,
                    color: dbSyncState === 'LIVE_DB' ? '#10b981' : '#f59e0b'
                  }}
                >
                  {dbSyncState === 'LIVE_DB'
                    ? '● Dữ liệu Thực SSE / DB'
                    : '○ Chờ tín hiệu GPS từ Thiết bị/BE'}
                </span>
              </div>

              <button
                type="button"
                onClick={() => setFollowVehicle((v) => !v)}
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 5,
                  padding: '7px 11px',
                  borderRadius: 9,
                  border: followVehicle ? '1px solid #38bdf8' : '1px solid rgba(148,163,184,0.3)',
                  background: followVehicle ? 'rgba(56,189,248,0.16)' : 'transparent',
                  color: followVehicle ? '#38bdf8' : 'inherit',
                  fontSize: '0.75rem',
                  fontWeight: 700,
                  cursor: 'pointer'
                }}
              >
                <Crosshair size={13} />
                {followVehicle ? 'Đang Khóa Camera' : 'Khóa Camera Xe'}
              </button>

              <button
                type="button"
                onClick={syncContainersFromDb}
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 5,
                  padding: '7px 11px',
                  borderRadius: 9,
                  border: '1px solid rgba(16,185,129,0.35)',
                  background: 'rgba(16,185,129,0.12)',
                  color: '#10b981',
                  fontSize: '0.75rem',
                  fontWeight: 700,
                  cursor: 'pointer'
                }}
              >
                <RefreshCw size={13} />
                Làm mới GPS Thực (DB)
              </button>

              <button
                type="button"
                onClick={handleResetCurrentProgress}
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 5,
                  padding: '7px 11px',
                  borderRadius: 9,
                  border: '1px solid rgba(148,163,184,0.3)',
                  background: 'rgba(148,163,184,0.1)',
                  color: 'inherit',
                  fontSize: '0.75rem',
                  fontWeight: 700,
                  cursor: 'pointer'
                }}
                title="Đặt lại vị trí xe về điểm xuất phát (0%)"
              >
                <RotateCcw size={13} /> Đặt lại 0%
              </button>

              {trackingSource === 'shipment' &&
                activeShipment &&
                activeShipment.status === 'IN_TRANSIT' && (
                  <button
                    type="button"
                    onClick={() => handleCompleteOrderEpod(activeShipment.shipmentCode)}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 5,
                      padding: '7px 12px',
                      borderRadius: 9,
                      border: '1px solid #10b981',
                      background: 'linear-gradient(135deg, #10b981, #059669)',
                      color: '#042f2e',
                      fontSize: '0.75rem',
                      fontWeight: 800,
                      cursor: 'pointer'
                    }}
                  >
                    <CheckCircle2 size={13} /> Xác Nhận Nhận Hàng
                  </button>
                )}
            </div>
          </div>

          {/* Leaflet 3D Map View */}
          <div style={{ marginBottom: 16 }}>
            <MapView
              center={trackingVehiclePosition}
              zoom={11}
              height="400px"
              defaultTile="google_hybrid"
              default3D={true}
              defaultPitch={38}
              overlayTitle={`${trackingOriginNode.label} → ${trackingDestNode.label} (${trackingDistanceKm} km)`}
              onMapReady={(m) => {
                mapInstanceRef.current = m;
              }}
            >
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
                    : 'Xe đầu kéo điện (EV) • Hàng chuỗi lạnh'
                }
              />
            </MapView>
          </div>

          {/* 5 Telemetry Gauges */}
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fit, minmax(130px, 1fr))',
              gap: 12,
              marginBottom: 16
            }}
          >
            <div
              style={{
                padding: 12,
                borderRadius: 12,
                background: subtleBg,
                border: '1px solid rgba(148,163,184,0.16)'
              }}
            >
              <div style={{ fontSize: '0.72rem', opacity: 0.75 }}>
                <Gauge size={13} color="#38bdf8" /> Vận tốc GPS
              </div>
              <strong style={{ fontSize: '1.15rem' }}>{trackingSpeedKmh} km/h</strong>
            </div>

            <div
              style={{
                padding: 12,
                borderRadius: 12,
                background: subtleBg,
                border: '1px solid rgba(148,163,184,0.16)'
              }}
            >
              <div style={{ fontSize: '0.72rem', opacity: 0.75 }}>
                <Activity size={13} color="#10b981" /> Tiến độ &amp; Đã đi
              </div>
              <strong style={{ fontSize: '1.05rem', color: '#10b981' }}>
                {trackingProgress.toFixed(1)}%
              </strong>
              <div style={{ fontSize: '0.68rem', opacity: 0.75, marginTop: 2 }}>
                {trackingTraveledKm} / {trackingDistanceKm} km
              </div>
            </div>

            <div
              style={{
                padding: 12,
                borderRadius: 12,
                background: subtleBg,
                border: '1px solid rgba(148,163,184,0.16)'
              }}
            >
              <div style={{ fontSize: '0.72rem', opacity: 0.75 }}>
                <Clock size={13} color="#f59e0b" /> Dự kiến đến (ETA)
              </div>
              <strong style={{ fontSize: '1.15rem' }}>
                {trackingEtaMinutes > 0 ? `${trackingEtaMinutes} phút` : 'Đã đến đích'}
              </strong>
            </div>

            <div
              style={{
                padding: 12,
                borderRadius: 12,
                background: subtleBg,
                border: '1px solid rgba(148,163,184,0.16)'
              }}
            >
              <div style={{ fontSize: '0.72rem', opacity: 0.75 }}>
                <Thermometer size={13} color="#34d399" /> Nhiệt độ thùng
              </div>
              <strong style={{ fontSize: '1.15rem' }}>
                {trackingSource === 'shipment' && activeShipment
                  ? `${activeShipment.temperatureC}°C`
                  : '-18.2°C'}
              </strong>
            </div>

            <div
              style={{
                padding: 12,
                borderRadius: 12,
                background: subtleBg,
                border: '1px solid rgba(16,185,129,0.3)'
              }}
            >
              <div style={{ fontSize: '0.72rem', color: '#10b981', fontWeight: 700 }}>
                <Leaf size={13} /> CO2e Tiết kiệm
              </div>
              <strong style={{ fontSize: '1.15rem', color: '#10b981' }}>
                {trackingSource === 'shipment' && activeShipment
                  ? `-${activeShipment.co2SavedKg} kg`
                  : `-${Math.round(trackingDistanceKm * 16 * 0.043)} kg`}
              </strong>
            </div>
          </div>

          {/* Smart Container IoT Telematics & E-Seal Monitoring Card */}
          <div
            style={{
              padding: 16,
              borderRadius: 14,
              background: subtleBg,
              border: '1px solid rgba(56, 189, 248, 0.28)',
              marginBottom: 16
            }}
          >
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: 8,
                marginBottom: 12
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <div
                  style={{
                    width: 28,
                    height: 28,
                    borderRadius: 8,
                    background: 'rgba(56, 189, 248, 0.18)',
                    color: '#38bdf8',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center'
                  }}
                >
                  <Radio size={16} />
                </div>
                <div>
                  <div style={{ fontSize: '0.84rem', fontWeight: 800 }}>
                    HỘP ĐEN IOT CONTAINER &amp; KHÓA SEAL ĐIỆN TỬ HẢI QUAN
                  </div>
                  <div style={{ fontSize: '0.7rem', opacity: 0.75 }}>
                    Hệ thống thiết bị viễn thông độc lập gắn trực tiếp trên vỏ container (Solar +
                    Pin 7 năm)
                  </div>
                </div>
              </div>

              <div style={{ display: 'flex', gap: 6 }}>
                <button
                  type="button"
                  onClick={() =>
                    setSelectedESealModal({
                      eSealNumber: currentESealNumber,
                      containerCode: currentContainerCode,
                      status: 'LOCKED_SECURE',
                      integrityPct: 100,
                      batteryPct: 98,
                      voltageV: 3.62,
                      isoStandard: 'ISO 17712 High Security Seal',
                      lastPing: new Date().toLocaleTimeString('vi-VN'),
                      geofenceCorridor: `${trackingOriginLabel} ↔ ${trackingDestLabel}`
                    })
                  }
                  style={{
                    padding: '5px 10px',
                    borderRadius: 8,
                    border: '1px solid rgba(16, 185, 129, 0.4)',
                    background: 'rgba(16, 185, 129, 0.12)',
                    color: '#10b981',
                    fontSize: '0.72rem',
                    fontWeight: 700,
                    cursor: 'pointer',
                    display: 'flex',
                    alignItems: 'center',
                    gap: 4
                  }}
                >
                  <Lock size={12} /> Chứng Thư Seal Hải Quan
                </button>
                <button
                  type="button"
                  onClick={() =>
                    setSelectedIoTModal({
                      containerCode: currentContainerCode,
                      eSealNumber: currentESealNumber,
                      hardwareModel: 'Carrier DataCOLD 600 / Nexxiot Globehopper Edge 3',
                      solarPowerWatts: 42,
                      batteryLife: 'Pin Li-SOCl2 19Ah (tuổi thọ 7 năm)',
                      connectivity: '4G LTE-M / NB-IoT / Vệ tinh LEO Direct',
                      supplyAirTemp: currentSupplyAirTempC,
                      returnAirTemp: currentReturnAirTempC,
                      humidity: currentHumidityPct,
                      shockG: currentShockG,
                      doorStatus: 'Đóng kín (Optical Door Breach OK)'
                    })
                  }
                  style={{
                    padding: '5px 10px',
                    borderRadius: 8,
                    border: '1px solid rgba(56, 189, 248, 0.4)',
                    background: 'rgba(56, 189, 248, 0.12)',
                    color: '#38bdf8',
                    fontSize: '0.72rem',
                    fontWeight: 700,
                    cursor: 'pointer',
                    display: 'flex',
                    alignItems: 'center',
                    gap: 4
                  }}
                >
                  <Cpu size={12} /> Thông Số Hộp Đen
                </button>
              </div>
            </div>

            <div
              style={{
                display: 'grid',
                gridTemplateColumns: 'repeat(auto-fit, minmax(170px, 1fr))',
                gap: 10
              }}
            >
              <div
                style={{
                  padding: 10,
                  borderRadius: 10,
                  background: isDark ? 'rgba(15, 23, 42, 0.6)' : '#ffffff',
                  border: '1px solid rgba(148, 163, 184, 0.2)'
                }}
              >
                <div style={{ fontSize: '0.68rem', opacity: 0.72, textTransform: 'uppercase' }}>
                  Mã Container ISO 6346
                </div>
                <div
                  style={{ fontSize: '0.92rem', fontWeight: 800, color: '#38bdf8', marginTop: 2 }}
                >
                  {currentContainerCode}
                </div>
                <div style={{ fontSize: '0.66rem', opacity: 0.7, marginTop: 2 }}>
                  Loại: 40ft High Cube Reefer (45R1)
                </div>
              </div>

              <div
                style={{
                  padding: 10,
                  borderRadius: 10,
                  background: isDark ? 'rgba(15, 23, 42, 0.6)' : '#ffffff',
                  border: '1px solid rgba(16, 185, 129, 0.3)'
                }}
              >
                <div style={{ fontSize: '0.68rem', opacity: 0.72, textTransform: 'uppercase' }}>
                  Khóa Seal Hải Quan ISO 17712
                </div>
                <div
                  style={{ fontSize: '0.92rem', fontWeight: 800, color: '#10b981', marginTop: 2 }}
                >
                  {currentESealNumber}
                </div>
                <div
                  style={{ fontSize: '0.66rem', color: '#10b981', marginTop: 2, fontWeight: 700 }}
                >
                  ● ĐANG KHÓA AN TOÀN (TAMPER-FREE)
                </div>
              </div>

              <div
                style={{
                  padding: 10,
                  borderRadius: 10,
                  background: isDark ? 'rgba(15, 23, 42, 0.6)' : '#ffffff',
                  border: '1px solid rgba(148, 163, 184, 0.2)'
                }}
              >
                <div style={{ fontSize: '0.68rem', opacity: 0.72, textTransform: 'uppercase' }}>
                  Gia Tốc Kế 3 Trục (Chấn Động)
                </div>
                <div style={{ fontSize: '0.92rem', fontWeight: 800, marginTop: 2 }}>
                  {currentShockG} G{' '}
                  <span style={{ fontSize: '0.7rem', color: '#10b981' }}>(&lt; 1.0G Chuẩn)</span>
                </div>
                <div style={{ fontSize: '0.66rem', opacity: 0.7, marginTop: 2 }}>
                  Triệt tiêu dằn xóc, hàng hóa êm ái
                </div>
              </div>

              <div
                style={{
                  padding: 10,
                  borderRadius: 10,
                  background: isDark ? 'rgba(15, 23, 42, 0.6)' : '#ffffff',
                  border: '1px solid rgba(148, 163, 184, 0.2)'
                }}
              >
                <div style={{ fontSize: '0.68rem', opacity: 0.72, textTransform: 'uppercase' }}>
                  Chuỗi Lạnh: Gió Cấp / Gió Hồi
                </div>
                <div
                  style={{ fontSize: '0.92rem', fontWeight: 800, color: '#38bdf8', marginTop: 2 }}
                >
                  {currentSupplyAirTempC}°C / {currentReturnAirTempC}°C
                </div>
                <div style={{ fontSize: '0.66rem', opacity: 0.7, marginTop: 2 }}>
                  Độ ẩm khoang hàng: {currentHumidityPct}% RH
                </div>
              </div>
            </div>
          </div>

          {/* Corridor Highway Checkpoints Log */}
          <div
            style={{
              padding: 14,
              borderRadius: 14,
              background: subtleBg,
              border: '1px solid rgba(148,163,184,0.18)'
            }}
          >
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                marginBottom: 10
              }}
            >
              <div style={{ fontSize: '0.75rem', fontWeight: 800, color: '#10b981' }}>
                ● NHẬT KÝ ĐIỂM CHỐT KIỂM SOÁT HÀNH LANG (CHECKPOINTS)
              </div>
              <div style={{ fontSize: '0.7rem', opacity: 0.75 }}>
                Ngưỡng an toàn buffer 50m (Vàng) / 200m (Đỏ)
              </div>
            </div>

            <div style={{ display: 'grid', gap: 6 }}>
              {trackingCheckpoints.map((cp) => (
                <div
                  key={cp.step}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    padding: '8px 10px',
                    borderRadius: 8,
                    background:
                      cp.state === 'CURRENT'
                        ? 'rgba(16, 185, 129, 0.16)'
                        : 'rgba(255,255,255,0.03)',
                    border:
                      cp.state === 'CURRENT'
                        ? '1px solid rgba(16, 185, 129, 0.4)'
                        : '1px solid transparent',
                    fontSize: '0.76rem'
                  }}
                >
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                    <span
                      style={{
                        width: 18,
                        height: 18,
                        borderRadius: 999,
                        background:
                          cp.state === 'PASSED'
                            ? '#10b981'
                            : cp.state === 'CURRENT'
                              ? '#38bdf8'
                              : 'rgba(148,163,184,0.3)',
                        color: '#042f2e',
                        fontSize: '0.65rem',
                        fontWeight: 800,
                        display: 'inline-flex',
                        alignItems: 'center',
                        justifyContent: 'center'
                      }}
                    >
                      {cp.step}
                    </span>
                    <div>
                      <strong>{cp.name}</strong>
                      <div style={{ fontSize: '0.68rem', opacity: 0.72 }}>
                        {cp.road} ({cp.kmAtPoint} km)
                      </div>
                    </div>
                  </div>

                  <div>
                    {cp.state === 'PASSED' && (
                      <span style={{ color: '#10b981', fontWeight: 700 }}>
                        ✓ Đã qua ({cp.deviationMeters}m)
                      </span>
                    )}
                    {cp.state === 'CURRENT' && (
                      <span style={{ color: '#38bdf8', fontWeight: 800 }}>
                        ● Đang tiếp cận ({cp.deviationMeters}m)
                      </span>
                    )}
                    {cp.state === 'UPCOMING' && <span style={{ opacity: 0.55 }}>Chờ qua trạm</span>}
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
