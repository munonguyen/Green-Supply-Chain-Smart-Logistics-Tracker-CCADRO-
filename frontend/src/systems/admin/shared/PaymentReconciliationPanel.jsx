import React, { useState } from 'react';
import { api } from '../../../services/api';

export default function PaymentReconciliationPanel() {
  const [code, setCode] = useState('');
  const [loadedCode, setLoadedCode] = useState('');
  const [journey, setJourney] = useState(null);
  const [operation, setOperation] = useState('CONFIRM');
  const [reference, setReference] = useState('');
  const [amount, setAmount] = useState('');
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const invoice = journey?.invoice;
  const open = ['PENDING', 'NET30_CREDIT'].includes(invoice?.payment_status);
  const allowed = operation === 'REFUND' ? invoice?.payment_status === 'PAID'
    : operation === 'CANCEL' ? (journey?.canCancel ?? (open && !journey?.hasProviderOrder))
      : open && !journey?.hasProviderOrder;
  const unchanged = loadedCode && loadedCode === code.trim();
  const load = async (e) => {
    e.preventDefault(); setBusy(true); setMessage(''); setJourney(null); setLoadedCode('');
    try {
      const result = await api.getPaymentJourney(code.trim());
      setJourney(result.result); setLoadedCode(code.trim()); setAmount(''); setReference(''); setReason('');
    } catch (error) { setMessage(error.message); }
    finally { setBusy(false); }
  };
  const submit = async (e) => {
    e.preventDefault();
    if (!allowed || !unchanged || busy) return;
    setBusy(true); setMessage('');
    try {
      if (operation === 'CANCEL') await api.cancelPayment(loadedCode, { reason });
      else if (operation === 'REFUND') await api.refundPayment(loadedCode, {
        reason, refundReference: reference, refundedAmountVnd: Number(amount)
      });
      else await api.confirmPayment(loadedCode, {
        gatewayReference: reference, paidAmountVnd: Number(amount), notes: reason
      });
      const result = await api.getPaymentJourney(loadedCode);
      setJourney(result.result);
      setMessage('Đã lưu kết quả đối soát. Thao tác này không chuyển tiền qua ngân hàng.');
    } catch (error) { setMessage(error.message); }
    finally { setBusy(false); }
  };
  const reconcile = async () => {
    setBusy(true); setMessage('');
    try {
      await api.reconcilePayment(loadedCode);
      const result = await api.getPaymentJourney(loadedCode); setJourney(result.result);
      setMessage('Đã hỏi lại PayOS bằng lệnh hiện có.');
    } catch (error) { setMessage(error.message); }
    finally { setBusy(false); }
  };
  return <section className="payment-reconciliation">
    <h3>Đối soát một hóa đơn</h3>
    <p>ADMIN ghi nhận chứng từ ngân hàng đã kiểm tra. Hủy hóa đơn chưa thu và ghi nhận hoàn tiền là hai nghiệp vụ riêng.</p>
    <form onSubmit={load} className="payment-reconciliation-form">
      <label>Mã giao dịch<input required value={code} maxLength={48} onChange={(e) => setCode(e.target.value)} placeholder="PAY-2026-…" /></label>
      <button type="submit" disabled={busy}>Tải hóa đơn</button>
    </form>
    {invoice && <>
      <p><strong>{invoice.invoice_number}</strong> · {invoice.payment_status} · {Number(invoice.total_amount_vnd).toLocaleString('vi-VN')} ₫</p>
      {journey.canReconcile && <button type="button" disabled={busy || !unchanged} onClick={reconcile}>Đối soát PayOS bằng lệnh hiện có</button>}
      <form onSubmit={submit} className="payment-reconciliation-form">
        <label>Nghiệp vụ<select value={operation} onChange={(e) => setOperation(e.target.value)}>
          <option value="CONFIRM">Ghi nhận tiền đã nhận</option>
          <option value="CANCEL">Hủy hóa đơn chưa thu</option>
          <option value="REFUND">Ghi nhận tiền đã hoàn ngoài hệ thống</option>
        </select></label>
        {operation !== 'CANCEL' && <>
          <label>Mã chứng từ ngân hàng<input required value={reference} maxLength={120} onChange={(e) => setReference(e.target.value)} /></label>
          <label>Số tiền đối soát (VND)<input required type="number" min="1" step="1" value={amount} onChange={(e) => setAmount(e.target.value)} /></label>
        </>}
        <label>Lý do / ghi chú<input required value={reason} maxLength={1000} onChange={(e) => setReason(e.target.value)} /></label>
        <button type="submit" disabled={busy || !allowed || !unchanged}>Lưu chứng từ đã kiểm tra</button>
      </form>
      {!allowed && <p>Nghiệp vụ này không áp dụng cho trạng thái hiện tại. Chỉ hủy lệnh PayOS đã đóng, chưa nhận tiền và vừa được đối soát trong 5 phút.</p>}
    </>}
    {message && <p role="status">{message}</p>}
  </section>;
}
