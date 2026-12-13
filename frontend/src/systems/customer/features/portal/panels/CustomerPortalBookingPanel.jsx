import React from 'react';
import { ArrowLeftRight, ArrowRight, Check, CheckCircle2 } from 'lucide-react';
import { PAYMENT_METHODS } from '../../../../../utils/paymentSync';
import MapView from '../../../../../shared/map/MapView';
import RoutePolyline from '../../../../../shared/map/RoutePolyline';
import OriginMarker from '../../../../../shared/map/OriginMarker';
import DestinationMarker from '../../../../../shared/map/DestinationMarker';
import { POWERTRAINS } from '../../../../public/shared/landingContent';
import {
  HUB_CORRIDOR_DIRECTORY,
  SMART_CONTAINER_CATALOG,
  PARETO_ROUTING_MODES
} from '../../../../../services/logisticsReferenceData';

export default function CustomerPortalBookingPanel({
  cardBg,
  cardBorder,
  handleCreateShipment,
  bookingForm,
  setBookingForm,
  isDark,
  subtleBg,
  serverLists,
  bookingBusy,
  bookingQuote
}) {
  return (
    <div
      style={{
        display: 'grid',
        gridTemplateColumns: 'repeat(auto-fit, minmax(min(100%, 300px), 1fr))',
        gap: 24,
        alignItems: 'start'
      }}
    >
      <div
        style={{
          padding: 26,
          borderRadius: 20,
          background: cardBg,
          border: cardBorder
        }}
      >
        <div style={{ marginBottom: 18 }}>
          <div
            style={{
              fontSize: '0.72rem',
              fontWeight: 800,
              color: '#10b981',
              textTransform: 'uppercase',
              letterSpacing: '0.05em'
            }}
          >
            ĐIỀU PHỐI VẬN TẢI • TỐI ƯU LỘ TRÌNH ĐA MỤC TIÊU
          </div>
          <h2 style={{ fontSize: '1.24rem', fontWeight: 800, margin: '2px 0 6px' }}>
            Đặt Thuê Xe Vận Chuyển Xanh &amp; Khởi Tạo Vận Đơn Real-Time
          </h2>
          <p style={{ fontSize: '0.82rem', opacity: 0.78, margin: 0 }}>
            Lưu yêu cầu vận chuyển để Điều hành xác nhận tuyến, xe và tài xế. Theo dõi trạng thái từ
            máy chủ; CO₂ có sau khi kết thúc chuyến và khai nhiên liệu.
          </p>
        </div>

        <form onSubmit={handleCreateShipment}>
          {/* Origin & Destination */}
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: '1fr auto 1fr',
              gap: 10,
              alignItems: 'end',
              marginBottom: 14
            }}
          >
            <div>
              <label
                style={{
                  display: 'block',
                  fontSize: '0.78rem',
                  fontWeight: 700,
                  marginBottom: 6
                }}
              >
                Điểm lấy hàng (Origin) *
              </label>
              <select
                value={bookingForm.originId}
                onChange={(e) => setBookingForm((prev) => ({ ...prev, originId: e.target.value }))}
                style={{
                  width: '100%',
                  padding: '10px 12px',
                  borderRadius: 10,
                  background: isDark ? '#0f172a' : '#f8fafc',
                  border: '1px solid rgba(148, 163, 184, 0.3)',
                  color: 'inherit',
                  fontSize: '0.85rem'
                }}
              >
                {HUB_CORRIDOR_DIRECTORY.map((n) => (
                  <option key={n.id} value={n.id}>
                    {n.label} ({n.area})
                  </option>
                ))}
              </select>
            </div>

            <button
              type="button"
              title="Đổi chiều hành trình"
              onClick={() =>
                setBookingForm((prev) => ({
                  ...prev,
                  originId: prev.destinationId,
                  destinationId: prev.originId
                }))
              }
              style={{
                height: 40,
                padding: '0 10px',
                borderRadius: 10,
                border: '1px solid rgba(16,185,129,0.35)',
                background: 'rgba(16,185,129,0.12)',
                color: '#10b981',
                cursor: 'pointer'
              }}
            >
              <ArrowLeftRight size={15} />
            </button>

            <div>
              <label
                style={{
                  display: 'block',
                  fontSize: '0.78rem',
                  fontWeight: 700,
                  marginBottom: 6
                }}
              >
                Điểm giao hàng (Destination) *
              </label>
              <select
                value={bookingForm.destinationId}
                onChange={(e) =>
                  setBookingForm((prev) => ({ ...prev, destinationId: e.target.value }))
                }
                style={{
                  width: '100%',
                  padding: '10px 12px',
                  borderRadius: 10,
                  background: isDark ? '#0f172a' : '#f8fafc',
                  border: '1px solid rgba(148, 163, 184, 0.3)',
                  color: 'inherit',
                  fontSize: '0.85rem'
                }}
              >
                {HUB_CORRIDOR_DIRECTORY.map((n) => (
                  <option key={n.id} value={n.id}>
                    {n.label} ({n.area})
                  </option>
                ))}
              </select>
            </div>
          </div>

          {/* Quick Preset Corridor Chips in Booking */}
          <div
            style={{
              display: 'flex',
              gap: 6,
              flexWrap: 'wrap',
              marginBottom: 14,
              alignItems: 'center'
            }}
          >
            <span style={{ fontSize: '0.7rem', opacity: 0.75, fontWeight: 700 }}>
              Chọn tuyến nhanh:
            </span>
            {[
              { o: 'catlai', d: 'vsip', label: 'Cát Lái → VSIP 1 (28.9 km)' },
              { o: 'catlai', d: 'songthan', label: 'Cát Lái → Sóng Thần (18.6 km)' },
              { o: 'catlai', d: 'caimep', label: 'Cát Lái → Cái Mép (67.4 km)' },
              { o: 'tanbinh', d: 'vsip', label: 'Tân Bình → VSIP 1 (24.2 km)' },
              { o: 'hiepphuoc', d: 'nhontrach', label: 'Hiệp Phước → Nhơn Trạch (39.8 km)' },
              { o: 'caimep', d: 'vsip2', label: 'Cái Mép → VSIP 2 (82.1 km)' }
            ].map((corr) => {
              const isActive =
                bookingForm.originId === corr.o && bookingForm.destinationId === corr.d;
              return (
                <button
                  key={`bk-${corr.o}-${corr.d}`}
                  type="button"
                  onClick={() =>
                    setBookingForm((prev) => ({
                      ...prev,
                      originId: corr.o,
                      destinationId: corr.d
                    }))
                  }
                  style={{
                    fontSize: '0.72rem',
                    fontWeight: isActive ? 800 : 600,
                    padding: '3px 8px',
                    borderRadius: 7,
                    border: isActive ? '1.5px solid #10b981' : '1px solid rgba(148,163,184,0.25)',
                    background: isActive ? 'rgba(16,185,129,0.18)' : subtleBg,
                    color: isActive ? '#10b981' : 'inherit',
                    cursor: 'pointer'
                  }}
                >
                  {corr.label}
                </button>
              );
            })}
          </div>

          {/* Pareto Optimization Mode Selection */}
          {!serverLists && (
            <div style={{ marginBottom: 14 }}>
              <label
                style={{
                  display: 'block',
                  fontSize: '0.78rem',
                  fontWeight: 700,
                  marginBottom: 6
                }}
              >
                Chiến Lược Tối Ưu Tuyến Đa Mục Tiêu (Chi phí & Phát thải)
              </label>
              <div style={{ display: 'grid', gap: 6 }}>
                {PARETO_ROUTING_MODES.map((mode) => {
                  const active = bookingForm.paretoModeId === mode.id;
                  return (
                    <div
                      key={mode.id}
                      onClick={() => setBookingForm((prev) => ({ ...prev, paretoModeId: mode.id }))}
                      style={{
                        padding: '9px 12px',
                        borderRadius: 10,
                        background: active
                          ? 'rgba(16, 185, 129, 0.12)'
                          : isDark
                            ? 'rgba(15, 23, 42, 0.4)'
                            : '#f8fafc',
                        border: active
                          ? '1.5px solid #10b981'
                          : '1px solid rgba(148, 163, 184, 0.2)',
                        cursor: 'pointer',
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'center'
                      }}
                    >
                      <div>
                        <div
                          style={{
                            fontWeight: 800,
                            fontSize: '0.82rem',
                            color: active ? '#10b981' : 'inherit'
                          }}
                        >
                          {mode.label}
                        </div>
                        <div style={{ fontSize: '0.71rem', opacity: 0.72 }}>
                          {mode.weightsLabel}
                        </div>
                      </div>
                      {active && <Check size={16} color="#10b981" />}
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          {/* Smart Container Hardware & Telematics Selection */}
          <div style={{ marginBottom: 14 }}>
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                marginBottom: 6
              }}
            >
              <label style={{ fontSize: '0.78rem', fontWeight: 700 }}>
                Loại container yêu cầu (chờ Điều hành xác nhận)
              </label>
              <span style={{ fontSize: '0.68rem', color: '#10b981', fontWeight: 700 }}>
                ● Chuẩn ISO 6346 &amp; Hải Quan
              </span>
            </div>

            <div style={{ display: 'grid', gap: 8 }}>
              {SMART_CONTAINER_CATALOG.map((cont) => {
                const isSelected = bookingForm.containerTypeId === cont.typeId;
                return (
                  <div
                    key={cont.typeId}
                    onClick={() =>
                      setBookingForm((prev) => ({
                        ...prev,
                        containerTypeId: cont.typeId,
                        cargoType:
                          cont.typeId === '40_REEFER'
                            ? 'Chuỗi lạnh tiêu chuẩn (-18°C)'
                            : 'Linh kiện điện tử giá trị cao'
                      }))
                    }
                    style={{
                      padding: '10px 12px',
                      borderRadius: 10,
                      background: isSelected
                        ? 'rgba(56, 189, 248, 0.12)'
                        : isDark
                          ? 'rgba(15, 23, 42, 0.4)'
                          : '#f8fafc',
                      border: isSelected
                        ? '1.5px solid #38bdf8'
                        : '1px solid rgba(148, 163, 184, 0.2)',
                      cursor: 'pointer',
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      gap: 8
                    }}
                  >
                    <div style={{ flex: 1 }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                        <span
                          style={{
                            fontSize: '0.7rem',
                            fontWeight: 800,
                            padding: '2px 6px',
                            borderRadius: 6,
                            background: isSelected ? '#38bdf8' : 'rgba(148,163,184,0.2)',
                            color: isSelected ? '#0f172a' : 'inherit'
                          }}
                        >
                          {cont.isoType}
                        </span>
                        <strong
                          style={{
                            fontSize: '0.82rem',
                            color: isSelected ? '#38bdf8' : 'inherit'
                          }}
                        >
                          {cont.label}
                        </strong>
                      </div>
                      <div style={{ fontSize: '0.7rem', opacity: 0.75, marginTop: 3 }}>
                        Hộp đen: <strong>{cont.telematicsUnit}</strong> • Tải max:{' '}
                        {(cont.maxPayloadKg / 1000).toFixed(1)} tấn • Thể tích:{' '}
                        {cont.cubicCapacityM3} m³
                      </div>
                    </div>
                    {isSelected && <Check size={16} color="#38bdf8" />}
                  </div>
                );
              })}
            </div>

            {/* Hardware IoT & E-Seal Add-ons */}
            {!serverLists && (
              <div
                style={{
                  marginTop: 10,
                  padding: 10,
                  borderRadius: 10,
                  background: subtleBg,
                  border: '1px solid rgba(148, 163, 184, 0.18)',
                  display: 'grid',
                  gap: 8
                }}
              >
                <label
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: 8,
                    fontSize: '0.74rem',
                    cursor: 'pointer'
                  }}
                >
                  <input
                    type="checkbox"
                    checked={bookingForm.requireESeal}
                    onChange={(e) =>
                      setBookingForm((prev) => ({ ...prev, requireESeal: e.target.checked }))
                    }
                    style={{ accentColor: '#10b981' }}
                  />
                  <span>
                    <strong>Khóa Seal Chốt Điện Tử GPS Hải Quan ISO 17712</strong> (Cảnh báo mở trái
                    phép qua viễn thông M2M)
                  </span>
                </label>

                <label
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: 8,
                    fontSize: '0.74rem',
                    cursor: 'pointer'
                  }}
                >
                  <input
                    type="checkbox"
                    checked={bookingForm.requireShockSensor}
                    onChange={(e) =>
                      setBookingForm((prev) => ({ ...prev, requireShockSensor: e.target.checked }))
                    }
                    style={{ accentColor: '#10b981' }}
                  />
                  <span>
                    <strong>Gia tốc kế 3 trục đo chấn động G-Force</strong> (Cảnh báo rung lắc, dằn
                    xóc quá ngưỡng 1.0G)
                  </span>
                </label>

                {bookingForm.containerTypeId === '40_REEFER' && (
                  <label
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: 8,
                      fontSize: '0.74rem',
                      cursor: 'pointer'
                    }}
                  >
                    <input
                      type="checkbox"
                      checked={bookingForm.requireReeferTelematics}
                      onChange={(e) =>
                        setBookingForm((prev) => ({
                          ...prev,
                          requireReeferTelematics: e.target.checked
                        }))
                      }
                      style={{ accentColor: '#38bdf8' }}
                    />
                    <span>
                      <strong>Cổng viễn thông máy lạnh Carrier DataCOLD / Thermo King</strong> (Đồng
                      bộ nhiệt độ gió cấp &amp; gió hồi)
                    </span>
                  </label>
                )}
              </div>
            )}
          </div>

          {/* Cargo & Weight */}
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: '1fr 1fr',
              gap: 14,
              marginBottom: 14
            }}
          >
            <div>
              <label
                style={{
                  display: 'block',
                  fontSize: '0.78rem',
                  fontWeight: 700,
                  marginBottom: 6
                }}
              >
                Nhóm hàng hóa vận chuyển
              </label>
              <select
                value={bookingForm.cargoType}
                onChange={(e) => setBookingForm((prev) => ({ ...prev, cargoType: e.target.value }))}
                style={{
                  width: '100%',
                  padding: '10px 12px',
                  borderRadius: 10,
                  background: isDark ? '#0f172a' : '#f8fafc',
                  border: '1px solid rgba(148, 163, 184, 0.3)',
                  color: 'inherit',
                  fontSize: '0.85rem'
                }}
              >
                <option>Chuỗi lạnh tiêu chuẩn (-18°C)</option>
                <option>Linh kiện điện tử giá trị cao</option>
                <option>Hàng tiêu dùng nhanh (FMCG)</option>
                <option>Container xuất nhập khẩu tiêu chuẩn</option>
              </select>
            </div>

            <div>
              <label
                style={{
                  display: 'block',
                  fontSize: '0.78rem',
                  fontWeight: 700,
                  marginBottom: 6
                }}
              >
                Khối lượng hàng ({bookingForm.cargoWeightTons} tấn)
              </label>
              <input
                type="range"
                min="2"
                max="36"
                step="0.5"
                value={bookingForm.cargoWeightTons}
                onChange={(e) =>
                  setBookingForm((prev) => ({ ...prev, cargoWeightTons: e.target.value }))
                }
                style={{ width: '100%', accentColor: '#10b981', marginTop: 8 }}
              />
            </div>
          </div>

          {/* Vehicle Powertrain Selection */}
          <div style={{ marginBottom: 14 }}>
            <label
              style={{
                display: 'block',
                fontSize: '0.78rem',
                fontWeight: 700,
                marginBottom: 6
              }}
            >
              Loại xe yêu cầu (chờ Điều hành xác nhận)
            </label>
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 10 }}>
              {POWERTRAINS.slice(0, 2).map((pt) => {
                const active = bookingForm.powertrainId === pt.id;
                return (
                  <button
                    key={pt.id}
                    type="button"
                    onClick={() => setBookingForm((prev) => ({ ...prev, powertrainId: pt.id }))}
                    style={{
                      textAlign: 'left',
                      padding: '12px 14px',
                      borderRadius: 12,
                      border: active
                        ? '1.5px solid #10b981'
                        : '1px solid rgba(148, 163, 184, 0.25)',
                      background: active ? 'rgba(16, 185, 129, 0.14)' : 'transparent',
                      color: 'inherit',
                      cursor: 'pointer'
                    }}
                  >
                    <div style={{ fontWeight: 800, fontSize: '0.85rem', color: '#10b981' }}>
                      {pt.name}
                    </div>
                    <div style={{ fontSize: '0.73rem', opacity: 0.78, marginTop: 2 }}>
                      {pt.desc}
                    </div>
                  </button>
                );
              })}
            </div>
          </div>

          {/* Pickup date & time */}
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: '1fr 1fr',
              gap: 14,
              marginBottom: 18
            }}
          >
            <div>
              <label
                style={{
                  display: 'block',
                  fontSize: '0.78rem',
                  fontWeight: 700,
                  marginBottom: 6
                }}
              >
                Ngày lấy hàng
              </label>
              <input
                type="date"
                value={bookingForm.pickupDate}
                onChange={(e) =>
                  setBookingForm((prev) => ({ ...prev, pickupDate: e.target.value }))
                }
                style={{
                  width: '100%',
                  padding: '10px 12px',
                  borderRadius: 10,
                  background: isDark ? '#0f172a' : '#f8fafc',
                  border: '1px solid rgba(148, 163, 184, 0.3)',
                  color: 'inherit',
                  fontSize: '0.85rem'
                }}
              />
            </div>
            <div>
              <label
                style={{
                  display: 'block',
                  fontSize: '0.78rem',
                  fontWeight: 700,
                  marginBottom: 6
                }}
              >
                Giờ xuất bến
              </label>
              <input
                type="time"
                value={bookingForm.pickupTime}
                onChange={(e) =>
                  setBookingForm((prev) => ({ ...prev, pickupTime: e.target.value }))
                }
                style={{
                  width: '100%',
                  padding: '10px 12px',
                  borderRadius: 10,
                  background: isDark ? '#0f172a' : '#f8fafc',
                  border: '1px solid rgba(148, 163, 184, 0.3)',
                  color: 'inherit',
                  fontSize: '0.85rem'
                }}
              />
            </div>
          </div>

          {serverLists ? (
            <p>
              Đơn được gửi để Điều hành xác nhận và phân công. Hợp đồng và thanh toán được xử lý tại
              các tab riêng; tạo đơn chưa phát sinh thu tiền.
            </p>
          ) : (
            <div style={{ marginBottom: 14 }}>
              <label
                style={{
                  display: 'block',
                  fontSize: '0.78rem',
                  fontWeight: 700,
                  marginBottom: 6
                }}
              >
                Phương Thức Thanh Toán &amp; Xuất Hóa Đơn VAT (Payment Service)
              </label>
              <select
                value={bookingForm.preferredPaymentMethod}
                onChange={(e) =>
                  setBookingForm((prev) => ({
                    ...prev,
                    preferredPaymentMethod: e.target.value
                  }))
                }
                style={{
                  width: '100%',
                  padding: '10px 12px',
                  borderRadius: 10,
                  background: isDark ? '#0f172a' : '#f8fafc',
                  border: '1px solid rgba(16, 185, 129, 0.35)',
                  color: 'inherit',
                  fontSize: '0.84rem',
                  fontWeight: 600
                }}
              >
                {PAYMENT_METHODS.map((pm) => (
                  <option key={pm.id} value={pm.id}>
                    {pm.label} ({pm.badge})
                  </option>
                ))}
              </select>
            </div>
          )}

          <button
            type="submit"
            disabled={bookingBusy}
            className="lp-btn lp-btn--primary"
            style={{ width: '100%', justifyContent: 'center' }}
          >
            <CheckCircle2 size={17} />{' '}
            {bookingBusy ? 'Đang chờ máy chủ…' : 'Tạo vận đơn / Gửi lại yêu cầu chờ'}{' '}
            <ArrowRight size={16} />
          </button>
        </form>
      </div>

      {/* Route and quote are planning assumptions, not measured carbon. */}
      <div
        style={{
          padding: 24,
          borderRadius: 20,
          background: 'linear-gradient(145deg, #042f2e 0%, #091e1a 100%)',
          border: '1px solid rgba(52, 211, 153, 0.35)',
          color: '#f8fafc'
        }}
      >
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            marginBottom: 8
          }}
        >
          <span
            style={{
              fontSize: '0.72rem',
              fontWeight: 800,
              color: '#6ee7b7',
              textTransform: 'uppercase'
            }}
          >
            MÔ PHỎNG LỘ TRÌNH 3D &amp; BÁO GIÁ KHOA HỌC (GLEC v3)
          </span>
          <span
            style={{
              fontSize: '0.7rem',
              fontWeight: 800,
              color: '#38bdf8',
              background: 'rgba(56,189,248,0.15)',
              padding: '2px 8px',
              borderRadius: 999
            }}
          >
            702 GPS Points
          </span>
        </div>

        <h3 style={{ fontSize: '1.24rem', fontWeight: 800, margin: '2px 0 12px' }}>
          {bookingQuote.originNode.label} → {bookingQuote.destNode.label}
        </h3>

        <div style={{ marginBottom: 14 }}>
          <MapView
            center={bookingQuote.originCoords}
            zoom={10}
            height="245px"
            defaultTile="google_hybrid"
            default3D={true}
            defaultPitch={36}
            overlayTitle={`Cự ly tuyến thực tế: ${bookingQuote.distanceKm} km (~${bookingQuote.etaMinutes} phút)`}
          >
            <RoutePolyline
              positions={bookingQuote.previewWaypoints}
              color="#10b981"
              weight={5}
              showCorridorBuffer={true}
            />
            <OriginMarker
              position={bookingQuote.originCoords}
              label={bookingQuote.originNode.label}
            />
            <DestinationMarker
              position={bookingQuote.destCoords}
              label={bookingQuote.destNode.label}
            />
          </MapView>
        </div>

        {serverLists ? (
          <p>
            Chưa có kết quả CO₂ sau chuyến. Kết quả chỉ được tính từ nhiên liệu tiêu thụ khai báo
            sau khi kết thúc cả chu kỳ, tại tab báo cáo CO₂ TTW. Tuyến trên bản đồ là dự kiến; xe và
            tài xế do Điều hành phân công.
          </p>
        ) : (
          <>
            <div
              style={{
                padding: 15,
                borderRadius: 14,
                background: 'rgba(16, 185, 129, 0.14)',
                border: '1px solid rgba(110, 231, 183, 0.3)',
                marginBottom: 14
              }}
            >
              <div style={{ fontSize: '0.76rem', color: '#a7f3d0' }}>
                Dự báo tham khảo so với kịch bản Diesel (chưa đo thực tế):
              </div>
              <div
                style={{
                  fontSize: '1.85rem',
                  fontWeight: 800,
                  color: '#6ee7b7',
                  margin: '2px 0'
                }}
              >
                -{bookingQuote.savedCo2Kg} kg CO2e (-{bookingQuote.reductionPct}%)
              </div>
              <div style={{ fontSize: '0.75rem', color: '#cbd5e1' }}>
                Cước phí thuê xe trọn gói:{' '}
                <strong style={{ color: '#fef08a' }}>
                  {bookingQuote.estimatedCostVnd.toLocaleString('vi-VN')} VNĐ
                </strong>
              </div>
            </div>

            <p>
              Thông số mô hình trước chuyến, không phải CO₂e WTW đã kiểm chứng. Kết quả sau chuyến
              chỉ dùng nhiên liệu khai báo trong báo cáo CO₂ TTW.
            </p>
            {/* Planning model breakdown */}
            <div style={{ display: 'grid', gap: 6, fontSize: '0.78rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span style={{ color: '#94a3b8' }}>Sản lượng vận tải:</span>
                <strong>{bookingQuote.tonneKm} tấn·km (dự báo)</strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span style={{ color: '#94a3b8' }}>Giả định mô hình Diesel (108.0 g/tkm):</span>
                <span>{bookingQuote.baselineCo2Kg} kg CO2e</span>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span style={{ color: '#94a3b8' }}>
                  Mô hình dự báo ({bookingQuote.actualIntensityG} g/tkm):
                </span>
                <strong style={{ color: '#34d399' }}>{bookingQuote.actualCo2Kg} kg CO2e</strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span style={{ color: '#94a3b8' }}>Năng lượng mô hình dự báo:</span>
                <strong>
                  {bookingQuote.energyConsumed} {bookingQuote.energyUnit}
                </strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span style={{ color: '#94a3b8' }}>Ưu đãi giảm giá xe xanh:</span>
                <strong style={{ color: '#6ee7b7' }}>
                  -{bookingQuote.greenDiscountVnd.toLocaleString('vi-VN')} ₫
                </strong>
              </div>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
