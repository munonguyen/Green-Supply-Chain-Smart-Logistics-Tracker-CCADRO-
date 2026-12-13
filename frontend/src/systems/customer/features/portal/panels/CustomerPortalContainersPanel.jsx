import Pagination from '../../../../../shared/components/pagination/Pagination';
import React from 'react';
import {
  Activity,
  Box,
  Check,
  CheckCircle2,
  Cpu,
  FileText,
  Lock,
  MessageSquare,
  Navigation,
  Package,
  PhoneCall,
  PlusCircle,
  ShieldCheck,
  Star,
  Thermometer,
  User,
  Users
} from 'lucide-react';
import GrabDriverAvatar from '../../../../../shared/components/account/GrabDriverAvatar';
import SearchToolbar from '../../../../../shared/components/search/SearchToolbar';

export default function CustomerPortalContainersPanel({
  cardBg,
  cardBorder,
  setActiveTab,
  driverKpi,
  containerKpi,
  containerStatusFilter,
  setContainerStatusFilter,
  containerTypeFilter,
  setContainerTypeFilter,
  isDark,
  containerSearch,
  setContainerSearch,
  containerScopedList,
  filteredContainers,
  containerPage,
  subtleBg,
  setSelectedESealModal,
  openDriverProfileFromContainer,
  openChatFromContainer,
  setSelectedCode,
  setSelectedIoTModal,
  handleOpenContractForItem
}) {
  return (
    <div style={{ display: 'grid', gap: 20 }}>
      {/* Header Title & CTA Actions */}
      <div
        style={{
          padding: 24,
          borderRadius: 20,
          background: cardBg,
          border: cardBorder,
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          flexWrap: 'wrap',
          gap: 16
        }}
      >
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 10, marginBottom: 4 }}>
            <div
              style={{
                width: 36,
                height: 36,
                borderRadius: 10,
                background: 'rgba(56, 189, 248, 0.18)',
                color: '#38bdf8',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center'
              }}
            >
              <Box size={20} />
            </div>
            <div>
              <h2 style={{ fontSize: '1.24rem', fontWeight: 800, margin: 0 }}>
                Danh Sách Vỏ Container &amp; Viễn Thông IoT
              </h2>
              <span style={{ fontSize: '0.74rem', color: '#10b981', fontWeight: 700 }}>
                ● HỆ THỐNG GIÁM SÁT VỎ CONTAINER ISO 6346 &amp; KHÓA E-SEAL ĐỘC LẬP
              </span>
            </div>
          </div>
          <p style={{ fontSize: '0.82rem', opacity: 0.78, margin: 0, maxWidth: 760 }}>
            Kiểm soát riêng biệt danh mục vỏ container đang chạy và đã cập bến, chỉ số hộp đen IoT
            (nhiệt độ, rung chấn, năng lượng mặt trời) và bấm trực tiếp vào thẻ tài xế trên mỗi vỏ
            cont để mở hồ sơ Grab chi tiết.
          </p>
        </div>

        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
          <button
            type="button"
            onClick={() => setActiveTab('drivers')}
            className="lp-btn lp-btn--ghost lp-btn--sm"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: 6,
              borderColor: 'rgba(16, 185, 129, 0.35)',
              color: '#10b981'
            }}
          >
            <Users size={14} /> Quản Lý Đội Ngũ Tài Xế ({driverKpi.total})
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('tracking')}
            className="lp-btn lp-btn--ghost lp-btn--sm"
            style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}
          >
            <Navigation size={14} color="#38bdf8" /> Xem Trên Bản Đồ 3D
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('booking')}
            className="lp-btn lp-btn--primary lp-btn--sm"
            style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}
          >
            <PlusCircle size={14} /> Đặt Thuê Container Mới
          </button>
        </div>
      </div>

      {/* 4 KPI Metrics Summary */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
          gap: 14
        }}
      >
        <div
          style={{
            padding: 16,
            borderRadius: 16,
            background: cardBg,
            border: cardBorder
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: '0.74rem', opacity: 0.75, fontWeight: 700 }}>
              TỔNG SỐ CONTAINER
            </span>
            <Box size={18} color="#38bdf8" />
          </div>
          <div style={{ fontSize: '1.65rem', fontWeight: 800, marginTop: 4, color: '#38bdf8' }}>
            {containerKpi.total}{' '}
            <span style={{ fontSize: '0.9rem', fontWeight: 600 }}>vỏ cont</span>
          </div>
          <div style={{ fontSize: '0.72rem', opacity: 0.75, marginTop: 4 }}>
            {containerKpi.reeferCount} cont lạnh (45R1) • {containerKpi.dryCount} cont khô/tiêu
            chuẩn
          </div>
        </div>

        <div
          style={{
            padding: 16,
            borderRadius: 16,
            background: cardBg,
            border: '1.5px solid rgba(56, 189, 248, 0.4)'
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: '0.74rem', color: '#38bdf8', fontWeight: 700 }}>
              CONTAINER ĐANG ĐI TRÊN ĐƯỜNG
            </span>
            <Navigation size={18} color="#38bdf8" />
          </div>
          <div style={{ fontSize: '1.65rem', fontWeight: 800, marginTop: 4, color: '#38bdf8' }}>
            {containerKpi.inTransit}{' '}
            <span style={{ fontSize: '0.9rem', fontWeight: 600 }}>cont</span>
          </div>
          <div style={{ fontSize: '0.72rem', color: '#38bdf8', marginTop: 4, fontWeight: 600 }}>
            ● LIVE • Tốc độ TB ~52 km/h • Đang bám tuyến
          </div>
        </div>

        <div
          style={{
            padding: 16,
            borderRadius: 16,
            background: cardBg,
            border: '1.5px solid rgba(16, 185, 129, 0.4)'
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: '0.74rem', color: '#10b981', fontWeight: 700 }}>
              CONTAINER ĐÃ TỚI / HOÀN TẤT
            </span>
            <CheckCircle2 size={18} color="#10b981" />
          </div>
          <div style={{ fontSize: '1.65rem', fontWeight: 800, marginTop: 4, color: '#10b981' }}>
            {containerKpi.completed}{' '}
            <span style={{ fontSize: '0.9rem', fontWeight: 600 }}>cont</span>
          </div>
          <div style={{ fontSize: '0.72rem', color: '#10b981', marginTop: 4, fontWeight: 600 }}>
            ✓ 100% Giao đúng hẹn SLA • Đã ký số ePOD
          </div>
        </div>

        <div
          style={{
            padding: 16,
            borderRadius: 16,
            background: cardBg,
            border: cardBorder
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: '0.74rem', color: '#10b981', fontWeight: 700 }}>
              AN NINH E-SEAL &amp; ĐỘI NGŨ
            </span>
            <ShieldCheck size={18} color="#10b981" />
          </div>
          <div style={{ fontSize: '1.65rem', fontWeight: 800, marginTop: 4, color: '#10b981' }}>
            100% <span style={{ fontSize: '0.9rem', fontWeight: 600 }}>Niêm Phong</span>
          </div>
          <div style={{ fontSize: '0.72rem', opacity: 0.75, marginTop: 4 }}>
            Khóa GPS ISO 17712 • 5 Tài xế Hạng FC 4.9★
          </div>
        </div>
      </div>

      {/* Smart Toolbar: Filter Status, Type Selector & Search Box */}
      <div
        style={{
          padding: 16,
          borderRadius: 16,
          background: cardBg,
          border: cardBorder,
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          flexWrap: 'wrap',
          gap: 12
        }}
      >
        {/* Segmented Filter: All / In Transit / Completed */}
        <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
          {[
            { id: 'ALL', label: `Tất Cả (${containerKpi.total})` },
            { id: 'IN_TRANSIT', label: `Đang Đi Trên Đường (${containerKpi.inTransit})` },
            { id: 'COMPLETED', label: `Đã Cập Bến Hoàn Tất (${containerKpi.completed})` }
          ].map((tab) => {
            const active = containerStatusFilter === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => setContainerStatusFilter(tab.id)}
                style={{
                  padding: '7px 14px',
                  borderRadius: 999,
                  border: active ? '1.5px solid #10b981' : '1px solid rgba(148, 163, 184, 0.25)',
                  background: active ? 'rgba(16, 185, 129, 0.16)' : 'transparent',
                  color: active ? '#10b981' : 'inherit',
                  fontSize: '0.78rem',
                  fontWeight: active ? 800 : 600,
                  cursor: 'pointer'
                }}
              >
                {tab.label}
              </button>
            );
          })}
        </div>

        {/* Right controls: Container Type Filter & Search Bar */}
        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'center' }}>
          <select
            value={containerTypeFilter}
            onChange={(e) => setContainerTypeFilter(e.target.value)}
            style={{
              padding: '7px 12px',
              borderRadius: 10,
              background: isDark ? '#0f172a' : '#f8fafc',
              border: '1px solid rgba(148, 163, 184, 0.3)',
              color: 'inherit',
              fontSize: '0.78rem'
            }}
          >
            <option value="ALL">Tất cả quy cách vỏ</option>
            <option value="40_REEFER">40ft Reefer Lạnh (45R1)</option>
            <option value="40_DRY_HC">40ft Dry Khô (45G1)</option>
            <option value="20_STANDARD">20ft Tiêu Chuẩn (22G1)</option>
          </select>

          <SearchToolbar
            value={containerSearch}
            onChange={setContainerSearch}
            label="Tìm container"
            placeholder="Mã container, tài xế hoặc biển số…"
            totalCount={containerScopedList.length}
            matchedCount={filteredContainers.length}
          />
        </div>
      </div>

      {/* Container Cards List */}
      <Pagination {...containerPage} label="container doanh nghiệp" />
      {filteredContainers.length === 0 ? (
        <div
          style={{
            padding: '48px 20px',
            textAlign: 'center',
            borderRadius: 20,
            background: subtleBg,
            border: '1px dashed rgba(148,163,184,0.3)'
          }}
        >
          <Box size={36} color="#38bdf8" style={{ opacity: 0.6, marginBottom: 12 }} />
          <h3 style={{ fontSize: '1.08rem', fontWeight: 800, marginBottom: 6 }}>
            Không tìm thấy container nào phù hợp
          </h3>
          <p style={{ fontSize: '0.82rem', opacity: 0.75, marginBottom: 16 }}>
            Thử đổi bộ lọc trạng thái hoặc xóa từ khóa tìm kiếm để xem tất cả container của doanh
            nghiệp.
          </p>
          <button
            type="button"
            onClick={() => {
              setContainerStatusFilter('ALL');
              setContainerTypeFilter('ALL');
              setContainerSearch('');
            }}
            className="lp-btn lp-btn--ghost lp-btn--sm"
          >
            Xóa Bộ Lọc Tìm Kiếm
          </button>
        </div>
      ) : (
        <div style={{ display: 'grid', gap: 16 }}>
          {filteredContainers.map((cont) => {
            const isInTransit = cont.status === 'IN_TRANSIT';
            const isReefer = cont.containerTypeId === '40_REEFER';

            return (
              <div
                key={cont.containerCode || cont.shipmentCode}
                style={{
                  borderRadius: 18,
                  padding: 22,
                  background: cardBg,
                  border: isInTransit
                    ? '1.5px solid rgba(56, 189, 248, 0.45)'
                    : '1px solid rgba(16, 185, 129, 0.35)',
                  display: 'grid',
                  gap: 16,
                  boxShadow: isInTransit
                    ? '0 6px 24px rgba(56, 189, 248, 0.08)'
                    : '0 4px 18px rgba(0,0,0,0.04)'
                }}
              >
                {/* Section 1: Container ISO Header & Status Badge */}
                <div
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'flex-start',
                    flexWrap: 'wrap',
                    gap: 12,
                    borderBottom: '1px solid rgba(148, 163, 184, 0.16)',
                    paddingBottom: 14
                  }}
                >
                  <div>
                    <div
                      style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}
                    >
                      <span
                        style={{
                          fontSize: '0.72rem',
                          fontWeight: 800,
                          padding: '2px 8px',
                          borderRadius: 6,
                          background: isReefer ? '#0284c7' : '#047857',
                          color: '#ffffff'
                        }}
                      >
                        {cont.isoType || '45R1'}
                      </span>
                      <h3
                        style={{
                          fontSize: '1.24rem',
                          fontWeight: 900,
                          color: '#38bdf8',
                          margin: 0,
                          letterSpacing: '0.5px'
                        }}
                      >
                        {cont.containerCode}
                      </h3>
                      <span style={{ fontSize: '0.8rem', fontWeight: 700, opacity: 0.9 }}>
                        • {cont.containerTypeLabel}
                      </span>
                    </div>

                    <div style={{ fontSize: '0.74rem', opacity: 0.75, marginTop: 4 }}>
                      Chủ vỏ:{' '}
                      <strong>{cont.containerOwner || 'Tân Cảng Sài Gòn (SNP Logistics)'}</strong> •
                      Hợp đồng: <code>HĐ-{cont.shipmentCode}</code> • Loại hàng:{' '}
                      <strong>{cont.cargoType}</strong>
                    </div>
                  </div>

                  <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                    {isInTransit ? (
                      <span
                        style={{
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 6,
                          padding: '5px 14px',
                          borderRadius: 999,
                          background: 'rgba(56, 189, 248, 0.16)',
                          border: '1px solid rgba(56, 189, 248, 0.45)',
                          color: '#38bdf8',
                          fontSize: '0.76rem',
                          fontWeight: 800
                        }}
                      >
                        <span
                          style={{
                            width: 7,
                            height: 7,
                            borderRadius: '50%',
                            background: '#38bdf8',
                            boxShadow: '0 0 8px #38bdf8'
                          }}
                        />
                        ĐANG ĐI TRÊN ĐƯỜNG ({cont.progress.toFixed(0)}%)
                      </span>
                    ) : (
                      <span
                        style={{
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 6,
                          padding: '5px 14px',
                          borderRadius: 999,
                          background: 'rgba(16, 185, 129, 0.16)',
                          border: '1px solid rgba(16, 185, 129, 0.45)',
                          color: '#10b981',
                          fontSize: '0.76rem',
                          fontWeight: 800
                        }}
                      >
                        <Check size={13} />
                        ĐÃ CẬP BẾN • HOÀN TẤT ePOD
                      </span>
                    )}
                  </div>
                </div>

                {/* Section 2: Route & Live Transit Progress */}
                <div>
                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      marginBottom: 6,
                      fontSize: '0.82rem'
                    }}
                  >
                    <div>
                      <strong>{cont.originName}</strong>{' '}
                      <span style={{ color: '#10b981', margin: '0 4px' }}>➔</span>{' '}
                      <strong>{cont.destinationName}</strong> ({cont.distanceKm} km)
                    </div>
                    <div style={{ fontWeight: 800, color: isInTransit ? '#38bdf8' : '#10b981' }}>
                      {isInTransit
                        ? `Đã đi ${cont.traveledKm} / ${cont.distanceKm} km`
                        : 'Hoàn tất 100%'}
                    </div>
                  </div>

                  {/* Progress bar */}
                  <div
                    style={{
                      width: '100%',
                      height: 8,
                      borderRadius: 999,
                      background: 'rgba(148, 163, 184, 0.18)',
                      overflow: 'hidden',
                      marginBottom: 8
                    }}
                  >
                    <div
                      style={{
                        width: `${Math.min(100, cont.progress)}%`,
                        height: '100%',
                        background: isInTransit
                          ? 'linear-gradient(90deg, #0284c7, #38bdf8)'
                          : 'linear-gradient(90deg, #059669, #10b981)',
                        transition: 'width 0.6s ease'
                      }}
                    />
                  </div>

                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      fontSize: '0.74rem',
                      opacity: 0.82,
                      flexWrap: 'wrap',
                      gap: 8
                    }}
                  >
                    <div>
                      Vị trí: <strong>{cont.currentLocation}</strong>
                    </div>
                    <div>
                      {isInTransit ? (
                        <>
                          Vận tốc GPS: <strong>{cont.speedKmh} km/h</strong> • Dự kiến đến (ETA):{' '}
                          <strong style={{ color: '#f59e0b' }}>
                            {cont.etaMinutes > 0 ? `${cont.etaMinutes} phút` : 'Đang cập bến'}
                          </strong>
                        </>
                      ) : (
                        <>
                          Bàn giao lúc: <strong>{cont.completedAt || 'Hôm nay'}</strong> • Ký nhận:{' '}
                          <strong style={{ color: '#10b981' }}>
                            {cont.epodRecipient || 'Thủ kho'}
                          </strong>
                        </>
                      )}
                    </div>
                  </div>
                </div>

                {/* Section 3: Smart Container IoT Gauges & E-Seal */}
                <div
                  style={{
                    display: 'grid',
                    gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
                    gap: 10
                  }}
                >
                  {/* E-Seal Gauge */}
                  <div
                    style={{
                      padding: 11,
                      borderRadius: 12,
                      background: subtleBg,
                      border: '1px solid rgba(16, 185, 129, 0.25)'
                    }}
                  >
                    <div
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        fontSize: '0.68rem',
                        opacity: 0.75,
                        fontWeight: 700
                      }}
                    >
                      <span>KHÓA SEAL GPS HẢI QUAN</span>
                      <Lock size={12} color="#10b981" />
                    </div>
                    <div
                      style={{
                        fontSize: '0.88rem',
                        fontWeight: 800,
                        color: '#10b981',
                        marginTop: 3,
                        cursor: 'pointer'
                      }}
                      onClick={() =>
                        setSelectedESealModal({
                          eSealNumber: cont.eSealNumber,
                          containerCode: cont.containerCode,
                          status: cont.eSealStatus,
                          integrityPct: cont.eSealIntegrityPct || 100,
                          batteryPct: 98,
                          voltageV: 3.62,
                          isoStandard: 'ISO 17712 High Security Seal',
                          geofenceCorridor: `${cont.originName} ↔ ${cont.destinationName}`
                        })
                      }
                      title="Bấm để xem Chứng thư Khóa Seal Hải quan"
                    >
                      {cont.eSealNumber}
                    </div>
                    <div
                      style={{
                        fontSize: '0.66rem',
                        color: '#10b981',
                        marginTop: 2,
                        fontWeight: 700
                      }}
                    >
                      {cont.eSealStatus === 'LOCKED_SECURE'
                        ? '● LOCKED (100% Tamper-Free)'
                        : '✓ Đã Mở Kiểm Hóa Hợp Lệ'}
                    </div>
                  </div>

                  {/* Cold Chain / Environment */}
                  <div
                    style={{
                      padding: 11,
                      borderRadius: 12,
                      background: subtleBg,
                      border: '1px solid rgba(56, 189, 248, 0.25)'
                    }}
                  >
                    <div
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        fontSize: '0.68rem',
                        opacity: 0.75,
                        fontWeight: 700
                      }}
                    >
                      <span>{isReefer ? 'CHUỖI LẠNH: CẤP / HỒI' : 'MÔI TRƯỜNG THÙNG'}</span>
                      <Thermometer size={12} color="#38bdf8" />
                    </div>
                    <div
                      style={{
                        fontSize: '0.88rem',
                        fontWeight: 800,
                        color: '#38bdf8',
                        marginTop: 3
                      }}
                    >
                      {isReefer
                        ? `${cont.supplyAirTempC}°C / ${cont.returnAirTempC}°C`
                        : `${cont.supplyAirTempC}°C (Khô)`}
                    </div>
                    <div style={{ fontSize: '0.66rem', opacity: 0.75, marginTop: 2 }}>
                      Độ ẩm khoang: <strong>{cont.humidityPct}% RH</strong>
                    </div>
                  </div>

                  {/* Shock & Vibration */}
                  <div
                    style={{
                      padding: 11,
                      borderRadius: 12,
                      background: subtleBg,
                      border: '1px solid rgba(148, 163, 184, 0.2)'
                    }}
                  >
                    <div
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        fontSize: '0.68rem',
                        opacity: 0.75,
                        fontWeight: 700
                      }}
                    >
                      <span>GIA TỐC KẾ 3 TRỤC (SHOCK)</span>
                      <Activity size={12} color="#f59e0b" />
                    </div>
                    <div style={{ fontSize: '0.88rem', fontWeight: 800, marginTop: 3 }}>
                      {cont.shockG} G{' '}
                      <span style={{ fontSize: '0.68rem', color: '#10b981', fontWeight: 700 }}>
                        (&lt; 1.0G Chuẩn)
                      </span>
                    </div>
                    <div style={{ fontSize: '0.66rem', opacity: 0.75, marginTop: 2 }}>
                      Solar: <strong>{cont.solarPowerWatts || 42}W</strong> • Pin 7 năm
                    </div>
                  </div>

                  {/* Payload & Cubic Capacity */}
                  <div
                    style={{
                      padding: 11,
                      borderRadius: 12,
                      background: subtleBg,
                      border: '1px solid rgba(148, 163, 184, 0.2)'
                    }}
                  >
                    <div
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        fontSize: '0.68rem',
                        opacity: 0.75,
                        fontWeight: 700
                      }}
                    >
                      <span>TẢI TRỌNG &amp; THỂ TÍCH</span>
                      <Package size={12} color="#10b981" />
                    </div>
                    <div style={{ fontSize: '0.88rem', fontWeight: 800, marginTop: 3 }}>
                      {cont.cargoWeightTons} tấn{' '}
                      <span style={{ fontSize: '0.68rem', opacity: 0.75 }}>
                        / Max {(cont.maxPayloadKg / 1000).toFixed(1)}T
                      </span>
                    </div>
                    <div style={{ fontSize: '0.66rem', opacity: 0.75, marginTop: 2 }}>
                      Thể tích: <strong>{cont.cubicCapacityM3} m³</strong> • Vỏ:{' '}
                      <strong>{(cont.tareWeightKg / 1000).toFixed(1)}T</strong>
                    </div>
                  </div>
                </div>

                {/* Section 4: GRAB-STYLE COMPACT DRIVER PROFILE PREVIEW */}
                <div
                  style={{
                    padding: '13px 16px',
                    borderRadius: 14,
                    background: isDark
                      ? 'linear-gradient(135deg, rgba(6, 78, 59, 0.22), rgba(15, 23, 42, 0.65))'
                      : 'linear-gradient(135deg, #ecfdf5 0%, #f8fafc 100%)',
                    border: isDark
                      ? '1px solid rgba(16, 185, 129, 0.28)'
                      : '1px solid rgba(16, 185, 129, 0.22)',
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    flexWrap: 'wrap',
                    gap: 12
                  }}
                >
                  <div
                    role="button"
                    tabIndex={0}
                    onClick={() => openDriverProfileFromContainer(cont)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' || e.key === ' ') openDriverProfileFromContainer(cont);
                    }}
                    title="Bấm để xem Hồ sơ Tài xế chuẩn Grab"
                    style={{ display: 'flex', alignItems: 'center', gap: 13, cursor: 'pointer' }}
                  >
                    <GrabDriverAvatar
                      name={cont.driverName || 'Nguyễn Văn Tài'}
                      status={isInTransit ? 'ON_TRIP' : 'AVAILABLE'}
                      size={52}
                    />

                    <div>
                      <div
                        style={{ display: 'flex', alignItems: 'center', gap: 7, flexWrap: 'wrap' }}
                      >
                        <span style={{ fontSize: '0.96rem', fontWeight: 800 }}>
                          {cont.driverName || 'Nguyễn Văn Tài'}
                        </span>
                        <span
                          style={{
                            display: 'inline-flex',
                            alignItems: 'center',
                            gap: 3,
                            fontSize: '0.7rem',
                            fontWeight: 800,
                            padding: '2px 8px',
                            borderRadius: 999,
                            background: 'rgba(245, 158, 11, 0.16)',
                            color: '#f59e0b'
                          }}
                        >
                          <Star size={11} fill="#f59e0b" color="#f59e0b" />
                          {cont.driverSafetyScore || 4.95}
                        </span>
                        <span
                          style={{
                            fontSize: '0.67rem',
                            fontWeight: 800,
                            padding: '2px 7px',
                            borderRadius: 6,
                            background: 'rgba(16, 185, 129, 0.16)',
                            color: '#10b981'
                          }}
                        >
                          GPLX FC • Đã xác thực
                        </span>
                      </div>

                      <div style={{ fontSize: '0.74rem', opacity: 0.82, marginTop: 3 }}>
                        Đầu kéo: <strong>{cont.licensePlate}</strong> ({cont.vehicleType}) •{' '}
                        {cont.driverLicense || 'GPLX Hạng FC • 9 năm KN'}
                      </div>

                      <div
                        style={{
                          fontSize: '0.79rem',
                          marginTop: 4,
                          fontWeight: 800,
                          color: '#059669'
                        }}
                      >
                        📞 Hotline: <span>{cont.driverPhone || '0903 812 456'}</span>
                      </div>
                    </div>
                  </div>

                  {/* Quick Call & Grab Profile Actions */}
                  <div style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}>
                    <a
                      href={`tel:${(cont.driverPhone || '0903812456').replace(/\s+/g, '')}`}
                      style={{
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 6,
                        padding: '7px 14px',
                        borderRadius: 9,
                        background: 'linear-gradient(135deg, #10b981, #059669)',
                        color: '#ffffff',
                        fontSize: '0.76rem',
                        fontWeight: 700,
                        textDecoration: 'none',
                        boxShadow: '0 3px 10px rgba(5, 150, 105, 0.25)'
                      }}
                    >
                      <PhoneCall size={13} />
                      Gọi Tài Xế
                    </a>

                    <button
                      type="button"
                      onClick={() => openChatFromContainer(cont)}
                      style={{
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 6,
                        padding: '7px 13px',
                        borderRadius: 9,
                        background: isDark ? 'rgba(16, 185, 129, 0.16)' : '#ecfdf5',
                        border: '1px solid rgba(16, 185, 129, 0.45)',
                        color: '#059669',
                        fontSize: '0.76rem',
                        fontWeight: 700,
                        cursor: 'pointer'
                      }}
                    >
                      <MessageSquare size={13} />
                      Chat Tài Xế
                    </button>

                    <button
                      type="button"
                      onClick={() => openDriverProfileFromContainer(cont)}
                      style={{
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 6,
                        padding: '7px 13px',
                        borderRadius: 9,
                        background: isDark ? 'rgba(15, 23, 42, 0.72)' : '#ffffff',
                        border: '1px solid rgba(16, 185, 129, 0.42)',
                        color: isDark ? '#34d399' : '#059669',
                        fontSize: '0.76rem',
                        fontWeight: 700,
                        cursor: 'pointer'
                      }}
                    >
                      <User size={13} />
                      Xem Profile Tài Xế
                    </button>
                  </div>
                </div>

                {/* Section 5: Action Buttons */}
                <div
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    flexWrap: 'wrap',
                    gap: 10,
                    paddingTop: 8,
                    borderTop: '1px solid rgba(148, 163, 184, 0.14)'
                  }}
                >
                  <div style={{ fontSize: '0.74rem', opacity: 0.75 }}>
                    Giảm phát thải GLEC v3:{' '}
                    <strong style={{ color: '#10b981' }}>-{cont.co2SavedKg} kg CO2e</strong> (-
                    {cont.co2ReductionPct}%)
                  </div>

                  <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                    <button
                      type="button"
                      onClick={() => {
                        setSelectedCode(cont.shipmentCode);
                        setActiveTab('tracking');
                      }}
                      style={{
                        padding: '6px 12px',
                        borderRadius: 8,
                        border: '1px solid rgba(56, 189, 248, 0.4)',
                        background: 'rgba(56, 189, 248, 0.12)',
                        color: '#38bdf8',
                        fontSize: '0.74rem',
                        fontWeight: 700,
                        cursor: 'pointer',
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 5
                      }}
                    >
                      <Navigation size={13} /> Định Vị 3D
                    </button>

                    <button
                      type="button"
                      onClick={() =>
                        setSelectedIoTModal({
                          containerCode: cont.containerCode,
                          eSealNumber: cont.eSealNumber,
                          hardwareModel: cont.iotUnitModel,
                          solarPowerWatts: cont.solarPowerWatts || 42,
                          batteryLife: 'Pin Li-SOCl2 19Ah (tuổi thọ 7 năm)',
                          connectivity: cont.cellularNetwork,
                          supplyAirTemp: cont.supplyAirTempC,
                          returnAirTemp: cont.returnAirTempC,
                          humidity: cont.humidityPct,
                          shockG: cont.shockG,
                          doorStatus: 'Đóng kín (Optical Door Breach OK)'
                        })
                      }
                      style={{
                        padding: '6px 12px',
                        borderRadius: 8,
                        border: '1px solid rgba(148, 163, 184, 0.3)',
                        background: subtleBg,
                        color: 'inherit',
                        fontSize: '0.74rem',
                        fontWeight: 700,
                        cursor: 'pointer',
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 5
                      }}
                    >
                      <Cpu size={13} /> Hộp Đen IoT
                    </button>

                    <button
                      type="button"
                      onClick={() =>
                        setSelectedESealModal({
                          eSealNumber: cont.eSealNumber,
                          containerCode: cont.containerCode,
                          status: cont.eSealStatus,
                          integrityPct: cont.eSealIntegrityPct || 100,
                          batteryPct: 98,
                          voltageV: 3.62,
                          isoStandard: 'ISO 17712 High Security Seal',
                          geofenceCorridor: `${cont.originName} ↔ ${cont.destinationName}`
                        })
                      }
                      style={{
                        padding: '6px 12px',
                        borderRadius: 8,
                        border: '1px solid rgba(16, 185, 129, 0.35)',
                        background: 'rgba(16, 185, 129, 0.1)',
                        color: '#10b981',
                        fontSize: '0.74rem',
                        fontWeight: 700,
                        cursor: 'pointer',
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 5
                      }}
                    >
                      <Lock size={13} /> Seal Hải Quan
                    </button>

                    <button
                      type="button"
                      onClick={() => handleOpenContractForItem(cont)}
                      style={{
                        padding: '6px 12px',
                        borderRadius: 8,
                        border: '1px solid rgba(148, 163, 184, 0.3)',
                        background: subtleBg,
                        color: 'inherit',
                        fontSize: '0.74rem',
                        fontWeight: 700,
                        cursor: 'pointer',
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 5
                      }}
                    >
                      <FileText size={13} /> Hợp Đồng / ePOD
                    </button>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
