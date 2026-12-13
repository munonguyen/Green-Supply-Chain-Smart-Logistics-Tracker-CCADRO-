import React, { useCallback, useRef, useState } from 'react';
import { api } from '../../../../services/api';
import ModalDialog from '../../../../shared/components/ui/ModalDialog';
import { Button, Input, DataTable } from '../../../../shared/components/ui/Controls';

export default function RelayRecoveryPanel() {
  const [rows, setRows] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [selected, setSelected] = useState(null);
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const lock = useRef(false);
  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const response = await api.getFailedRelayEvents();
      if (!Array.isArray(response.result)) throw new Error('Không nhận được danh sách');
      setRows(response.result);
    } catch (failure) {
      setError(failure.message);
    } finally {
      setLoading(false);
    }
  }, []);
  const retry = async (event) => {
    event.preventDefault();
    if (lock.current || !reason.trim()) return;
    lock.current = true;
    setBusy(true);
    setError('');
    setMessage('');
    try {
      const response = await api.retryRelayEvent(
        selected.aggregate_type,
        selected.id,
        reason.trim()
      );
      setMessage(response.message);
      setSelected(null);
      await load();
    } catch (failure) {
      setError(failure.message);
    } finally {
      lock.current = false;
      setBusy(false);
    }
  };
  return (
    <details
      className="card"
      onToggle={(event) => {
        if (event.currentTarget.open && rows == null && !loading) load();
      }}
    >
      <summary>Cảnh báo và điều phối cần phát lại</summary>
      <p>
        Các bản ghi lỗi được giữ trong DB. Phát lại dùng cùng mã sự kiện để bên nhận chống trùng.
      </p>
      <Button variant="secondary" onClick={load} disabled={loading}>
        Tải lại sự kiện lỗi
      </Button>
      {message && <p role="status">{message}</p>}
      {error && !selected && <p role="alert">{error}</p>}
      {rows && (
        <DataTable caption="Tối đa 50 sự kiện phát lỗi">
          <thead>
            <tr>
              <th>Sự kiện</th>
              <th>Loại</th>
              <th>Lỗi</th>
              <th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.id}>
                <td>{row.event_type}</td>
                <td>{row.aggregate_type}</td>
                <td>{row.last_error}</td>
                <td>
                  <Button
                    variant="secondary"
                    onClick={() => {
                      setSelected(row);
                      setReason('');
                      setError('');
                    }}
                  >
                    Phát lại
                  </Button>
                </td>
              </tr>
            ))}
          </tbody>
        </DataTable>
      )}
      {rows?.length === 0 && <p>Không có sự kiện phát lỗi.</p>}
      <ModalDialog
        isOpen={Boolean(selected)}
        title="Phát lại sự kiện"
        subtitle={selected?.event_type}
        onClose={() => {
          if (!busy) setSelected(null);
        }}
      >
        <form onSubmit={retry}>
          <label>
            Lý do phát lại
            <Input
              value={reason}
              required
              maxLength={500}
              onChange={(event) => setReason(event.target.value)}
            />
          </label>
          {error && <p role="alert">{error}</p>}
          <Button type="submit" busy={busy}>
            Xếp hàng phát lại
          </Button>
        </form>
      </ModalDialog>
    </details>
  );
}
