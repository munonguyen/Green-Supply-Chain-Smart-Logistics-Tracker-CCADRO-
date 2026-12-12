import React, { useEffect, useState } from 'react';
import { api } from '../../services/api';

const labels = {
  SCHEDULED: 'Đã phân công',
  EN_ROUTE: 'Đang chạy',
  DELIVERED: 'Đã giao, chưa kết thúc cả chuyến',
  COMPLETED: 'Đã kết thúc cả chuyến'
};
const checks = {
  tirePressurePassed: 'Lốp',
  brakeSystemPassed: 'Phanh',
  lightingSystemPassed: 'Đèn',
  fluidLevelPassed: 'Dầu/nước',
  cargoSecuringPassed: 'Chằng buộc hàng',
  emergencyKitPassed: 'Dụng cụ khẩn cấp'
};
const unwrap = (response) => {
  if (!response?.result) throw new Error(response?.message || 'Máy chủ chưa xác nhận thao tác');
  return response.result;
};
export default function DriverTripWorkflow({ tripId = null, allowStart = true }) {
  const [trips, setTrips] = useState([]),
    [selected, setSelected] = useState(tripId || ''),
    [trip, setTrip] = useState(null);
  const [inspection, setInspection] = useState({}),
    [recipient, setRecipient] = useState('');
  const [km, setKm] = useState(''),
    [emptyKm, setEmptyKm] = useState(''),
    [liters, setLiters] = useState(''),
    [reference, setReference] = useState('');
  const [busy, setBusy] = useState(false),
    [error, setError] = useState(''),
    [notice, setNotice] = useState('');
  const [carbon, setCarbon] = useState(null);
  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const rows = tripId ? [unwrap(await api.getTrip(tripId))] : unwrap(await api.getTrips());
        if (active) {
          setTrips(rows);
          setSelected(
            tripId || rows.find((t) => t.status !== 'COMPLETED')?.id || rows[0]?.id || ''
          );
        }
      } catch (e) {
        if (active) setError(e.message);
      }
    })();
    return () => {
      active = false;
    };
  }, [tripId]);
  useEffect(() => {
    let active = true;
    setTrip(null);
    setCarbon(null);
    setNotice('');
    setError('');
    setInspection({});
    setRecipient('');
    setLiters('');
    setReference('');
    setKm('');
    setEmptyKm('');
    if (selected)
      api
        .getTrip(selected)
        .then((r) => {
          if (active) {
            const t = unwrap(r);
            setTrip(t);
            setKm(t.declaredDistanceKm ?? '');
            setEmptyKm(t.emptyRunningDistanceKm ?? '');
            if (t.status === 'COMPLETED') {
              api.getTripCarbon(selected).then((response) => {
                if (!active) return;
                const rows = unwrap(response);
                const current = rows.filter((r) => r.calculationType === 'POST_TRIP_ACCOUNTING')
                  .sort((a, b) => b.versionNumber - a.versionNumber)[0];
                if (current?.calculationStatus === 'CALCULATED') {
                  setCarbon(current);
                  setLiters(String(current.fuelConsumedLiters ?? ''));
                  setReference(current.fuelEvidenceReference ?? '');
                } else if (current) setNotice('Kết quả hiện hành chưa tính được. Kiểm tra dữ liệu trước khi gửi lại.');
              }).catch((failure) => {
                if (active) setError(`Không tải được kết quả CO₂ đã lưu: ${failure.message}`);
              });
            }
          }
        })
        .catch((e) => {
          if (active) setError(e.message);
        });
    return () => {
      active = false;
    };
  }, [selected]);
  async function perform(action) {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await action();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }
  async function start(event) {
    event.preventDefault();
    await perform(async () => {
      unwrap(
        await api.submitPreTripInspection({
          ...inspection,
          tripId: trip.id,
          shipmentId: trip.shipmentId,
          vehicleId: trip.vehicleId,
          driverId: trip.driverId,
          remarks: 'Checklist do tài xế xác nhận trước chuyến'
        })
      );
      setTrip(unwrap(await api.startTrip(trip.id)));
      setNotice('Đã bắt đầu chuyến');
    });
  }
  async function deliver(event) {
    event.preventDefault();
    await perform(async () => {
      unwrap(
        await api.submitCarbonPod({
          tripId: trip.id,
          shipmentId: trip.shipmentId,
          recipientName: recipient.trim()
        })
      );
      setTrip(unwrap(await api.getTrip(trip.id)));
      setNotice('Đã giao hàng; xe vẫn đang trong chu kỳ chuyến');
    });
  }
  async function complete(event) {
    event.preventDefault();
    await perform(async () => {
      setCarbon(null);
      if (
        !(Number(km) > 0) ||
        emptyKm === '' ||
        Number(emptyKm) < 0 ||
        Number(emptyKm) > Number(km)
      )
        throw new Error('Nhập tổng km dương và km rỗng nằm trong tổng km');
      if (!(Number(liters) > 0) || reference.trim().length < 10)
        throw new Error('Nhập lít tiêu thụ dương và căn cứ tối thiểu 10 ký tự');
      if (trip.status !== 'COMPLETED')
        setTrip(
          unwrap(
            await api.completeTrip(trip.id, {
              totalDistanceKm: Number(km),
              emptyRunningDistanceKm: Number(emptyKm)
            })
          )
        );
      const result = unwrap(
        await api.calculateTripCarbon({
          tripId: trip.id,
          calculationType: 'POST_TRIP_ACCOUNTING',
          fuelConsumedLiters: Number(liters),
          fuelEvidenceReference: reference.trim()
        })
      );
      setCarbon(result);
      if (result.calculationStatus !== 'CALCULATED')
        throw new Error(result.blockedReason || 'Chưa tính được CO₂');
      setNotice('Đã lưu ước tính CO₂. Sửa lượng nhiên liệu sẽ tạo phiên bản mới, không cộng trùng');
    });
  }
  return (
    <section className="energy-panel" aria-label="Chuyến xe và CO₂ khai báo">
      <h2>Chuyến xe</h2>
      <p>
        Giao hàng và kết thúc cả chu kỳ là hai bước riêng. CO₂ được ước tính từ nhiên liệu khai báo,
        chưa được đo kiểm thực địa.
      </p>
      {!tripId && (
        <label>
          Chọn chuyến{' '}
          <select value={selected} onChange={(e) => setSelected(e.target.value)} disabled={busy}>
            <option value="">Chọn chuyến</option>
            {trips.map((t) => (
              <option key={t.id} value={t.id}>
                {t.tripCode || t.id}
              </option>
            ))}
          </select>
        </label>
      )}
      {error && (
        <p role="alert">
          {error}
          {trip?.status === 'COMPLETED'
            ? ' Chuyến đã đóng; có thể gửi lại phần nhiên liệu bên dưới.'
            : ''}
        </p>
      )}
      {notice && <p role="status">{notice}</p>}
      {trip && (
        <>
          <p>Trạng thái: {labels[trip.status] || trip.status}</p>
          {trip.status === 'SCHEDULED' && allowStart && (
            <form onSubmit={start}>
              <p>Kiểm tra thực tế trước khi đánh dấu đạt:</p>
              {Object.entries(checks).map(([key, label]) => (
                <label key={key} style={{ marginRight: 12 }}>
                  <input
                    required
                    type="checkbox"
                    checked={Boolean(inspection[key])}
                    onChange={(e) => setInspection((p) => ({ ...p, [key]: e.target.checked }))}
                  />{' '}
                  {label}
                </label>
              ))}
              <button disabled={busy} type="submit">
                Xác nhận checklist và xuất phát
              </button>
            </form>
          )}
          {trip.status === 'EN_ROUTE' && (
            <form onSubmit={deliver}>
              <label>
                Người nhận{' '}
                <input
                  required
                  maxLength={100}
                  value={recipient}
                  onChange={(e) => setRecipient(e.target.value)}
                />
              </label>
              <button disabled={busy} type="submit">
                Xác nhận giao hàng
              </button>
            </form>
          )}
          {['DELIVERED', 'COMPLETED'].includes(trip.status) && (
            <form onSubmit={complete}>
              <label>
                Tổng km toàn chu kỳ{' '}
                <input
                  required
                  type="number"
                  min="0.001"
                  step="0.001"
                  value={km}
                  disabled={trip.status === 'COMPLETED'}
                  onChange={(e) => setKm(e.target.value)}
                />
              </label>
              <label>
                Km rỗng trong tổng km{' '}
                <input
                  required
                  type="number"
                  min="0"
                  step="0.001"
                  value={emptyKm}
                  disabled={trip.status === 'COMPLETED'}
                  onChange={(e) => setEmptyKm(e.target.value)}
                />
              </label>
              <label>
                Nhiên liệu đã tiêu thụ (lít){' '}
                <input
                  required
                  type="number"
                  min="0.001"
                  max="100000"
                  step="0.001"
                  value={liters}
                  onChange={(e) => setLiters(e.target.value)}
                />
              </label>
              <label>
                Căn cứ lượng tiêu thụ{' '}
                <input
                  required
                  minLength={10}
                  maxLength={500}
                  value={reference}
                  onChange={(e) => setReference(e.target.value)}
                />
              </label>
              <p>
                Khai toàn bộ nhiên liệu của chu kỳ, gồm có tải, chạy rỗng, chờ và phụ trợ nếu dùng
                chung. Lượng đổ thêm không phải lượng tiêu thụ.
              </p>
              <button disabled={busy} type="submit">
                {trip.status === 'COMPLETED'
                  ? 'Lưu lại nhiên liệu và tính CO₂'
                  : 'Kết thúc cả chuyến và tính CO₂'}
              </button>
            </form>
          )}
          {carbon?.ttwCo2Kg != null && (
            <p>
              Ước tính CO₂ từ nhiên liệu khai báo:{' '}
              <strong>{Number(carbon.ttwCo2Kg).toLocaleString('vi-VN')} kg CO₂ TTW</strong> · hệ số{' '}
              {carbon.factorVersion} ·{' '}
              <a href={carbon.factorSource} target="_blank" rel="noreferrer">
                Nguồn tham khảo
              </a>
              . Chưa phải CO₂e WTW.
            </p>
          )}
        </>
      )}
    </section>
  );
}
