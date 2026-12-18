import Pagination from '../../../../../shared/components/pagination/Pagination';
import React from 'react';
import { Cpu, FileText, Lock, Package, PlusCircle, QrCode, RotateCcw, Trash2 } from 'lucide-react';
import { PAYMENT_STATUS_META } from '../../../../../utils/paymentSync';
import SearchToolbar from '../../../../../shared/components/search/SearchToolbar';

export default function CustomerPortalOrdersPanel({
  allowLocalArchive = false,
  cardBg,
  cardBorder,
  user,
  searchQuery,
  setSearchQuery,
  orderStatusScopedShipments,
  filteredShipments,
  showDeletedOrders,
  setShowDeletedOrders,
  deletedUserShipments,
  setStatusFilter,
  statusFilter,
  subtleBg,
  setActiveTab,
  setSelectedIoTModal,
  setSelectedESealModal,
  paymentByShipmentMap,
  openPaymentForOrder,
  setSelectedCode,
  handleOpenContractForItem,
  handleCompleteOrderEpod,
  handleRestoreOrder,
  handleDeleteOrder,
  orderPage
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
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          marginBottom: 18,
          flexWrap: 'wrap',
          gap: 12
        }}
      >
        <div>
          <h2 style={{ fontSize: '1.18rem', fontWeight: 800, margin: '0 0 4px' }}>
            Danh Sách Vận Đơn &amp; Hợp Đồng Thuê Xe Của Doanh Nghiệp
          </h2>
          <p style={{ fontSize: '0.82rem', opacity: 0.75, margin: 0 }}>
            Hiển thị chính xác các đơn hàng do tài khoản <code>@{user?.username}</code> đặt thuê
            theo thời gian thực.
          </p>
        </div>

        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'center' }}>
          <SearchToolbar
            value={searchQuery}
            onChange={setSearchQuery}
            label="Tìm vận đơn"
            placeholder="Mã đơn, cảng, biển số hoặc tài xế…"
            totalCount={orderStatusScopedShipments.length}
            matchedCount={filteredShipments.length}
            showDeleted={showDeletedOrders}
            onToggleDeleted={
              allowLocalArchive ? () => setShowDeletedOrders((prev) => !prev) : undefined
            }
            deletedCount={deletedUserShipments.length}
          />

          {['ALL', 'IN_TRANSIT', 'COMPLETED'].map((st) => (
            <button
              key={st}
              type="button"
              onClick={() => setStatusFilter(st)}
              style={{
                padding: '7px 12px',
                borderRadius: 999,
                border:
                  statusFilter === st ? '1px solid #10b981' : '1px solid rgba(148,163,184,0.25)',
                background: statusFilter === st ? 'rgba(16,185,129,0.16)' : 'transparent',
                color: statusFilter === st ? '#10b981' : 'inherit',
                fontSize: '0.76rem',
                fontWeight: 700,
                cursor: 'pointer'
              }}
            >
              {st === 'ALL' ? 'Tất cả' : st === 'IN_TRANSIT' ? 'Đang vận chuyển' : 'Hoàn tất ePOD'}
            </button>
          ))}
        </div>
      </div>

      {filteredShipments.length === 0 ? (
        <div
          style={{
            padding: '44px 20px',
            textAlign: 'center',
            borderRadius: 16,
            background: subtleBg,
            border: '1px dashed rgba(148,163,184,0.3)'
          }}
        >
          <Package size={34} color="#10b981" style={{ opacity: 0.6, marginBottom: 10 }} />
          <h3 style={{ fontSize: '1.05rem', fontWeight: 800, marginBottom: 6 }}>
            Chưa có vận đơn nào được khởi tạo
          </h3>
          <p style={{ fontSize: '0.82rem', opacity: 0.75, marginBottom: 16 }}>
            Tài khoản của bạn mới đăng ký và chưa đặt thuê chuyến xe nào. Hãy tạo vận đơn xanh đầu
            tiên để bắt đầu.
          </p>
          <button
            type="button"
            onClick={() => setActiveTab('booking')}
            className="lp-btn lp-btn--primary lp-btn--sm"
          >
            <PlusCircle size={15} /> Đặt Thuê Xe Xanh Ngay
          </button>
        </div>
      ) : (
        <div className="table-wrapper">
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.83rem' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid rgba(148,163,184,0.24)' }}>
                <th style={{ padding: '11px 10px' }}>Mã Vận Đơn</th>
                <th style={{ padding: '11px 10px' }}>Lộ Trình Vận Tải</th>
                <th style={{ padding: '11px 10px' }}>Container &amp; Khóa Seal</th>
                <th style={{ padding: '11px 10px' }}>Phương Tiện &amp; Biển Số</th>
                <th style={{ padding: '11px 10px' }}>Tải Trọng</th>
                <th style={{ padding: '11px 10px' }}>Cước Thuê</th>
                <th style={{ padding: '11px 10px' }}>Thanh Toán</th>
                <th style={{ padding: '11px 10px' }}>Tiến Độ</th>
                <th style={{ padding: '11px 10px' }}>Thao Tác</th>
              </tr>
            </thead>
            <tbody>
              {filteredShipments.map((s) => (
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
                  <td style={{ padding: '12px 10px' }}>
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
                      <button
                        type="button"
                        onClick={() =>
                          setSelectedIoTModal({
                            containerCode: s.containerCode || 'TCKU-781920-4',
                            eSealNumber: s.eSealNumber || 'VN-CUST-819204',
                            hardwareModel: s.iotUnitModel || 'Carrier DataCOLD 600 / Nexxiot Edge',
                            solarPowerWatts: s.solarPowerWatts || 42,
                            batteryLife: 'Pin Li-SOCl2 19Ah (tuổi thọ 7 năm)',
                            connectivity: s.cellularNetwork || '4G LTE-M / NB-IoT / Vệ tinh LEO',
                            supplyAirTemp: s.supplyAirTempC ?? -18.4,
                            returnAirTemp: s.returnAirTempC ?? -17.9,
                            humidity: s.humidityPct ?? 88,
                            shockG: s.shockG ?? 0.24,
                            doorStatus: 'Đóng kín (Optical Door Breach OK)'
                          })
                        }
                        style={{
                          background: 'none',
                          border: 'none',
                          padding: 0,
                          textAlign: 'left',
                          color: '#38bdf8',
                          fontWeight: 700,
                          fontSize: '0.78rem',
                          cursor: 'pointer',
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 4
                        }}
                      >
                        <Cpu size={12} /> {s.containerCode || 'TCKU-781920-4'}
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          setSelectedESealModal({
                            eSealNumber: s.eSealNumber || 'VN-CUST-819204',
                            containerCode: s.containerCode || 'TCKU-781920-4',
                            status: s.eSealStatus || 'LOCKED_SECURE',
                            integrityPct: s.eSealIntegrityPct || 100,
                            batteryPct: 98,
                            voltageV: 3.62,
                            isoStandard: 'ISO 17712 High Security Seal',
                            lastPing: 'Vừa cập nhật',
                            geofenceCorridor: `${s.originName} ↔ ${s.destinationName}`
                          })
                        }
                        style={{
                          background: 'none',
                          border: 'none',
                          padding: 0,
                          textAlign: 'left',
                          color: '#10b981',
                          fontWeight: 700,
                          fontSize: '0.73rem',
                          cursor: 'pointer',
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 4
                        }}
                      >
                        <Lock size={11} /> {s.eSealNumber || 'VN-CUST-819204'}
                      </button>
                    </div>
                  </td>
                  <td style={{ padding: '12px 10px' }}>
                    {s.vehicleType} • <strong>{s.licensePlate}</strong>
                  </td>
                  <td style={{ padding: '12px 10px' }}>{s.cargoWeightTons} tấn</td>
                  <td style={{ padding: '12px 10px', fontWeight: 700 }}>
                    {(s.estimatedCostVnd || 1850000).toLocaleString('vi-VN')} ₫
                  </td>
                  <td style={{ padding: '12px 10px' }}>
                    {(() => {
                      const pay = paymentByShipmentMap[s.shipmentCode];
                      const meta = pay
                        ? PAYMENT_STATUS_META[pay.paymentStatus] || PAYMENT_STATUS_META.PENDING
                        : {
                            label: 'Chưa thanh toán',
                            color: '#f59e0b',
                            bg: 'rgba(245,158,11,0.14)'
                          };
                      return (
                        <span
                          style={{
                            display: 'inline-block',
                            padding: '3px 8px',
                            borderRadius: 999,
                            fontSize: '0.7rem',
                            fontWeight: 800,
                            color: meta.color,
                            background: meta.bg,
                            whiteSpace: 'nowrap'
                          }}
                        >
                          {meta.label}
                        </span>
                      );
                    })()}
                  </td>
                  <td style={{ padding: '12px 10px' }}>
                    <span style={{ color: '#10b981', fontWeight: 700 }}>
                      {Number(s.progress || 0).toFixed(1)}%
                    </span>
                  </td>
                  <td style={{ padding: '12px 10px' }}>
                    <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                      <button
                        type="button"
                        onClick={() => openPaymentForOrder(s)}
                        style={{
                          padding: '5px 10px',
                          borderRadius: 8,
                          border: '1px solid rgba(16,185,129,0.4)',
                          background: 'rgba(16,185,129,0.15)',
                          color: '#10b981',
                          fontSize: '0.74rem',
                          fontWeight: 800,
                          cursor: 'pointer',
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 4
                        }}
                      >
                        <QrCode size={12} />{' '}
                        {paymentByShipmentMap[s.shipmentCode]?.paymentStatus === 'PAID'
                          ? 'Hóa Đơn'
                          : 'Thanh Toán'}
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setSelectedCode(s.shipmentCode);
                          setActiveTab('tracking');
                        }}
                        style={{
                          padding: '5px 10px',
                          borderRadius: 8,
                          border: '1px solid rgba(56,189,248,0.35)',
                          background: 'rgba(56,189,248,0.12)',
                          color: '#38bdf8',
                          fontSize: '0.74rem',
                          fontWeight: 700,
                          cursor: 'pointer'
                        }}
                      >
                        Định vị 3D
                      </button>

                      <button
                        type="button"
                        onClick={() => handleOpenContractForItem(s)}
                        style={{
                          padding: '5px 10px',
                          borderRadius: 8,
                          border: '1px solid rgba(148,163,184,0.3)',
                          background: subtleBg,
                          color: 'inherit',
                          fontSize: '0.74rem',
                          fontWeight: 700,
                          cursor: 'pointer',
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 4
                        }}
                      >
                        <FileText size={12} /> Hợp Đồng
                      </button>

                      {s.status === 'IN_TRANSIT' && (
                        <button
                          type="button"
                          onClick={() => handleCompleteOrderEpod(s.shipmentCode)}
                          style={{
                            padding: '5px 10px',
                            borderRadius: 8,
                            border: '1px solid rgba(16,185,129,0.35)',
                            background: 'rgba(16,185,129,0.14)',
                            color: '#10b981',
                            fontSize: '0.74rem',
                            fontWeight: 700,
                            cursor: 'pointer'
                          }}
                        >
                          Xác nhận nhận hàng
                        </button>
                      )}
                      {allowLocalArchive &&
                        (s.isDeleted ? (
                          <button
                            type="button"
                            onClick={() => handleRestoreOrder(s.shipmentCode)}
                            title="Khôi phục vận đơn đã xóa mềm"
                            style={{
                              padding: '5px 10px',
                              borderRadius: 8,
                              border: '1px solid rgba(16,185,129,0.4)',
                              background: 'rgba(16,185,129,0.14)',
                              color: '#10b981',
                              fontSize: '0.74rem',
                              fontWeight: 700,
                              cursor: 'pointer',
                              display: 'inline-flex',
                              alignItems: 'center',
                              gap: 4
                            }}
                          >
                            <RotateCcw size={13} /> Khôi phục
                          </button>
                        ) : (
                          <button
                            type="button"
                            onClick={() => handleDeleteOrder(s.shipmentCode)}
                            title="Xóa mềm vận đơn (chuyển vào Thùng rác)"
                            style={{
                              padding: '5px 8px',
                              borderRadius: 8,
                              border: '1px solid rgba(239,68,68,0.3)',
                              background: 'rgba(239,68,68,0.1)',
                              color: '#f87171',
                              cursor: 'pointer'
                            }}
                          >
                            <Trash2 size={13} />
                          </button>
                        ))}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pagination {...orderPage} label="vận đơn khách hàng" />
        </div>
      )}
    </div>
  );
}
