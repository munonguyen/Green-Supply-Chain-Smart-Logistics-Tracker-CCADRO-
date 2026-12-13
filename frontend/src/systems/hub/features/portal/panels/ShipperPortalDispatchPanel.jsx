import React from 'react';
import { Camera, Clock, MapPin, Navigation, RotateCcw, Snowflake, Trash2 } from 'lucide-react';
import SearchToolbar from '../../../../../shared/components/search/SearchToolbar';
import ShipperAvatar from '../../shippers/ShipperAvatar';
import ShipperFieldCockpit from '../../cockpit/ShipperFieldCockpit';
import { DISPATCH_STATUS_META } from '../shipperPortalModel';

export default function ShipperPortalDispatchPanel({
  demoIdentity,
  isHubShipper,
  selectedShipperFilter,
  remoteSummary,
  activeHub,
  activeShipperProfile,
  shippers,
  hubShippers,
  cockpitRouteItems,
  canUpdateDeliveryPod,
  isReadOnlyAuditor,
  isDark,
  handleChangeShiftStatus,
  handleBatchPickupScan,
  handleScanSingleCode,
  handleUpdateItemStatus,
  handleCheckInStopArrival,
  setPhotoPodModalItem,
  handleReportNdrException,
  handleRetryNdrDelivery,
  handleLogCall,
  handleScanHubReturn,
  handleCheckInShift,
  handleEndShift,
  cardBg,
  cardBorder,
  setSelectedShipperFilter,
  subtleBg,
  manifestItems,
  textPrimary,
  textMuted,
  selectShipperTab,
  setDispatchStatusFilter,
  dispatchStatusFilter,
  searchQuery,
  setSearchQuery,
  activeOrDeletedManifestItems,
  enrichedManifestItems,
  showDeletedManifest,
  setShowDeletedManifest,
  deletedManifestCount,
  handleRestoreManifestItem,
  handleSoftDeleteManifestItem,
  handleManualAssignShipper,
  canIngestAndDispatch,
  handleIngestManifestToHub,
  setZoomedPhotoItem
}) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      {/* SPX Express / GrabDriver Field Cockpit: Shift Toggle, Barcode Batch Scan, Multi-Stop Map & Next-Stop Card */}
      {(demoIdentity || isHubShipper || selectedShipperFilter !== 'ALL') && (
        <ShipperFieldCockpit
          workspaceSummary={!demoIdentity ? remoteSummary : null}
          activeHub={activeHub}
          activeShipper={
            activeShipperProfile ||
            shippers.find((s) => s.shipperCode === selectedShipperFilter) ||
            hubShippers[0] ||
            null
          }
          items={cockpitRouteItems}
          isHubShipper={isHubShipper}
          canAct={canUpdateDeliveryPod && !isReadOnlyAuditor}
          isDark={isDark}
          onChangeShiftStatus={handleChangeShiftStatus}
          onBatchPickupScan={handleBatchPickupScan}
          onScanSingleCode={handleScanSingleCode}
          onStartItemDelivery={(it) => handleUpdateItemStatus(it, 'OUT_FOR_DELIVERY')}
          onCheckInStopArrival={handleCheckInStopArrival}
          onOpenPhotoPod={(it) => setPhotoPodModalItem(it)}
          onReportNdrException={handleReportNdrException}
          onRetryNdrDelivery={handleRetryNdrDelivery}
          onLogCall={handleLogCall}
          onScanHubReturn={handleScanHubReturn}
          onCheckInShift={handleCheckInShift}
          onEndShift={handleEndShift}
        />
      )}

      {/* Horizontal Strip of Assigned Local Shippers in this Hub (Manager / Auditor View Only) */}
      {!isHubShipper && (
        <section
          style={{
            background: cardBg,
            border: cardBorder,
            borderRadius: 16,
            padding: '16px 20px'
          }}
        >
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: 10,
              marginBottom: 12
            }}
          >
            <div>
              <div
                style={{
                  fontSize: '0.7rem',
                  fontWeight: 800,
                  color: '#059669',
                  textTransform: 'uppercase',
                  letterSpacing: '0.06em'
                }}
              >
                ĐỘI NGŨ SHIPPER TRỰC THUỘC {activeHub?.hubCode} ({hubShippers.length} SHIPPER)
              </div>
              <div style={{ fontSize: '0.92rem', fontWeight: 800, marginTop: 2 }}>
                Vị trí được phân công của từng Shipper quanh Trụ sở (Nhấn vào Shipper để lọc đơn)
              </div>
            </div>

            {selectedShipperFilter !== 'ALL' && (
              <button
                type="button"
                onClick={() => setSelectedShipperFilter('ALL')}
                style={{
                  padding: '5px 11px',
                  borderRadius: 8,
                  border: cardBorder,
                  background: subtleBg,
                  color: '#059669',
                  fontSize: '0.75rem',
                  fontWeight: 800,
                  cursor: 'pointer'
                }}
              >
                Hiển thị tất cả Shipper ({hubShippers.length})
              </button>
            )}
          </div>

          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fit, minmax(310px, 1fr))',
              gap: 12
            }}
          >
            {hubShippers.map((shipper) => {
              const assignedItems = manifestItems.filter(
                (m) => m.assignedShipperCode === shipper.shipperCode
              );
              const isSelected = selectedShipperFilter === shipper.shipperCode;
              const verified = shipper.kycStatus === 'VERIFIED';
              return (
                <div
                  key={shipper.shipperCode}
                  onClick={() => setSelectedShipperFilter(isSelected ? 'ALL' : shipper.shipperCode)}
                  style={{
                    padding: '14px 16px',
                    borderRadius: 13,
                    border: isSelected ? '2px solid #10b981' : cardBorder,
                    background: isSelected
                      ? isDark
                        ? 'rgba(16, 185, 129, 0.12)'
                        : 'rgba(16, 185, 129, 0.06)'
                      : subtleBg,
                    cursor: 'pointer',
                    transition: 'all 0.16s ease',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: 7
                  }}
                >
                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      gap: 8
                    }}
                  >
                    <div style={{ display: 'flex', alignItems: 'center', gap: 9, minWidth: 0 }}>
                      <ShipperAvatar shipper={shipper} size={36} showBadge />
                      <span
                        style={{
                          fontWeight: 800,
                          fontSize: '0.92rem',
                          color: textPrimary,
                          whiteSpace: 'nowrap',
                          overflow: 'hidden',
                          textOverflow: 'ellipsis'
                        }}
                      >
                        {shipper.fullName}
                      </span>
                    </div>
                    <span
                      style={{
                        fontSize: '0.68rem',
                        fontWeight: 800,
                        padding: '2px 8px',
                        borderRadius: 6,
                        background: 'rgba(16, 185, 129, 0.15)',
                        color: '#059669',
                        flexShrink: 0
                      }}
                    >
                      {shipper.shipperCode}
                    </span>
                  </div>

                  <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', alignItems: 'center' }}>
                    <span
                      style={{
                        fontSize: '0.68rem',
                        fontWeight: 800,
                        padding: '2px 8px',
                        borderRadius: 999,
                        background: shipper.coldChainCapable
                          ? 'rgba(2, 132, 199, 0.14)'
                          : 'rgba(100, 116, 139, 0.14)',
                        color: shipper.coldChainCapable ? '#0284c7' : textMuted
                      }}
                    >
                      {shipper.coldChainCapable ? '❄ Xe Bảo Ôn Lạnh' : 'Xe Hàng Khô'}
                    </span>
                    <span
                      style={{
                        fontSize: '0.68rem',
                        fontWeight: 800,
                        padding: '2px 8px',
                        borderRadius: 999,
                        background: verified
                          ? 'rgba(16, 185, 129, 0.14)'
                          : 'rgba(245, 158, 11, 0.15)',
                        color: verified ? '#059669' : '#d97706'
                      }}
                    >
                      {verified ? '✓ Đã xác thực eKYC' : 'Chờ duyệt eKYC'}
                    </span>
                    <span style={{ fontSize: '0.7rem', color: textMuted, fontWeight: 650 }}>
                      {shipper.vehiclePlate} · Hạng {shipper.driverLicenseClass || 'B2'}
                    </span>
                  </div>

                  <div
                    style={{
                      fontSize: '0.76rem',
                      fontWeight: 700,
                      color: '#059669',
                      display: 'flex',
                      alignItems: 'center',
                      gap: 5
                    }}
                  >
                    <MapPin size={13} style={{ flexShrink: 0 }} />
                    <span>{shipper.assignedZoneName}</span>
                  </div>

                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      fontSize: '0.72rem',
                      color: textMuted,
                      paddingTop: 4,
                      borderTop: `1px dashed ${isDark ? 'rgba(148,163,184,0.18)' : '#cbd5e1'}`
                    }}
                  >
                    <span>
                      {assignedItems.length} kiện · ★ {shipper.rating} · OTD{' '}
                      {shipper.onTimeRatePct ?? 98.5}%
                    </span>
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        selectShipperTab('shippers');
                      }}
                      style={{
                        border: 'none',
                        background: 'transparent',
                        color: '#059669',
                        fontSize: '0.73rem',
                        fontWeight: 800,
                        cursor: 'pointer',
                        padding: 0
                      }}
                    >
                      Hồ sơ xác thực →
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        </section>
      )}

      {/* Cargo Manifest Dispatch List & Filter Toolbar */}
      <section
        style={{
          background: cardBg,
          border: cardBorder,
          borderRadius: 16,
          padding: '18px 20px'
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
                fontSize: '0.7rem',
                fontWeight: 800,
                color: '#0284c7',
                textTransform: 'uppercase',
                letterSpacing: '0.06em'
              }}
            >
              {isHubShipper
                ? 'DANH SÁCH VẬN ĐƠN PHÂN CÔNG THEO TUYẾN GIAO HÀNG'
                : 'DANH MỤC HÀNG HÓA TỪ CONTAINER & PHÂN CÔNG SHIPPER GẦN NHẤT'}
            </div>
            <div style={{ fontSize: '0.95rem', fontWeight: 800, marginTop: 2 }}>
              {isHubShipper
                ? 'Kiểm tra phiếu gửi, điều kiện chuỗi lạnh, khung giờ cam kết SLA và xác thực Ảnh POD tại điểm giao'
                : 'So sánh khoảng cách từ điểm giao của từng món hàng tới vị trí phân công của các Shipper'}
            </div>
          </div>

          {/* Filter Pills + Search */}
          <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
            <div
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: 4,
                padding: 3,
                borderRadius: 9,
                background: subtleBg,
                border: cardBorder
              }}
            >
              {[
                { id: 'ALL', label: 'Tất cả' },
                ...(!isHubShipper
                  ? [
                      { id: 'IN_CONTAINER', label: 'Trong Container' },
                      { id: 'SYNCED_TO_HUB', label: 'Đã sang Trụ sở' }
                    ]
                  : []),
                {
                  id: 'ASSIGNED_TO_SHIPPER',
                  label: isHubShipper ? 'Chờ lấy tại Hub' : 'Đã chia Shipper'
                },
                { id: 'OUT_FOR_DELIVERY', label: 'Đang đi giao' },
                { id: 'NDR_RESCHEDULED', label: 'Giữ On-Hold' },
                { id: 'RETURN_PENDING', label: 'Chờ hoàn Hub' },
                { id: 'RETURNED_TO_HUB', label: 'Đã trả kho' },
                { id: 'DELIVERED_POD', label: 'Đã giao POD' }
              ].map((f) => (
                <button
                  key={f.id}
                  type="button"
                  onClick={() => setDispatchStatusFilter(f.id)}
                  style={{
                    padding: '5px 10px',
                    borderRadius: 7,
                    border: 'none',
                    background:
                      dispatchStatusFilter === f.id ? 'rgba(16, 185, 129, 0.18)' : 'transparent',
                    color: dispatchStatusFilter === f.id ? '#059669' : textMuted,
                    fontSize: '0.73rem',
                    fontWeight: 700,
                    cursor: 'pointer'
                  }}
                >
                  {f.label}
                </button>
              ))}
            </div>

            <SearchToolbar
              value={searchQuery}
              onChange={setSearchQuery}
              label="Tìm hàng hóa"
              placeholder="Mã kiện, hàng hóa, người nhận hoặc shipper…"
              totalCount={activeOrDeletedManifestItems.length}
              matchedCount={enrichedManifestItems.length}
              showDeleted={showDeletedManifest}
              onToggleDeleted={() => setShowDeletedManifest((prev) => !prev)}
              deletedCount={deletedManifestCount}
            />
          </div>
        </div>

        {/* Clean Structured Cards for each Manifest Cargo Item */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          {enrichedManifestItems.map((item) => {
            const statusMeta =
              DISPATCH_STATUS_META[item.dispatchStatus] || DISPATCH_STATUS_META.IN_CONTAINER;

            return (
              <div
                key={item.itemCode}
                data-testid={`manifest-item-${item.itemCode}`}
                style={{
                  padding: '16px 18px',
                  borderRadius: 14,
                  background: subtleBg,
                  border: cardBorder
                }}
              >
                {/* Header row of the item */}
                <div
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    flexWrap: 'wrap',
                    gap: 10,
                    paddingBottom: 12,
                    borderBottom: cardBorder
                  }}
                >
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                    <span
                      style={{
                        fontSize: '0.74rem',
                        fontWeight: 800,
                        padding: '3px 9px',
                        borderRadius: 7,
                        background: 'rgba(2, 132, 199, 0.14)',
                        color: '#0284c7'
                      }}
                    >
                      {item.itemCode}
                    </span>
                    <span style={{ fontSize: '0.94rem', fontWeight: 800 }}>{item.cargoName}</span>
                    {item.requiresColdChain && (
                      <span
                        style={{
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 4,
                          fontSize: '0.7rem',
                          fontWeight: 700,
                          padding: '2px 8px',
                          borderRadius: 999,
                          background: 'rgba(2, 132, 199, 0.14)',
                          color: '#0284c7'
                        }}
                      >
                        <Snowflake size={12} /> Chuỗi lạnh ({item.requiredTempC}°C)
                      </span>
                    )}
                  </div>

                  <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                    <span
                      style={{
                        fontSize: '0.73rem',
                        fontWeight: 800,
                        padding: '4px 11px',
                        borderRadius: 999,
                        color: statusMeta.color,
                        background: statusMeta.bg
                      }}
                    >
                      {statusMeta.label}
                    </span>
                    {(item.deliveryAttemptCount || 1) > 1 &&
                      item.dispatchStatus !== 'DELIVERED_POD' && (
                        <span
                          style={{
                            fontSize: '0.68rem',
                            fontWeight: 800,
                            padding: '3px 8px',
                            borderRadius: 999,
                            background:
                              (item.deliveryAttemptCount || 1) >= (item.maxDeliveryAttempts || 3)
                                ? 'rgba(239, 68, 68, 0.15)'
                                : 'rgba(245, 158, 11, 0.15)',
                            color:
                              (item.deliveryAttemptCount || 1) >= (item.maxDeliveryAttempts || 3)
                                ? '#dc2626'
                                : '#d97706'
                          }}
                        >
                          Lần phát {item.deliveryAttemptCount || 1}/{item.maxDeliveryAttempts || 3}
                        </span>
                      )}
                    {canUpdateDeliveryPod &&
                      (item.isDeleted ? (
                        <button
                          type="button"
                          onClick={() => handleRestoreManifestItem(item.itemCode)}
                          title="Khôi phục kiện hàng"
                          style={{
                            padding: '4px 9px',
                            borderRadius: 8,
                            border: '1px solid rgba(16, 185, 129, 0.4)',
                            background: 'rgba(16, 185, 129, 0.14)',
                            color: '#10b981',
                            fontSize: '0.72rem',
                            fontWeight: 700,
                            cursor: 'pointer',
                            display: 'inline-flex',
                            alignItems: 'center',
                            gap: 4
                          }}
                        >
                          <RotateCcw size={12} /> Khôi phục
                        </button>
                      ) : (
                        <button
                          type="button"
                          onClick={() => handleSoftDeleteManifestItem(item.itemCode)}
                          title="Xóa mềm kiện hàng (chuyển vào Thùng rác)"
                          style={{
                            padding: '4px 7px',
                            borderRadius: 8,
                            border: '1px solid rgba(239, 68, 68, 0.35)',
                            background: 'rgba(239, 68, 68, 0.1)',
                            color: '#f87171',
                            cursor: 'pointer',
                            display: 'inline-flex',
                            alignItems: 'center'
                          }}
                        >
                          <Trash2 size={12} />
                        </button>
                      ))}
                  </div>
                </div>

                {/* Middle 2-Column Layout: Left (Delivery Point Info) | Right (3 Shipper Distance Cards) */}
                <div
                  style={{
                    marginTop: 12,
                    display: 'grid',
                    gridTemplateColumns: 'repeat(auto-fit, minmax(min(100%, 260px), 1fr))',
                    gap: 14,
                    alignItems: 'center'
                  }}
                >
                  {/* Sender & Receiver & Delivery Point Details */}
                  <div
                    style={{
                      padding: '10px 12px',
                      borderRadius: 11,
                      background: cardBg,
                      border: cardBorder,
                      fontSize: '0.77rem',
                      display: 'flex',
                      flexDirection: 'column',
                      gap: 7
                    }}
                  >
                    <div
                      style={{
                        paddingBottom: 6,
                        borderBottom: cardBorder
                      }}
                    >
                      <div style={{ fontSize: '0.66rem', fontWeight: 800, color: '#0284c7' }}>
                        NGƯỜI GỬI • {item.senderPhone || '1900 6868'}
                      </div>
                      <div style={{ fontWeight: 700, marginTop: 1 }}>{item.senderName}</div>
                      <div style={{ fontSize: '0.71rem', color: textMuted }}>
                        {item.senderAddress}
                      </div>
                    </div>

                    <div>
                      <div style={{ fontSize: '0.66rem', fontWeight: 800, color: textMuted }}>
                        NGƯỜI NHẬN & ĐỊA ĐIỂM GIAO ({item.parcelCount} kiện • {item.weightKg} kg)
                      </div>
                      <div style={{ fontWeight: 800, marginTop: 2 }}>
                        {item.consigneeName} • {item.consigneePhone}
                      </div>
                      <div style={{ fontSize: '0.72rem', color: textMuted, marginTop: 2 }}>
                        {item.deliveryAddress}
                      </div>
                      <div
                        style={{
                          fontSize: '0.71rem',
                          fontWeight: 700,
                          color: '#059669',
                          marginTop: 4
                        }}
                      >
                        Phạm vi: {item.deliveryZoneName} • GPS ({item.deliveryLat.toFixed(4)},
                        {item.deliveryLng.toFixed(4)})
                      </div>
                    </div>
                  </div>

                  {/* Right Column: SPX Waybill SLA Box for Field Shipper OR 3-Shipper Proximity Matrix for Manager */}
                  {isHubShipper ? (
                    <div
                      style={{
                        padding: '11px 13px',
                        borderRadius: 11,
                        background: cardBg,
                        border: cardBorder,
                        fontSize: '0.76rem',
                        display: 'grid',
                        gap: 8
                      }}
                    >
                      <div
                        style={{
                          fontSize: '0.68rem',
                          fontWeight: 800,
                          color: '#059669',
                          display: 'flex',
                          alignItems: 'center',
                          justifyContent: 'space-between',
                          gap: 6
                        }}
                      >
                        <span>
                          <Navigation size={12} style={{ verticalAlign: '-2px', marginRight: 4 }} />
                          PHIẾU ĐIỀU VẬN &amp; CAM KẾT KHUNG GIỜ GIAO HÀNG
                        </span>
                        <span style={{ color: '#d97706' }}>
                          <Clock size={12} style={{ verticalAlign: '-2px', marginRight: 3 }} />
                          {item.slaWindow || 'Giao trong ca trực'}
                        </span>
                      </div>
                      <div
                        style={{
                          display: 'grid',
                          gridTemplateColumns: 'repeat(2, minmax(0, 1fr))',
                          gap: 8
                        }}
                      >
                        <div
                          style={{
                            padding: '7px 9px',
                            borderRadius: 8,
                            background: subtleBg,
                            border: cardBorder
                          }}
                        >
                          <div style={{ fontSize: '0.66rem', color: textMuted, fontWeight: 700 }}>
                            CỰ LY TỪ CHỐT TRỰC
                          </div>
                          <div style={{ fontWeight: 800, color: '#059669', marginTop: 2 }}>
                            {item.proximityDistanceKm != null
                              ? `${item.proximityDistanceKm} km`
                              : 'Nội khu Trụ sở'}
                          </div>
                        </div>
                        <div
                          style={{
                            padding: '7px 9px',
                            borderRadius: 8,
                            background: subtleBg,
                            border: cardBorder
                          }}
                        >
                          <div style={{ fontSize: '0.66rem', color: textMuted, fontWeight: 700 }}>
                            CHẾ ĐỘ BẢO QUẢN
                          </div>
                          <div
                            style={{
                              fontWeight: 800,
                              color: item.requiresColdChain ? '#0284c7' : textPrimary,
                              marginTop: 2
                            }}
                          >
                            {item.requiresColdChain
                              ? `Thùng lạnh ${item.requiredTempC}°C`
                              : 'Hàng khô tiêu chuẩn'}
                          </div>
                        </div>
                      </div>
                      <div style={{ fontSize: '0.71rem', color: textMuted }}>
                        <strong>Quy chuẩn bàn giao:</strong> Kiểm đếm đủ {item.parcelCount} kiện (
                        {item.weightKg} kg), chụp rõ tem<code>{item.itemCode}</code> trước khi bấm
                        Hoàn tất POD.
                      </div>
                    </div>
                  ) : (
                    <div>
                      <div
                        style={{
                          fontSize: '0.7rem',
                          fontWeight: 800,
                          color: textMuted,
                          marginBottom: 6,
                          display: 'flex',
                          alignItems: 'center',
                          gap: 5
                        }}
                      >
                        <Navigation size={12} color="#059669" />
                        KHOẢNG CÁCH TỪ ĐIỂM GIAO TỚI VỊ TRÍ ĐƯỢC PHÂN CÔNG CỦA TỪNG SHIPPER:
                      </div>
                      <div
                        style={{
                          display: 'grid',
                          gridTemplateColumns: 'repeat(auto-fit, minmax(195px, 1fr))',
                          gap: 8
                        }}
                      >
                        {item.shipperCandidates.map((cand, idx) => {
                          const isAssigned = item.assignedShipperCode === cand.shipperCode;
                          const isClosest = idx === 0;
                          return (
                            <div
                              key={cand.shipperCode}
                              onClick={() => handleManualAssignShipper(item, cand.shipperCode)}
                              style={{
                                padding: '8px 10px',
                                borderRadius: 10,
                                border: isAssigned
                                  ? '2px solid #059669'
                                  : isClosest
                                    ? '1px solid rgba(2, 132, 199, 0.45)'
                                    : cardBorder,
                                background: isAssigned ? 'rgba(16, 185, 129, 0.12)' : cardBg,
                                cursor: 'pointer'
                              }}
                            >
                              <div
                                style={{
                                  display: 'flex',
                                  justifyContent: 'space-between',
                                  alignItems: 'center',
                                  fontSize: '0.76rem'
                                }}
                              >
                                <span style={{ fontWeight: 800 }}>{cand.fullName}</span>
                                <span
                                  style={{
                                    fontWeight: 800,
                                    padding: '1px 6px',
                                    borderRadius: 6,
                                    background:
                                      cand.distanceKm < 0.5
                                        ? 'rgba(16, 185, 129, 0.18)'
                                        : 'rgba(100, 116, 139, 0.14)',
                                    color: cand.distanceKm < 0.5 ? '#059669' : textPrimary,
                                    fontSize: '0.7rem'
                                  }}
                                >
                                  {cand.distanceKm.toFixed(2)} km
                                </span>
                              </div>
                              <div
                                style={{
                                  fontSize: '0.68rem',
                                  color: textMuted,
                                  marginTop: 2,
                                  whiteSpace: 'nowrap',
                                  overflow: 'hidden',
                                  textOverflow: 'ellipsis'
                                }}
                              >
                                {cand.assignedZoneName}
                              </div>
                              <div
                                style={{
                                  marginTop: 3,
                                  fontSize: '0.68rem',
                                  fontWeight: 800,
                                  color: isAssigned
                                    ? '#059669'
                                    : !cand.coldOk
                                      ? '#ef4444'
                                      : isClosest
                                        ? '#0284c7'
                                        : textMuted
                                }}
                              >
                                {isAssigned
                                  ? '✓ Đã phân công giao'
                                  : !cand.coldOk
                                    ? '⚠ Xe không có thùng lạnh'
                                    : isClosest
                                      ? '★ Gần vị trí phân công nhất'
                                      : 'Cách xa hơn'}
                              </div>
                            </div>
                          );
                        })}
                      </div>
                    </div>
                  )}
                </div>

                {/* Footer row: Assigned Shipper Summary & Action Buttons */}
                <div
                  style={{
                    marginTop: 12,
                    paddingTop: 10,
                    borderTop: cardBorder,
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    flexWrap: 'wrap',
                    gap: 10
                  }}
                >
                  <div style={{ fontSize: '0.78rem' }}>
                    {item.assignedShipperCode ? (
                      <div>
                        <span style={{ color: textMuted }}>Shipper nhận đơn: </span>
                        <strong style={{ color: '#059669' }}>
                          {item.assignedShipperName} ({item.assignedShipperCode})
                        </strong>
                        {item.proximityDistanceKm != null && (
                          <span style={{ color: '#0284c7', fontWeight: 700, marginLeft: 8 }}>
                            • Cách vị trí phân công {item.proximityDistanceKm} km
                          </span>
                        )}
                      </div>
                    ) : (
                      <span style={{ color: '#d97706', fontWeight: 700 }}>
                        Chưa phân công Shipper — Bấm &ldquo;
                        {demoIdentity
                          ? '2. Tự động chia đơn cho Shipper gần vị trí nhất'
                          : '2. Giao dải mã cho Shipper'}
                        &rdquo; trên thanh công cụ
                      </span>
                    )}
                  </div>

                  <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                    {canIngestAndDispatch && item.dispatchStatus === 'IN_CONTAINER' && (
                      <button
                        type="button"
                        onClick={() => handleIngestManifestToHub(item.containerCode)}
                        style={{
                          padding: '6px 12px',
                          borderRadius: 8,
                          border: '1px solid rgba(217, 119, 6, 0.4)',
                          background: 'rgba(245, 158, 11, 0.14)',
                          color: '#d97706',
                          fontSize: '0.74rem',
                          fontWeight: 800,
                          cursor: 'pointer'
                        }}
                      >
                        Gửi sang Trụ sở
                      </button>
                    )}

                    {canIngestAndDispatch &&
                      (item.dispatchStatus === 'IN_CONTAINER' ||
                        item.dispatchStatus === 'SYNCED_TO_HUB') &&
                      item.recommendedShipper && (
                        <button
                          type="button"
                          onClick={() =>
                            handleManualAssignShipper(item, item.recommendedShipper.shipperCode)
                          }
                          style={{
                            padding: '6px 12px',
                            borderRadius: 8,
                            border: 'none',
                            background: 'linear-gradient(135deg, #10b981, #059669)',
                            color: '#fff',
                            fontSize: '0.74rem',
                            fontWeight: 800,
                            cursor: 'pointer'
                          }}
                        >
                          Gán ngay {item.recommendedShipper.fullName} (
                          {item.recommendedShipper.distanceKm.toFixed(2)} km)
                        </button>
                      )}

                    {canUpdateDeliveryPod && item.dispatchStatus === 'ASSIGNED_TO_SHIPPER' && (
                      <button
                        type="button"
                        onClick={() => handleUpdateItemStatus(item, 'OUT_FOR_DELIVERY')}
                        style={{
                          padding: '6px 12px',
                          borderRadius: 8,
                          border: '1px solid rgba(2, 132, 199, 0.45)',
                          background: 'rgba(2, 132, 199, 0.14)',
                          color: '#0284c7',
                          fontSize: '0.74rem',
                          fontWeight: 800,
                          cursor: 'pointer'
                        }}
                      >
                        Quét nhận tại Hub & Xuất phát đi giao
                      </button>
                    )}

                    {canUpdateDeliveryPod && item.dispatchStatus === 'OUT_FOR_DELIVERY' && (
                      <button
                        type="button"
                        data-testid={`btn-open-pod-${item.itemCode}`}
                        onClick={() => {
                          handleCheckInStopArrival(item);
                          setPhotoPodModalItem(item);
                        }}
                        style={{
                          padding: '6px 12px',
                          borderRadius: 8,
                          border: '1px solid rgba(16, 185, 129, 0.45)',
                          background: 'rgba(16, 185, 129, 0.16)',
                          color: '#059669',
                          fontSize: '0.74rem',
                          fontWeight: 800,
                          cursor: 'pointer',
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: 5
                        }}
                      >
                        <Camera size={13} /> Chụp Ảnh POD & Hoàn tất giao
                      </button>
                    )}

                    {canUpdateDeliveryPod && item.dispatchStatus === 'NDR_RESCHEDULED' && (
                      <button
                        type="button"
                        onClick={() => handleRetryNdrDelivery(item)}
                        style={{
                          padding: '6px 12px',
                          borderRadius: 8,
                          border: '1px solid rgba(220, 38, 38, 0.4)',
                          background: 'rgba(239, 68, 68, 0.12)',
                          color: '#dc2626',
                          fontSize: '0.74rem',
                          fontWeight: 800,
                          cursor: 'pointer'
                        }}
                      >
                        Giao lại trong ca
                      </button>
                    )}

                    {isReadOnlyAuditor && (
                      <span
                        data-testid={`auditor-readonly-pill-${item.itemCode}`}
                        style={{
                          padding: '5px 10px',
                          borderRadius: 8,
                          background: 'rgba(245, 158, 11, 0.14)',
                          color: '#d97706',
                          fontSize: '0.72rem',
                          fontWeight: 800
                        }}
                      >
                        Chế độ Thanh tra Chỉ đọc
                      </span>
                    )}
                  </div>
                </div>

                {/* Tracking Timeline + Photo POD Proof Strip */}
                <div
                  style={{
                    marginTop: 10,
                    paddingTop: 10,
                    borderTop: cardBorder,
                    display: 'grid',
                    gridTemplateColumns: item.proofImageUrl
                      ? 'repeat(auto-fit, minmax(min(100%, 210px), 1fr))'
                      : 'minmax(0, 1fr)',
                    gap: 12,
                    alignItems: 'center'
                  }}
                >
                  <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
                    <div style={{ fontSize: '0.67rem', fontWeight: 800, color: textMuted }}>
                      LỊCH SỬ TRACKING KIỆN HÀNG ({item.itemCode})
                    </div>
                    <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                      {(item.trackingTimeline || []).map((step, sIdx) => (
                        <span
                          key={`${item.itemCode}-trk-${sIdx}`}
                          style={{
                            fontSize: '0.69rem',
                            padding: '3px 8px',
                            borderRadius: 7,
                            background: cardBg,
                            border: cardBorder,
                            color: step.status === 'DELIVERED_POD' ? '#059669' : textPrimary
                          }}
                        >
                          <strong>{step.time}</strong> • {step.note}
                        </span>
                      ))}
                    </div>
                  </div>

                  {item.proofImageUrl && (
                    <div
                      onClick={() => setZoomedPhotoItem(item)}
                      title="Nhấn để phóng to ảnh xác thực POD"
                      style={{
                        padding: 6,
                        borderRadius: 10,
                        background: cardBg,
                        border: '1px solid rgba(16, 185, 129, 0.4)',
                        cursor: 'pointer',
                        display: 'flex',
                        alignItems: 'center',
                        gap: 8
                      }}
                    >
                      <img
                        src={item.proofImageUrl}
                        alt={`POD ${item.itemCode}`}
                        style={{
                          width: 56,
                          height: 44,
                          borderRadius: 6,
                          objectFit: 'cover',
                          flexShrink: 0
                        }}
                      />
                      <div style={{ minWidth: 0 }}>
                        <div style={{ fontSize: '0.68rem', fontWeight: 800, color: '#059669' }}>
                          ✓ Đã có Ảnh POD
                        </div>
                        <div
                          style={{
                            fontSize: '0.67rem',
                            color: textMuted,
                            whiteSpace: 'nowrap',
                            overflow: 'hidden',
                            textOverflow: 'ellipsis'
                          }}
                        >
                          {item.recipientPodName || 'Nhấn để xem ảnh'}
                        </div>
                      </div>
                    </div>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      </section>
    </div>
  );
}
