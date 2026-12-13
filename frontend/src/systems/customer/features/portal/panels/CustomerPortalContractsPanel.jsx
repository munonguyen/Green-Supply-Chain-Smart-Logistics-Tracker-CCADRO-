import Pagination from '../../../../../shared/components/pagination/Pagination';
import React from 'react';
import {
  CheckCircle2,
  CreditCard,
  FileSignature,
  FileText,
  Gauge,
  PlusCircle,
  Receipt,
  RefreshCw,
  RotateCcw,
  ShieldCheck,
  Trash2
} from 'lucide-react';
import { CONTRACT_STATUS_META } from '../../../../../utils/paymentSync';
import SearchToolbar from '../../../../../shared/components/search/SearchToolbar';

export default function CustomerPortalContractsPanel({
  contractNotice,
  contractSummary,
  masterMsaContract,
  cardBg,
  cardBorder,
  isDark,
  handleOpenContractForItem,
  handleCreateMsaContract,
  subtleBg,
  customerContracts,
  setContractFilter,
  contractFilter,
  contractSearch,
  setContractSearch,
  contractTypeFiltered,
  filteredContracts,
  showDeletedContracts,
  setShowDeletedContracts,
  deletedContractsCount,
  syncContractsFromDb,
  allShipments,
  handleSignContract,
  user,
  isContractSoftDeleted,
  openPaymentForOrder,
  handleRestoreContract,
  handleSoftDeleteContract,
  contractPage
}) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
      {contractNotice && (
        <div
          style={{
            padding: '12px 16px',
            borderRadius: 12,
            background: 'rgba(16, 185, 129, 0.14)',
            border: '1px solid rgba(16, 185, 129, 0.42)',
            color: '#10b981',
            fontSize: '0.84rem',
            fontWeight: 700,
            display: 'flex',
            alignItems: 'center',
            gap: 8
          }}
        >
          <CheckCircle2 size={16} /> {contractNotice}
        </div>
      )}

      {/* Bento 4-KPI Legal & SLA Summary Strip */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(215px, 1fr))',
          gap: 14
        }}
      >
        {[
          {
            label: 'Hạn Mức Net-30 Khả Dụng',
            value: `${contractSummary.msaRemainVnd.toLocaleString('vi-VN')} ₫`,
            sub: `Đã dùng ${contractSummary.msaUsedPct}% / ${contractSummary.msaLimitVnd.toLocaleString('vi-VN')} ₫`,
            accent: '#38bdf8',
            icon: ShieldCheck
          },
          {
            label: 'Hợp Đồng Đang Hiệu Lực',
            value: `${contractSummary.activeCount} Hợp Đồng`,
            sub: `${contractSummary.draftCount} dự thảo chờ ký • ${contractSummary.settledCount} đã ePOD`,
            accent: '#10b981',
            icon: FileSignature
          },
          {
            label: 'Khấu Trừ Vi Phạm SLA',
            value:
              contractSummary.totalPenaltyVnd > 0
                ? `-${contractSummary.totalPenaltyVnd.toLocaleString('vi-VN')} ₫`
                : '0 ₫ (100% Đạt)',
            sub: `Cam kết OTIF ≥ ${masterMsaContract?.slaOnTimeRatePct ?? 98.5}% • Nhiệt độ ±${masterMsaContract?.slaMaxTempDeviationC ?? 2.0}°C`,
            accent: contractSummary.totalPenaltyVnd > 0 ? '#f59e0b' : '#10b981',
            icon: Gauge
          },
          {
            label: 'Tổng Giá Trị Chuyến Đối Soát',
            value: `${contractSummary.totalSpotSettlementVnd.toLocaleString('vi-VN')} ₫`,
            sub: `${contractSummary.totalCount} hồ sơ MSA & Phụ lục chuyến`,
            accent: '#34d399',
            icon: Receipt
          }
        ].map((kpi) => {
          const KpiIcon = kpi.icon;
          return (
            <div
              key={kpi.label}
              style={{
                padding: '16px 18px',
                borderRadius: 16,
                background: cardBg,
                border: cardBorder,
                borderTop: `3px solid ${kpi.accent}`,
                display: 'flex',
                flexDirection: 'column',
                gap: 6
              }}
            >
              <div
                style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}
              >
                <span style={{ fontSize: '0.73rem', fontWeight: 700, opacity: 0.72 }}>
                  {kpi.label}
                </span>
                <span
                  style={{
                    width: 28,
                    height: 28,
                    borderRadius: 8,
                    background: `${kpi.accent}1f`,
                    color: kpi.accent,
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center'
                  }}
                >
                  <KpiIcon size={15} />
                </span>
              </div>
              <div
                style={{
                  fontSize: '1.22rem',
                  fontWeight: 900,
                  color: kpi.accent,
                  fontVariantNumeric: 'tabular-nums',
                  letterSpacing: '-0.02em'
                }}
              >
                {kpi.value}
              </div>
              <div style={{ fontSize: '0.72rem', opacity: 0.72 }}>{kpi.sub}</div>
            </div>
          );
        })}
      </div>

      {/* Master MSA Executive Legal Card */}
      <div
        style={{
          padding: 22,
          borderRadius: 20,
          background: isDark
            ? 'linear-gradient(135deg, rgba(16,185,129,0.12), rgba(14,165,233,0.08))'
            : 'linear-gradient(135deg, rgba(16,185,129,0.08), rgba(14,165,233,0.05))',
          border: '1px solid rgba(16, 185, 129, 0.34)',
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(min(100%, 280px), 1fr))',
          gap: 18,
          alignItems: 'center'
        }}
      >
        <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
          <div
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: 6,
              fontSize: '0.7rem',
              fontWeight: 800,
              textTransform: 'uppercase',
              letterSpacing: '0.06em',
              color: '#10b981'
            }}
          >
            <ShieldCheck size={14} /> HỢP ĐỒNG NGUYÊN TẮC B2B (MASTER SERVICE AGREEMENT)
          </div>
          <h2 style={{ fontSize: '1.24rem', fontWeight: 900, margin: 0, letterSpacing: '-0.02em' }}>
            {masterMsaContract
              ? `${masterMsaContract.contractNumber} • ${masterMsaContract.customerName}`
              : 'Chưa Kích Hoạt Hợp Đồng Khung B2B Net-30'}
          </h2>
          <p style={{ fontSize: '0.8rem', opacity: 0.8, margin: 0, lineHeight: 1.5 }}>
            {masterMsaContract
              ? masterMsaContract.corridorScope ||
                'Toàn tuyến Miền Nam & ĐBSCL • Ưu đãi cước xanh EV 5%, LNG 3%'
              : 'Khởi tạo hợp đồng khung để mở khóa thanh toán công nợ cuối kỳ Net-30 lên tới 500 triệu VNĐ.'}
          </p>

          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            {[
              `OTIF ≥ ${masterMsaContract?.slaOnTimeRatePct ?? 98.5}%`,
              `Nhiệt độ ±${masterMsaContract?.slaMaxTempDeviationC ?? 2.0}°C`,
              `Phạt SLA ${masterMsaContract?.slaPenaltyPctPerBreach ?? 5}%/sự cố`,
              'ISO 14083 & GLEC v3'
            ].map((chip) => (
              <span
                key={chip}
                style={{
                  fontSize: '0.7rem',
                  fontWeight: 700,
                  padding: '3px 9px',
                  borderRadius: 999,
                  background: cardBg,
                  border: cardBorder
                }}
              >
                {chip}
              </span>
            ))}
          </div>

          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginTop: 4 }}>
            {masterMsaContract && (
              <button
                type="button"
                onClick={() => handleOpenContractForItem(masterMsaContract)}
                className="lp-btn lp-btn--ghost lp-btn--sm"
              >
                <FileText size={14} /> Xem Hồ Sơ &amp; Timeline
              </button>
            )}
            {import.meta.env.VITE_DEMO_MODE === 'true' && (
              <button
                type="button"
                onClick={() => handleCreateMsaContract(true)}
                className="lp-btn lp-btn--primary lp-btn--sm"
              >
                <PlusCircle size={14} />{' '}
                {masterMsaContract ? 'Cấp Hợp Đồng Khung Mới' : 'Khởi Tạo & Ký Số MSA'}
              </button>
            )}
            <button
              type="button"
              onClick={() => handleCreateMsaContract(false)}
              className="lp-btn lp-btn--ghost lp-btn--sm"
              title="Tạo bản dự thảo để kiểm thử luồng nộp hồ sơ thẩm định"
            >
              <FileSignature size={14} /> Tạo Dự Thảo Chờ Ký
            </button>
          </div>
        </div>

        {/* Right: Net-30 Credit Meter Box */}
        {masterMsaContract &&
          (() => {
            const limitVnd = Number(masterMsaContract.creditLimitVnd || 500000000);
            const usedVnd = Number(masterMsaContract.usedCreditVnd || 0);
            const remainVnd = Math.max(0, limitVnd - usedVnd);
            const usedPct =
              limitVnd > 0 ? Math.min(100, Math.round((usedVnd / limitVnd) * 100)) : 0;
            const barColor = usedPct >= 85 ? '#ef4444' : usedPct >= 60 ? '#f59e0b' : '#10b981';

            return (
              <div
                style={{
                  padding: 18,
                  borderRadius: 16,
                  background: cardBg,
                  border: cardBorder,
                  display: 'flex',
                  flexDirection: 'column',
                  gap: 10
                }}
              >
                <div
                  style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}
                >
                  <span
                    style={{
                      fontSize: '0.75rem',
                      fontWeight: 800,
                      textTransform: 'uppercase',
                      letterSpacing: '0.04em'
                    }}
                  >
                    Hạn Mức Tín Dụng Net-30
                  </span>
                  <span
                    style={{
                      fontSize: '0.71rem',
                      fontWeight: 800,
                      padding: '2px 9px',
                      borderRadius: 999,
                      background: `${barColor}20`,
                      color: barColor
                    }}
                  >
                    Đã dùng {usedPct}%
                  </span>
                </div>

                <div
                  style={{
                    width: '100%',
                    height: 10,
                    borderRadius: 999,
                    background: subtleBg,
                    overflow: 'hidden',
                    position: 'relative'
                  }}
                >
                  <div
                    style={{
                      width: `${usedPct}%`,
                      height: '100%',
                      background: barColor,
                      transition: 'width 0.35s ease'
                    }}
                  />
                </div>

                <div
                  style={{
                    display: 'grid',
                    gridTemplateColumns: '1fr 1fr',
                    gap: 10,
                    fontSize: '0.76rem',
                    fontVariantNumeric: 'tabular-nums'
                  }}
                >
                  <div>
                    <div style={{ opacity: 0.7 }}>Dư nợ Net-30 hiện tại</div>
                    <strong style={{ fontSize: '0.96rem', color: barColor }}>
                      {usedVnd.toLocaleString('vi-VN')} ₫
                    </strong>
                  </div>
                  <div style={{ textAlign: 'right' }}>
                    <div style={{ opacity: 0.7 }}>Hạn mức khả dụng</div>
                    <strong style={{ fontSize: '0.96rem', color: '#10b981' }}>
                      {remainVnd.toLocaleString('vi-VN')} ₫
                    </strong>
                  </div>
                </div>

                <div
                  style={{
                    paddingTop: 8,
                    borderTop: '1px dashed rgba(148,163,184,0.22)',
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    gap: 8,
                    fontSize: '0.72rem',
                    opacity: 0.8
                  }}
                >
                  <span>Dấu nộp hồ sơ thẩm định:</span>
                  <code
                    style={{
                      fontWeight: 700,
                      color: masterMsaContract.customerSignatureHash ? '#10b981' : '#f59e0b'
                    }}
                  >
                    {masterMsaContract.customerSignatureHash
                      ? `${masterMsaContract.customerSignatureHash.slice(0, 22)}...`
                      : 'CHỜ KÝ KÍCH HOẠT'}
                  </code>
                </div>
              </div>
            );
          })()}
      </div>

      {/* Filter & Search Toolbar + Ledger Table Card */}
      <div
        style={{
          padding: 22,
          borderRadius: 20,
          background: cardBg,
          border: cardBorder,
          display: 'flex',
          flexDirection: 'column',
          gap: 16
        }}
      >
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            flexWrap: 'wrap',
            gap: 12
          }}
        >
          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
            {[
              { id: 'ALL', label: `Tất Cả (${customerContracts.length})` },
              { id: 'MASTER_MSA', label: 'Hợp Đồng Khung MSA' },
              { id: 'SPOT_TRIP', label: 'Phụ Lục Chuyến' },
              { id: 'SIGNED_ACTIVE', label: `Đang Hiệu Lực (${contractSummary.activeCount})` },
              { id: 'SETTLED', label: `Đã Nghiệm Thu (${contractSummary.settledCount})` },
              { id: 'DRAFT', label: `Dự Thảo (${contractSummary.draftCount})` }
            ].map((f) => (
              <button
                key={f.id}
                type="button"
                onClick={() => setContractFilter(f.id)}
                style={{
                  padding: '6px 12px',
                  borderRadius: 999,
                  border:
                    contractFilter === f.id
                      ? '1.5px solid #10b981'
                      : '1px solid rgba(148,163,184,0.26)',
                  background: contractFilter === f.id ? 'rgba(16, 185, 129, 0.16)' : subtleBg,
                  color: contractFilter === f.id ? '#10b981' : 'inherit',
                  fontSize: '0.75rem',
                  fontWeight: 700,
                  cursor: 'pointer'
                }}
              >
                {f.label}
              </button>
            ))}
          </div>

          <div style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}>
            <SearchToolbar
              value={contractSearch}
              onChange={setContractSearch}
              label="Tìm hợp đồng"
              placeholder="Mã hợp đồng, mã chuyến hoặc tuyến…"
              totalCount={contractTypeFiltered.length}
              matchedCount={filteredContracts.length}
              showDeleted={showDeletedContracts}
              onToggleDeleted={() => setShowDeletedContracts((prev) => !prev)}
              deletedCount={deletedContractsCount}
            />
            <button
              type="button"
              onClick={syncContractsFromDb}
              className="lp-btn lp-btn--ghost lp-btn--sm"
              title="Đồng bộ danh sách hợp đồng"
            >
              <RefreshCw size={14} /> Đồng Bộ
            </button>
          </div>
        </div>

        {/* Enterprise Contracts Table */}
        <div style={{ overflowX: 'auto' }}>
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.8rem' }}>
            <thead>
              <tr
                style={{
                  textAlign: 'left',
                  borderBottom: '1px solid rgba(148,163,184,0.24)',
                  background: subtleBg
                }}
              >
                <th
                  style={{
                    padding: '12px 14px',
                    fontSize: '0.72rem',
                    textTransform: 'uppercase',
                    letterSpacing: '0.04em'
                  }}
                >
                  Mã Hợp Đồng &amp; Loại
                </th>
                <th
                  style={{
                    padding: '12px 14px',
                    fontSize: '0.72rem',
                    textTransform: 'uppercase',
                    letterSpacing: '0.04em'
                  }}
                >
                  Chuyến Hàng &amp; Hành Lang
                </th>
                <th
                  style={{
                    padding: '12px 14px',
                    fontSize: '0.72rem',
                    textTransform: 'uppercase',
                    letterSpacing: '0.04em'
                  }}
                >
                  Cam Kết SLA &amp; Giảm Trừ
                </th>
                <th
                  style={{
                    padding: '12px 14px',
                    fontSize: '0.72rem',
                    textTransform: 'uppercase',
                    letterSpacing: '0.04em'
                  }}
                >
                  Giá Trị Đối Soát
                </th>
                <th
                  style={{
                    padding: '12px 14px',
                    fontSize: '0.72rem',
                    textTransform: 'uppercase',
                    letterSpacing: '0.04em'
                  }}
                >
                  Trạng Thái &amp; SHA-256
                </th>
                <th
                  style={{
                    padding: '12px 14px',
                    textAlign: 'right',
                    fontSize: '0.72rem',
                    textTransform: 'uppercase',
                    letterSpacing: '0.04em'
                  }}
                >
                  Thao Tác
                </th>
              </tr>
            </thead>
            <tbody>
              {filteredContracts.length === 0 ? (
                <tr>
                  <td colSpan={6} style={{ padding: 32, textAlign: 'center', opacity: 0.72 }}>
                    Không tìm thấy hợp đồng nào phù hợp với bộ lọc hiện tại.
                  </td>
                </tr>
              ) : (
                filteredContracts.map((ctr) => {
                  const statusMeta = CONTRACT_STATUS_META[ctr.contractStatus] || {
                    label: ctr.contractStatus,
                    color: '#94a3b8',
                    bg: 'rgba(148,163,184,0.16)'
                  };
                  const penaltyVnd = Number(ctr.slaPenaltyDeductionVnd || 0);
                  const finalAmountVnd = Number(
                    ctr.finalSettlementVnd ??
                      Math.max(0, Number(ctr.contractValueVnd || 0) - penaltyVnd)
                  );
                  const linkedOrder = ctr.shipmentCode
                    ? allShipments.find((s) => s.shipmentCode === ctr.shipmentCode) || {
                        shipmentCode: ctr.shipmentCode,
                        customerId: ctr.customerId,
                        customerName: ctr.customerName,
                        estimatedCostVnd: finalAmountVnd || ctr.contractValueVnd
                      }
                    : null;
                  const isMsaRow = ctr.contractType === 'MASTER_MSA';

                  return (
                    <tr
                      key={ctr.contractNumber}
                      style={{ borderBottom: '1px solid rgba(148,163,184,0.14)' }}
                    >
                      <td style={{ padding: '13px 14px', verticalAlign: 'top' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                          <code style={{ fontWeight: 800, color: '#10b981', fontSize: '0.82rem' }}>
                            {ctr.contractNumber}
                          </code>
                          <span
                            style={{
                              fontSize: '0.64rem',
                              fontWeight: 800,
                              padding: '1px 6px',
                              borderRadius: 6,
                              background: isMsaRow
                                ? 'rgba(56,189,248,0.16)'
                                : 'rgba(16,185,129,0.14)',
                              color: isMsaRow ? '#38bdf8' : '#10b981'
                            }}
                          >
                            {isMsaRow ? 'MSA' : 'SPOT'}
                          </span>
                        </div>
                        <div style={{ fontSize: '0.72rem', opacity: 0.74, marginTop: 3 }}>
                          Điều khoản: <strong>{ctr.paymentTerms || 'PREPAID'}</strong>
                        </div>
                      </td>

                      <td style={{ padding: '13px 14px', verticalAlign: 'top', maxWidth: 265 }}>
                        <div
                          style={{
                            fontWeight: 700,
                            color: ctr.shipmentCode ? 'inherit' : '#38bdf8'
                          }}
                        >
                          {ctr.shipmentCode || 'Toàn hệ thống B2B'}
                        </div>
                        <div style={{ fontSize: '0.73rem', opacity: 0.78, marginTop: 2 }}>
                          {ctr.corridorScope || 'Tuyến logistics xanh CCADRO'}
                        </div>
                        {(ctr.containerCode || ctr.vehicleType) && (
                          <div style={{ fontSize: '0.7rem', opacity: 0.65, marginTop: 2 }}>
                            {ctr.containerCode ? `${ctr.containerCode} • ` : ''}
                            {ctr.vehicleType || ''}
                          </div>
                        )}
                      </td>

                      <td style={{ padding: '13px 14px', verticalAlign: 'top' }}>
                        <div style={{ fontSize: '0.76rem' }}>
                          OTIF ≥ {ctr.slaOnTimeRatePct ?? 98.5}% • ΔT ≤{' '}
                          {ctr.slaMaxTempDeviationC ?? 2.0}°C
                        </div>
                        {penaltyVnd > 0 ? (
                          <span
                            style={{
                              display: 'inline-block',
                              marginTop: 4,
                              padding: '2px 8px',
                              borderRadius: 999,
                              background: 'rgba(245, 158, 11, 0.16)',
                              color: '#f59e0b',
                              fontSize: '0.7rem',
                              fontWeight: 800,
                              fontVariantNumeric: 'tabular-nums'
                            }}
                          >
                            Vi phạm SLA (-{penaltyVnd.toLocaleString('vi-VN')} ₫)
                          </span>
                        ) : (
                          <span
                            style={{
                              display: 'inline-block',
                              marginTop: 4,
                              padding: '2px 8px',
                              borderRadius: 999,
                              background: 'rgba(16, 185, 129, 0.14)',
                              color: '#10b981',
                              fontSize: '0.7rem',
                              fontWeight: 700
                            }}
                          >
                            Đạt chuẩn SLA 100%
                          </span>
                        )}
                      </td>

                      <td
                        style={{
                          padding: '13px 14px',
                          verticalAlign: 'top',
                          fontVariantNumeric: 'tabular-nums'
                        }}
                      >
                        <div style={{ fontWeight: 900, fontSize: '0.86rem' }}>
                          {isMsaRow
                            ? `${Number(ctr.creditLimitVnd || 500000000).toLocaleString('vi-VN')} ₫`
                            : `${finalAmountVnd.toLocaleString('vi-VN')} ₫`}
                        </div>
                        {isMsaRow ? (
                          <div style={{ fontSize: '0.71rem', opacity: 0.72, marginTop: 2 }}>
                            Đang dùng: {Number(ctr.usedCreditVnd || 0).toLocaleString('vi-VN')} ₫
                          </div>
                        ) : (
                          penaltyVnd > 0 && (
                            <div
                              style={{
                                fontSize: '0.71rem',
                                opacity: 0.68,
                                textDecoration: 'line-through',
                                marginTop: 2
                              }}
                            >
                              Gốc: {Number(ctr.contractValueVnd || 0).toLocaleString('vi-VN')} ₫
                            </div>
                          )
                        )}
                      </td>

                      <td style={{ padding: '13px 14px', verticalAlign: 'top' }}>
                        <span
                          style={{
                            display: 'inline-block',
                            padding: '3px 9px',
                            borderRadius: 999,
                            fontSize: '0.7rem',
                            fontWeight: 800,
                            background: statusMeta.bg,
                            color: statusMeta.color,
                            whiteSpace: 'nowrap'
                          }}
                        >
                          {statusMeta.label}
                        </span>
                        <div style={{ fontSize: '0.68rem', opacity: 0.72, marginTop: 5 }}>
                          {ctr.customerSignatureHash ? (
                            <code>{ctr.customerSignatureHash.slice(0, 18)}...</code>
                          ) : (
                            <span style={{ color: '#f59e0b', fontWeight: 700 }}>
                              Chờ nộp hồ sơ thẩm định
                            </span>
                          )}
                        </div>
                      </td>

                      <td
                        style={{
                          padding: '13px 14px',
                          verticalAlign: 'top',
                          textAlign: 'right'
                        }}
                      >
                        <div
                          style={{
                            display: 'inline-flex',
                            gap: 6,
                            flexWrap: 'wrap',
                            justifyContent: 'flex-end'
                          }}
                        >
                          <button
                            type="button"
                            onClick={() => handleOpenContractForItem(ctr)}
                            className="lp-btn lp-btn--ghost lp-btn--sm"
                          >
                            <FileText size={13} /> Chi Tiết SLA
                          </button>
                          {ctr.contractStatus === 'DRAFT' && (
                            <button
                              type="button"
                              onClick={() =>
                                handleSignContract(ctr.contractNumber, {
                                  signedByUsername: user?.username || 'customer',
                                  notes: 'Chủ hàng nộp hồ sơ thẩm định kích hoạt hợp đồng'
                                })
                              }
                              className="lp-btn lp-btn--primary lp-btn--sm"
                            >
                              <FileSignature size={13} /> Ký SHA-256
                            </button>
                          )}
                          {!isMsaRow && linkedOrder && !isContractSoftDeleted(ctr) && (
                            <button
                              type="button"
                              onClick={() => openPaymentForOrder(linkedOrder)}
                              className="lp-btn lp-btn--ghost lp-btn--sm"
                              style={{
                                color: '#10b981',
                                borderColor: 'rgba(16,185,129,0.45)'
                              }}
                            >
                              <CreditCard size={13} /> Thanh Toán
                            </button>
                          )}
                          {isContractSoftDeleted(ctr) ? (
                            <button
                              type="button"
                              onClick={() => handleRestoreContract(ctr)}
                              title="Khôi phục hợp đồng"
                              className="lp-btn lp-btn--ghost lp-btn--sm"
                              style={{
                                color: '#10b981',
                                borderColor: 'rgba(16,185,129,0.45)'
                              }}
                            >
                              <RotateCcw size={13} /> Khôi phục
                            </button>
                          ) : (
                            <button
                              type="button"
                              onClick={() => handleSoftDeleteContract(ctr)}
                              title="Xóa mềm hợp đồng (chuyển vào Thùng rác)"
                              className="lp-btn lp-btn--ghost lp-btn--sm"
                              style={{
                                color: '#f87171',
                                borderColor: 'rgba(239,68,68,0.35)'
                              }}
                            >
                              <Trash2 size={13} />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
          <Pagination {...contractPage} label="hợp đồng" />
        </div>
      </div>
    </div>
  );
}
