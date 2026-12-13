import React, { useState } from 'react';
import { formatVnd } from '../../../../utils/formatters';

// Display saved balances and documents. The server calculates settlement across the full shift.
export default function HubFinancialLedger({
  shipper,
  settlements = [],
  remittances = [],
  onSettle,
  onRemit,
  readOnly = false
}) {
  const [channel, setChannel] = useState('HUB_CASHIER');
  const [busy, setBusy] = useState(false);
  if (!shipper) return <p>Chọn shipper để xem số dư và đối soát.</p>;
  const run = async (command) => {
    setBusy(true);
    try {
      await command();
    } finally {
      setBusy(false);
    }
  };
  const receipts = remittances.filter((row) => row.shipperCode === shipper.shipperCode);
  const savedSettlements = settlements.filter((row) => row.shipperCode === shipper.shipperCode);
  return (
    <section
      aria-label="Sổ đối soát đã lưu"
      style={{ padding: 16, border: '1px solid #94a3b8', borderRadius: 12 }}
    >
      <h3>
        {shipper.fullName} ({shipper.shipperCode})
      </h3>
      <p>
        Số dư lấy từ DB. Các danh sách phía dưới thuộc trang hiện tại; không dùng số dòng trang để
        tính thu nhập cả ca.
      </p>
      <dl>
        <dt>Tiền mặt COD còn phải nộp</dt>
        <dd>{formatVnd(Number(shipper.codHoldingVnd || 0))}</dd>
        <dt>COD QR đã được đối soát trong ngày</dt>
        <dd>{formatVnd(Number(shipper.codCollectedQrTodayVnd || 0))}</dd>
        <dt>COD đã nộp và được xác nhận trong ngày</dt>
        <dd>{formatVnd(Number(shipper.codRemittedTodayVnd || 0))}</dd>
      </dl>
      {!readOnly && (
        <>
          <form
            onSubmit={(event) => {
              event.preventDefault();
              return run(() =>
                onRemit({
                  hubCode: shipper.hubCode,
                  shipperCode: shipper.shipperCode,
                  paymentChannel: channel,
                  note: 'Yêu cầu nộp COD, chờ đối chiếu chứng từ thực tế'
                })
              );
            }}
          >
            <label>
              Kênh nộp COD{' '}
              <select
                value={channel}
                onChange={(event) => setChannel(event.target.value)}
                disabled={busy}
              >
                <option value="HUB_CASHIER">Nộp thủ quỹ</option>
                <option value="BANK_QR_TRANSFER">Chuyển khoản công ty</option>
              </select>
            </label>
            <button disabled={busy || Number(shipper.codHoldingVnd || 0) <= 0}>
              Gửi yêu cầu nộp COD
            </button>
          </form>
          <button disabled={busy} onClick={() => run(() => onSettle(shipper))}>
            Lập phiếu đối soát ca từ DB
          </button>
          <p>
            Yêu cầu nộp COD chưa xóa công nợ. Điều hành cần đối chiếu chứng từ và xác nhận độc lập.
            Phiếu đối soát ca là chứng từ nội bộ.
          </p>
        </>
      )}
      <h4>Biên nhận COD — trang hiện tại</h4>
      {!receipts.length && <p>Trang hiện tại không có biên nhận của shipper này.</p>}
      {receipts.map((row) => (
        <p key={row.receiptCode}>
          {row.receiptCode} · {formatVnd(Number(row.remittedAmountVnd))} ·{' '}
          {row.confirmationStatus === 'CONFIRMED'
            ? 'Đã xác nhận'
            : row.confirmationStatus === 'PENDING_CONFIRMATION'
              ? 'Chờ Điều hành xác nhận'
              : 'Chưa xác minh'}
          {row.confirmationReference && ` · ${row.confirmationReference}`}
        </p>
      ))}
      <h4>Phiếu đối soát ca — trang hiện tại</h4>
      {!savedSettlements.length && <p>Trang hiện tại không có phiếu đối soát của shipper này.</p>}
      {savedSettlements.map((row) => (
        <p key={row.settlementCode}>
          {row.settlementCode} · {row.deliveredPodCount} POD ·{' '}
          {formatVnd(Number(row.totalEarnedVnd))}
        </p>
      ))}
    </section>
  );
}
