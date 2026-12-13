import Pagination from '../../../../../shared/components/pagination/Pagination';
import React from 'react';
import {
  BadgeCheck,
  Box,
  Check,
  CheckCircle2,
  Clock,
  Copy,
  MessageSquare,
  Navigation,
  PhoneCall,
  User,
  UserPlus,
  Users
} from 'lucide-react';
import GrabDriverAvatar from '../../../../../shared/components/account/GrabDriverAvatar';
import SearchToolbar from '../../../../../shared/components/search/SearchToolbar';

export default function CustomerPortalDriversPanel({
  cardBg,
  cardBorder,
  setActiveTab,
  containerKpi,
  setShowAddDriverModal,
  driverActionNotice,
  isDark,
  setDriverActionNotice,
  driverKpi,
  driverStatusFilter,
  setDriverStatusFilter,
  driverLicenseFilter,
  setDriverLicenseFilter,
  driverSearch,
  setDriverSearch,
  driverScopedList,
  filteredDrivers,
  driverPage,
  subtleBg,
  handleCopyPhone,
  copiedPhone,
  setSelectedCode,
  setShowFullCccd,
  setSelectedDriverModal,
  openDriverChat,
  setAssignModalDriver,
  handleToggleDriverStatus
}) {
  return (
    <div style={{ display: 'grid', gap: 20 }}>
      {/* Enterprise Header Card */}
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
                width: 38,
                height: 38,
                borderRadius: 11,
                background: 'rgba(16, 185, 129, 0.16)',
                color: '#10b981',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center'
              }}
            >
              <Users size={20} />
            </div>
            <div>
              <h2 style={{ fontSize: '1.24rem', fontWeight: 800, margin: 0 }}>
                Quản Lý Đội Ngũ Người Lái Xe &amp; Điều Phối Nhân Sự
              </h2>
              <span style={{ fontSize: '0.74rem', color: '#10b981', fontWeight: 700 }}>
                ● HỒ SƠ ĐỊNH DANH CHUẨN GRAB DRIVER • GIỜ LÁI HOS • ĐÁNH GIÁ &amp; PHÂN CÔNG
                CONTAINER
              </span>
            </div>
          </div>
          <p style={{ fontSize: '0.82rem', opacity: 0.78, margin: 0, maxWidth: 780 }}>
            Quản lý tách biệt đội ngũ tài xế đầu kéo container với đầy đủ thông tin cá nhân, bằng
            cấp FC, kiểm định an toàn Pre-Trip 6 điểm, nhật ký giờ lái HOS, đánh giá sao và điều
            phối container real-time.
          </p>
        </div>

        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
          <button
            type="button"
            onClick={() => setActiveTab('containers')}
            className="lp-btn lp-btn--ghost lp-btn--sm"
            style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}
          >
            <Box size={14} color="#38bdf8" /> Xem DS Container ({containerKpi.total})
          </button>
          <button
            type="button"
            onClick={() => setShowAddDriverModal(true)}
            className="lp-btn lp-btn--primary lp-btn--sm"
            style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}
          >
            <UserPlus size={14} /> Thêm Hồ Sơ Tài Xế
          </button>
        </div>
      </div>

      {driverActionNotice && (
        <div
          style={{
            padding: '12px 16px',
            borderRadius: 12,
            background: 'rgba(16, 185, 129, 0.14)',
            border: '1px solid rgba(16, 185, 129, 0.4)',
            color: isDark ? '#34d399' : '#065f46',
            fontSize: '0.82rem',
            fontWeight: 700,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: 10
          }}
        >
          <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
            <CheckCircle2 size={16} color="#10b981" /> {driverActionNotice}
          </span>
          <button
            type="button"
            onClick={() => setDriverActionNotice(null)}
            style={{
              background: 'transparent',
              border: 'none',
              color: 'inherit',
              cursor: 'pointer',
              fontWeight: 800
            }}
          >
            ✕
          </button>
        </div>
      )}

      {/* 4 KPI Summary Cards */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
          gap: 14
        }}
      >
        <div style={{ padding: 16, borderRadius: 16, background: cardBg, border: cardBorder }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: '0.73rem', opacity: 0.75, fontWeight: 700 }}>
              TỔNG TÀI XẾ ĐỊNH DANH
            </span>
            <Users size={18} color="#10b981" />
          </div>
          <div style={{ fontSize: '1.65rem', fontWeight: 800, marginTop: 4, color: '#10b981' }}>
            {driverKpi.total} <span style={{ fontSize: '0.9rem', fontWeight: 600 }}>tài xế</span>
          </div>
          <div style={{ fontSize: '0.72rem', opacity: 0.75, marginTop: 4 }}>
            {driverKpi.fcCount} Bằng FC đầu kéo • Điểm TB ★ {driverKpi.avgRating}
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
            <span style={{ fontSize: '0.73rem', color: '#38bdf8', fontWeight: 700 }}>
              ĐANG CHẠY CHUYẾN (ON TRIP)
            </span>
            <Navigation size={18} color="#38bdf8" />
          </div>
          <div style={{ fontSize: '1.65rem', fontWeight: 800, marginTop: 4, color: '#38bdf8' }}>
            {driverKpi.onTrip} <span style={{ fontSize: '0.9rem', fontWeight: 600 }}>tài xế</span>
          </div>
          <div style={{ fontSize: '0.72rem', color: '#38bdf8', marginTop: 4, fontWeight: 600 }}>
            ● Đang bám lộ trình xanh &amp; phát tín hiệu GPS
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
            <span style={{ fontSize: '0.73rem', color: '#10b981', fontWeight: 700 }}>
              SẴN SÀNG NHẬN CONTAINER
            </span>
            <BadgeCheck size={18} color="#10b981" />
          </div>
          <div style={{ fontSize: '1.65rem', fontWeight: 800, marginTop: 4, color: '#10b981' }}>
            {driverKpi.available}{' '}
            <span style={{ fontSize: '0.9rem', fontWeight: 600 }}>tài xế</span>
          </div>
          <div style={{ fontSize: '0.72rem', color: '#10b981', marginTop: 4, fontWeight: 600 }}>
            ✓ Đã đạt Pre-Trip 6 điểm • Chờ gán chuyến
          </div>
        </div>

        <div style={{ padding: 16, borderRadius: 16, background: cardBg, border: cardBorder }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: '0.73rem', opacity: 0.75, fontWeight: 700 }}>
              NGHỈ BÙ CA / HOS AN TOÀN
            </span>
            <Clock size={18} color="#f59e0b" />
          </div>
          <div style={{ fontSize: '1.65rem', fontWeight: 800, marginTop: 4, color: '#f59e0b' }}>
            {driverKpi.inactive} <span style={{ fontSize: '0.9rem', fontWeight: 600 }}>tài xế</span>
          </div>
          <div style={{ fontSize: '0.72rem', opacity: 0.75, marginTop: 4 }}>
            Tuân thủ chuẩn HOS &le; 4h liên tục / 10h ngày
          </div>
        </div>
      </div>

      {/* Filter & Search Toolbar */}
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
        <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
          {[
            { id: 'ALL', label: `Tất Cả (${driverKpi.total})` },
            { id: 'ON_TRIP', label: `Đang Chạy Chuyến (${driverKpi.onTrip})` },
            { id: 'AVAILABLE', label: `Sẵn Sàng (${driverKpi.available})` },
            { id: 'INACTIVE', label: `Nghỉ Ca / HOS (${driverKpi.inactive})` }
          ].map((tab) => {
            const active = driverStatusFilter === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => setDriverStatusFilter(tab.id)}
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

        <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', alignItems: 'center' }}>
          <select
            value={driverLicenseFilter}
            onChange={(e) => setDriverLicenseFilter(e.target.value)}
            style={{
              padding: '7px 12px',
              borderRadius: 10,
              background: isDark ? '#0f172a' : '#f8fafc',
              border: '1px solid rgba(148, 163, 184, 0.3)',
              color: 'inherit',
              fontSize: '0.78rem'
            }}
          >
            <option value="ALL">Tất cả hạng GPLX</option>
            <option value="FC">GPLX Hạng FC (Đầu kéo Cont)</option>
            <option value="C">GPLX Hạng C (Xe tải nặng)</option>
          </select>

          <SearchToolbar
            value={driverSearch}
            onChange={setDriverSearch}
            label="Tìm tài xế"
            placeholder="Tên, mã tài xế, điện thoại hoặc biển số…"
            totalCount={driverScopedList.length}
            matchedCount={filteredDrivers.length}
          />
        </div>
      </div>

      {/* Grab-Style 2-Column Driver Directory Cards */}
      <Pagination {...driverPage} label="tài xế doanh nghiệp" />
      {filteredDrivers.length === 0 ? (
        <div
          style={{
            padding: '44px 20px',
            textAlign: 'center',
            borderRadius: 20,
            background: subtleBg,
            border: '1px dashed rgba(148, 163, 184, 0.3)'
          }}
        >
          <Users size={36} color="#10b981" style={{ opacity: 0.65, marginBottom: 10 }} />
          <h3 style={{ fontSize: '1.06rem', fontWeight: 800, marginBottom: 6 }}>
            Không tìm thấy tài xế phù hợp
          </h3>
          <p style={{ fontSize: '0.82rem', opacity: 0.75, marginBottom: 14 }}>
            Hãy thử đổi bộ lọc trạng thái, hạng GPLX hoặc xóa từ khóa tìm kiếm.
          </p>
          <button
            type="button"
            onClick={() => {
              setDriverStatusFilter('ALL');
              setDriverLicenseFilter('ALL');
              setDriverSearch('');
            }}
            className="lp-btn lp-btn--ghost lp-btn--sm"
          >
            Đặt Lại Bộ Lọc
          </button>
        </div>
      ) : (
        <div
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(min(100%, 320px), 1fr))',
            gap: 18
          }}
        >
          {filteredDrivers.map((drv) => {
            const isDriving = drv.liveStatus === 'ON_TRIP';
            const isAvailable = drv.liveStatus === 'AVAILABLE';
            const hosPct = Math.min(100, Math.round(((drv.hosContinuousMin || 0) / 240) * 100));
            const maskedCccd = drv.nationalId
              ? `${drv.nationalId.slice(0, 9)} ••••`
              : '0790 8800 ••••';

            return (
              <div
                key={drv.id || drv.driverCode}
                style={{
                  borderRadius: 20,
                  overflow: 'hidden',
                  background: cardBg,
                  border: isDriving
                    ? '1.5px solid rgba(56, 189, 248, 0.45)'
                    : isAvailable
                      ? '1px solid rgba(16, 185, 129, 0.35)'
                      : cardBorder,
                  boxShadow: isDark
                    ? '0 10px 26px rgba(0,0,0,0.32)'
                    : '0 4px 20px rgba(15, 23, 42, 0.05)',
                  display: 'grid'
                }}
              >
                {/* Card Header: Grab-style Portrait + Identity & Status */}
                <div
                  style={{
                    padding: '18px 20px 14px',
                    background: isDark
                      ? 'linear-gradient(135deg, rgba(6, 78, 59, 0.3), rgba(15, 23, 42, 0.5))'
                      : 'linear-gradient(135deg, #ecfdf5 0%, #f8fafc 100%)',
                    borderBottom: '1px solid rgba(148, 163, 184, 0.14)',
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'flex-start',
                    gap: 12,
                    flexWrap: 'wrap'
                  }}
                >
                  <div style={{ display: 'flex', alignItems: 'center', gap: 14 }}>
                    <GrabDriverAvatar name={drv.fullName} status={drv.liveStatus} size={62} />
                    <div>
                      <div
                        style={{ display: 'flex', alignItems: 'center', gap: 7, flexWrap: 'wrap' }}
                      >
                        <h3 style={{ fontSize: '1.08rem', fontWeight: 800, margin: 0 }}>
                          {drv.fullName}
                        </h3>
                        <span
                          style={{
                            fontSize: '0.68rem',
                            fontWeight: 800,
                            padding: '2px 7px',
                            borderRadius: 6,
                            background: '#059669',
                            color: '#ffffff'
                          }}
                        >
                          HẠNG {drv.licenseClass || 'FC'}
                        </span>
                      </div>
                      <div style={{ fontSize: '0.74rem', opacity: 0.78, marginTop: 3 }}>
                        Mã nhân sự: <code>{drv.driverCode}</code> • {drv.experienceYears || 7} năm
                        kinh nghiệm
                      </div>
                      <div style={{ fontSize: '0.73rem', opacity: 0.78, marginTop: 2 }}>
                        Khu vực: <strong>{drv.hometown || 'TP. Hồ Chí Minh'}</strong>
                      </div>
                    </div>
                  </div>

                  <div
                    style={{
                      display: 'flex',
                      flexDirection: 'column',
                      alignItems: 'flex-end',
                      gap: 6
                    }}
                  >
                    <span
                      style={{
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 6,
                        padding: '4px 11px',
                        borderRadius: 999,
                        fontSize: '0.72rem',
                        fontWeight: 800,
                        background: isDriving
                          ? 'rgba(56, 189, 248, 0.18)'
                          : isAvailable
                            ? 'rgba(16, 185, 129, 0.18)'
                            : 'rgba(148, 163, 184, 0.2)',
                        color: isDriving ? '#38bdf8' : isAvailable ? '#10b981' : '#94a3b8',
                        border: isDriving
                          ? '1px solid rgba(56, 189, 248, 0.4)'
                          : isAvailable
                            ? '1px solid rgba(16, 185, 129, 0.4)'
                            : '1px solid rgba(148, 163, 184, 0.3)'
                      }}
                    >
                      ● {isDriving ? 'ĐANG CHẠY CHUYẾN' : isAvailable ? 'SẴN SÀNG' : 'ĐANG NGHỈ CA'}
                    </span>
                    <span
                      style={{
                        fontSize: '0.68rem',
                        fontWeight: 700,
                        color: drv.preTripPassed ? '#10b981' : '#f59e0b'
                      }}
                    >
                      {drv.preTripPassed ? '✓ Pre-Trip 6/6 Đạt' : '○ Chờ kiểm định đầu ca'}
                    </span>
                  </div>
                </div>

                {/* Card Body: Grab Metrics Strip + Personal Info + HOS + Container Assignment */}
                <div style={{ padding: '16px 20px', display: 'grid', gap: 14 }}>
                  {/* 4 Grab-Style Metric Cells */}
                  <div
                    style={{
                      display: 'grid',
                      gridTemplateColumns: 'repeat(4, 1fr)',
                      gap: 8,
                      padding: '10px 12px',
                      borderRadius: 12,
                      background: subtleBg,
                      border: '1px solid rgba(148, 163, 184, 0.16)',
                      textAlign: 'center'
                    }}
                  >
                    <div>
                      <div style={{ fontSize: '0.65rem', opacity: 0.7, fontWeight: 700 }}>
                        ĐÁNH GIÁ
                      </div>
                      <div
                        style={{
                          fontSize: '0.92rem',
                          fontWeight: 800,
                          color: '#f59e0b',
                          marginTop: 2
                        }}
                      >
                        ★ {Number(drv.rating || 4.95).toFixed(2)}
                      </div>
                    </div>
                    <div>
                      <div style={{ fontSize: '0.65rem', opacity: 0.7, fontWeight: 700 }}>
                        CHUYẾN
                      </div>
                      <div style={{ fontSize: '0.92rem', fontWeight: 800, marginTop: 2 }}>
                        {drv.totalTrips || 240}
                      </div>
                    </div>
                    <div>
                      <div style={{ fontSize: '0.65rem', opacity: 0.7, fontWeight: 700 }}>
                        ĐÚNG GIỜ
                      </div>
                      <div
                        style={{
                          fontSize: '0.92rem',
                          fontWeight: 800,
                          color: '#10b981',
                          marginTop: 2
                        }}
                      >
                        {drv.onTimeRate || 99.1}%
                      </div>
                    </div>
                    <div>
                      <div style={{ fontSize: '0.65rem', opacity: 0.7, fontWeight: 700 }}>
                        ECO-SCORE
                      </div>
                      <div
                        style={{
                          fontSize: '0.92rem',
                          fontWeight: 800,
                          color: '#38bdf8',
                          marginTop: 2
                        }}
                      >
                        {drv.ecoScore || 95}/100
                      </div>
                    </div>
                  </div>

                  {/* Personal & License Details Grid */}
                  <div
                    style={{
                      display: 'grid',
                      gridTemplateColumns: 'repeat(2, minmax(0, 1fr))',
                      gap: '8px 14px',
                      fontSize: '0.76rem'
                    }}
                  >
                    <div
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: 6
                      }}
                    >
                      <span style={{ opacity: 0.72 }}>SĐT trực tiếp:</span>
                      <span
                        style={{
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 5,
                          fontWeight: 800,
                          color: '#10b981'
                        }}
                      >
                        {drv.phone}
                        <button
                          type="button"
                          onClick={() => handleCopyPhone(drv.phone)}
                          title="Sao chép số điện thoại"
                          style={{
                            background: 'transparent',
                            border: 'none',
                            color: 'inherit',
                            cursor: 'pointer',
                            padding: 1
                          }}
                        >
                          {copiedPhone === drv.phone ? <Check size={12} /> : <Copy size={12} />}
                        </button>
                      </span>
                    </div>

                    <div
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: 6
                      }}
                    >
                      <span style={{ opacity: 0.72 }}>CCCD định danh:</span>
                      <strong>{maskedCccd}</strong>
                    </div>

                    <div
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: 6
                      }}
                    >
                      <span style={{ opacity: 0.72 }}>Số GPLX:</span>
                      <code>{drv.licenseNumber || '7901-8842-9012'}</code>
                    </div>

                    <div
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        justifyContent: 'space-between',
                        gap: 6
                      }}
                    >
                      <span style={{ opacity: 0.72 }}>Hạn GPLX:</span>
                      <strong>{drv.licenseExpiryDate || '31/12/2030'}</strong>
                    </div>
                  </div>

                  {/* HOS Driving Hours Meter */}
                  <div
                    style={{
                      padding: '9px 12px',
                      borderRadius: 10,
                      background: subtleBg,
                      border: '1px solid rgba(148, 163, 184, 0.16)'
                    }}
                  >
                    <div
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        fontSize: '0.71rem',
                        fontWeight: 700,
                        marginBottom: 5
                      }}
                    >
                      <span>Thời gian lái liên tục (Chuẩn HOS &le; 4h)</span>
                      <span style={{ color: hosPct > 80 ? '#f59e0b' : '#10b981' }}>
                        {drv.hosContinuousMin || 0} / 240 phút ({drv.hosDailyMin || 0}p trong ngày)
                      </span>
                    </div>
                    <div
                      style={{
                        height: 6,
                        borderRadius: 999,
                        background: 'rgba(148, 163, 184, 0.22)',
                        overflow: 'hidden'
                      }}
                    >
                      <div
                        style={{
                          width: `${hosPct}%`,
                          height: '100%',
                          background:
                            hosPct > 80 ? '#f59e0b' : 'linear-gradient(90deg, #10b981, #38bdf8)',
                          borderRadius: 999
                        }}
                      />
                    </div>
                  </div>

                  {/* Current Assigned Vehicle / Container Box */}
                  <div
                    style={{
                      padding: '10px 13px',
                      borderRadius: 12,
                      background: isDriving ? 'rgba(56, 189, 248, 0.09)' : subtleBg,
                      border: isDriving
                        ? '1px solid rgba(56, 189, 248, 0.3)'
                        : '1px solid rgba(148, 163, 184, 0.18)',
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      flexWrap: 'wrap',
                      gap: 8,
                      fontSize: '0.75rem'
                    }}
                  >
                    <div>
                      <div style={{ fontWeight: 800 }}>
                        Xe: <span style={{ color: '#38bdf8' }}>{drv.assignedVehiclePlate}</span>
                        {drv.assignedContainerCode && (
                          <>
                            {' '}
                            • Cont:{' '}
                            <span style={{ color: '#10b981' }}>{drv.assignedContainerCode}</span>
                          </>
                        )}
                      </div>
                      <div style={{ opacity: 0.78, marginTop: 2 }}>
                        {drv.currentRoute}
                        {isDriving &&
                          drv.liveSpeedKmh > 0 &&
                          ` • ${drv.liveSpeedKmh} km/h (${Math.round(drv.liveProgressPct)}%)`}
                      </div>
                    </div>

                    {drv.assignedShipmentCode && (
                      <button
                        type="button"
                        onClick={() => {
                          setSelectedCode(drv.assignedShipmentCode);
                          setActiveTab('tracking');
                        }}
                        style={{
                          padding: '5px 10px',
                          borderRadius: 8,
                          border: '1px solid rgba(56, 189, 248, 0.4)',
                          background: 'rgba(56, 189, 248, 0.14)',
                          color: '#38bdf8',
                          fontSize: '0.71rem',
                          fontWeight: 700,
                          cursor: 'pointer',
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 4
                        }}
                      >
                        <Navigation size={12} /> Theo Dõi 3D
                      </button>
                    )}
                  </div>

                  {/* Full Operational Action Strip */}
                  <div
                    style={{
                      display: 'flex',
                      flexWrap: 'wrap',
                      gap: 8,
                      paddingTop: 6,
                      borderTop: '1px solid rgba(148, 163, 184, 0.14)'
                    }}
                  >
                    <button
                      type="button"
                      onClick={() => {
                        setShowFullCccd(false);
                        setSelectedDriverModal(drv);
                      }}
                      style={{
                        padding: '7px 12px',
                        borderRadius: 9,
                        border: '1px solid #059669',
                        background: 'linear-gradient(135deg, #10b981, #059669)',
                        color: '#ffffff',
                        fontSize: '0.74rem',
                        fontWeight: 700,
                        cursor: 'pointer',
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 5
                      }}
                    >
                      <User size={13} /> Hồ Sơ Grab
                    </button>

                    <a
                      href={`tel:${(drv.phone || '').replace(/\s+/g, '')}`}
                      style={{
                        padding: '7px 11px',
                        borderRadius: 9,
                        border: '1px solid rgba(16, 185, 129, 0.35)',
                        background: 'rgba(16, 185, 129, 0.1)',
                        color: '#10b981',
                        fontSize: '0.74rem',
                        fontWeight: 700,
                        textDecoration: 'none',
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 5
                      }}
                    >
                      <PhoneCall size={13} /> Gọi Ngay
                    </a>

                    <button
                      type="button"
                      onClick={() => openDriverChat(drv.driverCode)}
                      style={{
                        padding: '7px 11px',
                        borderRadius: 9,
                        border: '1px solid rgba(16, 185, 129, 0.35)',
                        background: isDark ? 'rgba(16, 185, 129, 0.14)' : '#ecfdf5',
                        color: '#059669',
                        fontSize: '0.74rem',
                        fontWeight: 700,
                        cursor: 'pointer',
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 5
                      }}
                    >
                      <MessageSquare size={13} /> Chat Grab
                    </button>

                    <button
                      type="button"
                      onClick={() => setAssignModalDriver(drv)}
                      style={{
                        padding: '7px 11px',
                        borderRadius: 9,
                        border: '1px solid rgba(56, 189, 248, 0.38)',
                        background: 'rgba(56, 189, 248, 0.1)',
                        color: '#38bdf8',
                        fontSize: '0.74rem',
                        fontWeight: 700,
                        cursor: 'pointer',
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 5
                      }}
                    >
                      <Box size={13} /> Gán Container
                    </button>

                    {!isDriving && (
                      <button
                        type="button"
                        onClick={() =>
                          handleToggleDriverStatus(drv, isAvailable ? 'INACTIVE' : 'AVAILABLE')
                        }
                        style={{
                          marginLeft: 'auto',
                          padding: '7px 11px',
                          borderRadius: 9,
                          border: '1px solid rgba(245, 158, 11, 0.35)',
                          background: 'rgba(245, 158, 11, 0.1)',
                          color: '#f59e0b',
                          fontSize: '0.73rem',
                          fontWeight: 700,
                          cursor: 'pointer'
                        }}
                      >
                        {isAvailable ? 'Chuyển Nghỉ Ca' : 'Bật Sẵn Sàng'}
                      </button>
                    )}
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
