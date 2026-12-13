import React, { useState } from 'react';
import { api } from '../../../../services/api';
import { runHubCommand } from '../portal/hubCommand';

export default function CodConfirmationPanel({ remittances = [], items = [], refresh, paged = false }) {
  const [references, setReferences] = useState({});
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const pending = [
    ...remittances.filter(r => r.confirmationStatus === 'PENDING_CONFIRMATION').map(r => ({
      key: r.receiptCode, amount: r.remittedAmountVnd, label: `Nộp tiền mặt: ${r.receiptCode}`,
      confirm: evidenceReference => api.confirmHubShipperCod(r.receiptCode, { evidenceReference })
    })),
    ...items.filter(i => i.codStatus === 'QR_PENDING_CONFIRMATION').map(i => ({
      key: i.itemCode, amount: i.codAmountVnd, label: `QR: ${i.itemCode}`,
      confirm: evidenceReference => api.confirmHubQrCod(i.itemCode, { evidenceReference })
    }))
  ];
  return <section aria-label="Xác nhận COD" style={{padding:16,border:'1px solid #94a3b8',borderRadius:12}}>
    <h3>Điều hành xác nhận COD</h3>
    <p>Chỉ xác nhận sau khi đối chiếu tiền và chứng từ thực tế. Người gửi không được tự xác nhận. Đây là xác nhận thủ công.</p>
    {message && <p role="status">{message}</p>}
    {pending.length === 0 && <p>{paged ? 'Trang hiện tại không có COD chờ xác nhận.' : 'Không có COD chờ xác nhận.'}</p>}
    {pending.map(row => <form key={row.key} onSubmit={async e => {
      e.preventDefault(); setBusy(true);
      await runHubCommand(() => row.confirm(references[row.key].trim()),refresh,setMessage,'Đã xác nhận COD và cập nhật công nợ.');
      setBusy(false);
    }} style={{margin:'12px 0'}}>
      <label>{row.label} — {Number(row.amount).toLocaleString('vi-VN')} ₫
        <input aria-label={`Chứng từ ${row.key}`} required minLength={10} maxLength={300}
          value={references[row.key] || ''} placeholder="Mã biên nhận/giao dịch đã đối chiếu"
          onChange={e => setReferences({...references,[row.key]:e.target.value})} />
      </label>
      <button disabled={busy || (references[row.key]?.trim().length || 0) < 10}>Xác nhận đã đối soát</button>
    </form>)}
  </section>;
}
