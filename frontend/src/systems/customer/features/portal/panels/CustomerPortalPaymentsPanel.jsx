import Pagination from '../../../../../shared/components/pagination/Pagination';
import React from 'react';
import {
  Building2,
  CheckCircle2,
  Clock,
  Leaf,
  QrCode,
  Receipt,
  RotateCcw,
  Trash2
} from 'lucide-react';
import { PAYMENT_METHODS, PAYMENT_STATUS_META } from '../../../../../utils/paymentSync';
import SearchToolbar from '../../../../../shared/components/search/SearchToolbar';

export default function CustomerPortalPaymentsPanel({
  allowLocalArchive = false,
  paymentNotice,
  paymentSummary,
  cardBg,
  cardBorder,
  paymentSearch,
  setPaymentSearch,
  paymentStatusFiltered,
  filteredPayments,
  showDeletedPayments,
  setShowDeletedPayments,
  deletedPaymentsCount,
  setPaymentStatusFilter,
  paymentStatusFilter,
  subtleBg,
  setPaymentModalState,
  userOwnShipments,
  isPaymentSoftDeleted,
  handleRestorePayment,
  handleSoftDeletePayment,
  paymentPage
}) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 20 }}>
      {paymentNotice && (
        <div
          style={{
            padding: '12px 16px',
            borderRadius: 12,
            background: 'rgba(16, 185, 129, 0.16)',
            border: '1px solid rgba(16, 185, 129, 0.45)',
            color: '#10b981',
            fontSize: '0.84rem',
            fontWeight: 700,
            display: 'flex',
            alignItems: 'center',
            gap: 8
          }}
        >
          <CheckCircle2 size={16} /> {paymentNotice}
        </div>
      )}

      {/* Financial & Green Discount Summary Bento KPIs */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(215px, 1fr))',
          gap: 14
        }}
      >
        {[
          {
            label: 'Tổng Đã Thanh Toán',
            value: `${paymentSummary.totalPaidVnd.toLocaleString('vi-VN')} ₫`,
            sub: `${paymentSummary.paidCount} hóa đơn hoàn tất`,
            color: '#10b981',
            icon: CheckCircle2
          },
          {
            label: 'Chờ Thanh Toán (QR / Thẻ)',
            value: `${paymentSummary.totalPendingVnd.toLocaleString('vi-VN')} ₫`,
            sub: `${paymentSummary.pendingCount} hóa đơn chờ quét mã`,
            color: '#f59e0b',
            icon: Clock
          },
          {
            label: 'Công Nợ Xanh Net-30',
            value: `${paymentSummary.totalNet30Vnd.toLocaleString('vi-VN')} ₫`,
            sub: `${paymentSummary.net30Count} hợp đồng đối soát 30 ngày`,
            color: '#38bdf8',
            icon: Building2
          },
          {
            label: 'Ưu Đãi Cước Xanh ESG Tiết Kiệm',
            value: `-${paymentSummary.totalGreenDiscountVnd.toLocaleString('vi-VN')} ₫`,
            sub: 'Chiết khấu trực tiếp xe điện EV & LNG',
            color: '#34d399',
            icon: Leaf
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
                borderTop: `3px solid ${kpi.color}`,
                display: 'flex',
                flexDirection: 'column',
                gap: 6
              }}
            >
              <div
                style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}
              >
                <span style={{ fontSize: '0.73rem', opacity: 0.72, fontWeight: 700 }}>
                  {kpi.label}
                </span>
                <span
                  style={{
                    width: 28,
                    height: 28,
                    borderRadius: 8,
                    background: `${kpi.color}1f`,
                    color: kpi.color,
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
                  fontSize: '1.26rem',
                  fontWeight: 900,
                  color: kpi.color,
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

      {/* Transactions & Invoices Table */}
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
            flexWrap: 'wrap',
            gap: 12,
            marginBottom: 18
          }}
        >
          <div>
            <div
              style={{
                fontSize: '0.7rem',
                fontWeight: 800,
                color: '#10b981',
                textTransform: 'uppercase',
                letterSpacing: '0.06em'
              }}
            >
              PAYMENT SERVICE (:8088) • HÓA ĐƠN ĐIỆN TỬ VAT &amp; CÔNG NỢ B2B
            </div>
            <h2
              style={{
                fontSize: '1.2rem',
                fontWeight: 900,
                margin: '2px 0 4px',
                letterSpacing: '-0.015em'
              }}
            >
              Sổ Cái Thanh Toán &amp; Hóa Đơn Vận Tải Xanh
            </h2>
            <p style={{ fontSize: '0.8rem', opacity: 0.76, margin: 0 }}>
              Thanh toán qua VietQR Napas 24/7, VNPay-QR, MoMo Business, Thẻ Doanh Nghiệp hoặc đối
              soát Công nợ Xanh Net-30.
            </p>
          </div>

          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
            <SearchToolbar
              value={paymentSearch}
              onChange={setPaymentSearch}
              label="Tìm giao dịch"
              placeholder="Mã giao dịch, hợp đồng hoặc vận đơn…"
              totalCount={paymentStatusFiltered.length}
              matchedCount={filteredPayments.length}
              showDeleted={showDeletedPayments}
              onToggleDeleted={
                allowLocalArchive ? () => setShowDeletedPayments((prev) => !prev) : undefined
              }
              deletedCount={deletedPaymentsCount}
            />

            {[
              { id: 'ALL', label: `Tất cả (${paymentSummary.totalCount})` },
              { id: 'PENDING', label: `Chờ thanh toán (${paymentSummary.pendingCount})` },
              { id: 'PAID', label: `Đã thanh toán (${paymentSummary.paidCount})` },
              { id: 'NET30_CREDIT', label: `Công nợ Net-30 (${paymentSummary.net30Count})` },
              { id: 'REFUNDED', label: 'Đã hoàn tiền' }
            ].map((st) => (
              <button
                key={st.id}
                type="button"
                onClick={() => setPaymentStatusFilter(st.id)}
                style={{
                  padding: '7px 12px',
                  borderRadius: 999,
                  border:
                    paymentStatusFilter === st.id
                      ? '1.5px solid #10b981'
                      : '1px solid rgba(148,163,184,0.25)',
                  background: paymentStatusFilter === st.id ? 'rgba(16,185,129,0.16)' : subtleBg,
                  color: paymentStatusFilter === st.id ? '#10b981' : 'inherit',
                  fontSize: '0.75rem',
                  fontWeight: 700,
                  cursor: 'pointer'
                }}
              >
                {st.label}
              </button>
            ))}
          </div>
        </div>

        {filteredPayments.length === 0 ? (
          <div
            style={{
              padding: '40px 20px',
              textAlign: 'center',
              borderRadius: 16,
              background: subtleBg,
              border: '1px dashed rgba(148,163,184,0.3)'
            }}
          >
            <Receipt size={34} color="#10b981" style={{ opacity: 0.6, marginBottom: 10 }} />
            <h3 style={{ fontSize: '1.02rem', fontWeight: 800, marginBottom: 6 }}>
              Không có giao dịch thanh toán phù hợp
            </h3>
            <p style={{ fontSize: '0.82rem', opacity: 0.75, marginBottom: 14 }}>
              Đặt chuyến xe xanh mới hoặc đổi bộ lọc trạng thái để xem hóa đơn VAT.
            </p>
          </div>
        ) : (
          <div className="table-wrapper">
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '0.82rem' }}>
              <thead>
                <tr style={{ borderBottom: '1px solid rgba(148,163,184,0.24)' }}>
                  <th style={{ padding: '11px 10px' }}>Mã GD / Số Hóa Đơn VAT</th>
                  <th style={{ padding: '11px 10px' }}>Vận Đơn &amp; Tuyến</th>
                  <th style={{ padding: '11px 10px' }}>Phương Thức</th>
                  <th style={{ padding: '11px 10px' }}>Cước &amp; Ưu Đãi ESG</th>
                  <th style={{ padding: '11px 10px' }}>Tổng Thanh Toán (VAT 8%)</th>
                  <th style={{ padding: '11px 10px' }}>Trạng Thái</th>
                  <th style={{ padding: '11px 10px' }}>Thao Tác</th>
                </tr>
              </thead>
              <tbody>
                {filteredPayments.map((pay) => {
                  const meta =
                    PAYMENT_STATUS_META[pay.paymentStatus] || PAYMENT_STATUS_META.PENDING;
                  const methodMeta =
                    PAYMENT_METHODS.find((m) => m.id === pay.paymentMethod) || PAYMENT_METHODS[0];
                  const canPay =
                    pay.paymentStatus === 'PENDING' || pay.paymentStatus === 'NET30_CREDIT';
                  return (
                    <tr
                      key={pay.transactionCode}
                      style={{ borderBottom: '1px solid rgba(148,163,184,0.12)' }}
                    >
                      <td style={{ padding: '12px 10px' }}>
                        <div style={{ fontWeight: 800, color: '#10b981' }}>
                          {pay.transactionCode}
                        </div>
                        <div style={{ fontSize: '0.73rem', opacity: 0.76 }}>
                          {pay.invoiceNumber}
                        </div>
                      </td>
                      <td style={{ padding: '12px 10px' }}>
                        <div style={{ fontWeight: 700 }}>{pay.shipmentCode}</div>
                        <div style={{ fontSize: '0.73rem', opacity: 0.76 }}>
                          {pay.originName} → {pay.destinationName}
                        </div>
                      </td>
                      <td style={{ padding: '12px 10px' }}>
                        <span style={{ fontWeight: 700 }}>{methodMeta.shortLabel}</span>
                        <div style={{ fontSize: '0.7rem', opacity: 0.7 }}>
                          {pay.gatewayReference || 'Chờ đối soát'}
                        </div>
                      </td>
                      <td style={{ padding: '12px 10px' }}>
                        <div>{Number(pay.baseFreightVnd || 0).toLocaleString('vi-VN')} ₫</div>
                        <div style={{ fontSize: '0.72rem', color: '#10b981', fontWeight: 700 }}>
                          ESG: -{Number(pay.greenEsgDiscountVnd || 0).toLocaleString('vi-VN')} ₫
                        </div>
                      </td>
                      <td style={{ padding: '12px 10px', fontWeight: 900, fontSize: '0.88rem' }}>
                        {Number(pay.totalAmountVnd || 0).toLocaleString('vi-VN')} ₫
                      </td>
                      <td style={{ padding: '12px 10px' }}>
                        <span
                          style={{
                            padding: '4px 10px',
                            borderRadius: 999,
                            fontSize: '0.72rem',
                            fontWeight: 800,
                            color: meta.color,
                            background: meta.bg,
                            whiteSpace: 'nowrap'
                          }}
                        >
                          {meta.label}
                        </span>
                      </td>
                      <td style={{ padding: '12px 10px' }}>
                        <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
                          <button
                            type="button"
                            onClick={() =>
                              setPaymentModalState({
                                isOpen: true,
                                targetOrder:
                                  userOwnShipments.find(
                                    (s) => s.shipmentCode === pay.shipmentCode
                                  ) || null,
                                targetPayment: pay
                              })
                            }
                            style={{
                              padding: '6px 11px',
                              borderRadius: 8,
                              border: canPay
                                ? '1px solid #10b981'
                                : '1px solid rgba(148,163,184,0.35)',
                              background: canPay ? 'rgba(16,185,129,0.16)' : subtleBg,
                              color: canPay ? '#10b981' : 'inherit',
                              fontSize: '0.74rem',
                              fontWeight: 800,
                              cursor: 'pointer',
                              display: 'inline-flex',
                              alignItems: 'center',
                              gap: 4
                            }}
                          >
                            {canPay ? (
                              <>
                                <QrCode size={13} /> Thanh Toán Ngay
                              </>
                            ) : (
                              <>
                                <Receipt size={13} /> Xem Hóa Đơn
                              </>
                            )}
                          </button>
                          {allowLocalArchive &&
                            (isPaymentSoftDeleted(pay) ? (
                              <button
                                type="button"
                                onClick={() => handleRestorePayment(pay)}
                                title="Khôi phục giao dịch đã xóa mềm"
                                style={{
                                  padding: '6px 10px',
                                  borderRadius: 8,
                                  border: '1px solid rgba(16,185,129,0.45)',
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
                                onClick={() => handleSoftDeletePayment(pay)}
                                title="Xóa mềm giao dịch (chuyển vào Thùng rác)"
                                style={{
                                  padding: '6px 8px',
                                  borderRadius: 8,
                                  border: '1px solid rgba(239,68,68,0.35)',
                                  background: 'rgba(239,68,68,0.1)',
                                  color: '#f87171',
                                  cursor: 'pointer',
                                  display: 'inline-flex',
                                  alignItems: 'center'
                                }}
                              >
                                <Trash2 size={13} />
                              </button>
                            ))}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
            <Pagination {...paymentPage} label="thanh toán" />
          </div>
        )}
      </div>
    </div>
  );
}
