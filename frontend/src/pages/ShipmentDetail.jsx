import React, { useCallback, useEffect, useState } from "react";
import { api } from "../api";
import { statuses, date, number } from "../labels";
import CarbonSummary from "../components/CarbonSummary";
import FuelForm from "../components/FuelForm";
import FuelReview from "../components/FuelReview";
export default function ShipmentDetail({ id, user, onBack, onError }) {
  const [shipment, setShipment] = useState(null);
  const [vehicles, setVehicles] = useState([]);
  const [drivers, setDrivers] = useState([]);
  const [fuel, setFuel] = useState([]);
  const [carbon, setCarbon] = useState(null);
  const [busy, setBusy] = useState(false);
  const load = useCallback(async () => {
    const row = await api.shipment(id);
    setShipment(row);
    if (user.role === "OPERATOR" && row.status === "NEW") {
      const [v, d] = await Promise.all([api.vehicles(), api.drivers()]);
      setVehicles(v);
      setDrivers(d);
    }
    try {
      setCarbon(await api.carbon(id));
      if (user.role !== "CUSTOMER" && row.status === "COMPLETED")
        setFuel(await api.fuel(id));
    } catch (error) {
      setCarbon(null);
      setFuel([]);
      onError(error);
    }
  }, [id, user.role, onError]);
  useEffect(() => {
    load().catch(onError);
  }, [load, onError]);
  async function command(action, body = {}) {
    setBusy(true);
    onError(null);
    try {
      await api.command(id, action, body);
      await load();
    } catch (e) {
      onError(e);
    } finally {
      setBusy(false);
    }
  }
  const submit = (action, fields) => (event) => {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    command(
      action,
      Object.fromEntries(
        fields.map(([name, numeric]) => [
          name,
          numeric ? Number(values.get(name)) : values.get(name).trim(),
        ]),
      ),
    );
  };
  if (!shipment) return <p className="empty">Đang tải đơn…</p>;
  const canCancel =
    (user.role === "CUSTOMER" && shipment.status === "NEW") ||
    (user.role === "OPERATOR" && ["NEW", "ASSIGNED"].includes(shipment.status));
  return (
    <>
      <div className="page-heading">
        <div>
          <button className="text-button" onClick={onBack} disabled={busy}>
            ← Danh sách đơn
          </button>
          <h1>Đơn #{shipment.id}</h1>
          <span className={"status " + shipment.status.toLowerCase()}>
            {statuses[shipment.status]}
          </span>
        </div>
        <button onClick={() => load().catch(onError)} disabled={busy}>
          Tải lại
        </button>
      </div>
      <div className="detail-grid">
        <section className="panel">
          <p className="eyebrow">HÀNH TRÌNH</p>
          <h2>
            {shipment.origin} <span className="muted">→</span>{" "}
            {shipment.destination}
          </h2>
          <dl className="info-list">
            <div>
              <dt>Khách hàng</dt>
              <dd>{shipment.customerName}</dd>
            </div>
            <div>
              <dt>Khối lượng</dt>
              <dd>{number(shipment.cargoWeightTons, " tấn")}</dd>
            </div>
            <div>
              <dt>Xe</dt>
              <dd>{shipment.plateNumber || "Chưa phân công"}</dd>
            </div>
            <div>
              <dt>Tài xế</dt>
              <dd>{shipment.driverName || "Chưa phân công"}</dd>
            </div>
            <div>
              <dt>Bắt đầu</dt>
              <dd>{date(shipment.startedAt)}</dd>
            </div>
            <div>
              <dt>Giao hàng</dt>
              <dd>
                {date(shipment.deliveredAt)}
                {shipment.recipientName ? " · " + shipment.recipientName : ""}
              </dd>
            </div>
            <div>
              <dt>Kết thúc cả chu kỳ</dt>
              <dd>{date(shipment.completedAt)}</dd>
            </div>
            <div>
              <dt>Tổng km / km rỗng</dt>
              <dd>
                {number(shipment.totalDistanceKm)} /{" "}
                {number(shipment.emptyDistanceKm)}
              </dd>
            </div>
          </dl>
          {canCancel && (
            <button disabled={busy} onClick={() => command("cancel")}>
              Hủy đơn chưa chạy
            </button>
          )}
        </section>
        <section className="panel">
          <CarbonSummary carbon={carbon} />
        </section>
      </div>
      {user.role === "OPERATOR" && shipment.status === "NEW" && (
        <section className="panel">
          <h2>Phân công chuyến</h2>
          <form
            onSubmit={submit("assign", [
              ["vehicleId", true],
              ["driverId", true],
            ])}
            className="form-grid"
          >
            <label>
              Xe còn trống, đủ sức chở
              <select name="vehicleId" required>
                <option value="">Chọn xe</option>
                {vehicles
                  .filter(
                    (v) =>
                      v.available &&
                      Number(v.maxPayloadTons) >=
                        Number(shipment.cargoWeightTons),
                  )
                  .map((v) => (
                    <option value={v.id} key={v.id}>
                      {v.plateNumber} · {v.maxPayloadTons} tấn
                    </option>
                  ))}
              </select>
            </label>
            <label>
              Tài xế còn trống
              <select name="driverId" required>
                <option value="">Chọn tài xế</option>
                {drivers
                  .filter((d) => d.available)
                  .map((d) => (
                    <option value={d.id} key={d.id}>
                      {d.displayName}
                    </option>
                  ))}
              </select>
            </label>
            <button className="primary" disabled={busy}>
              Phân công
            </button>
          </form>
        </section>
      )}
      {user.role === "DRIVER" && shipment.status === "ASSIGNED" && (
        <section className="panel">
          <h2>Chuẩn bị chuyến</h2>
          <p>
            Chỉ bắt đầu sau khi đã nhận xe và kiểm tra an toàn theo quy trình
            thực tế.
          </p>
          <button
            className="primary"
            disabled={busy}
            onClick={() => command("start")}
          >
            Bắt đầu vận chuyển
          </button>
        </section>
      )}
      {user.role === "DRIVER" && shipment.status === "IN_TRANSIT" && (
        <section className="panel">
          <h2>Xác nhận giao hàng</h2>
          <form onSubmit={submit("deliver", [["recipientName", false]])}>
            <label>
              Người nhận
              <input name="recipientName" maxLength={100} required />
            </label>
            <p className="muted">
              Giao hàng chưa đóng chu kỳ. Xe vẫn được giữ cho chuyến này khi còn
              chặng quay về.
            </p>
            <button className="primary" disabled={busy}>
              Đã giao hàng
            </button>
          </form>
        </section>
      )}
      {user.role === "DRIVER" && shipment.status === "DELIVERED" && (
        <section className="panel">
          <h2>Kết thúc toàn bộ chuyến</h2>
          <p>
            Nhập quãng đường cả chu kỳ, gồm đoạn rỗng sau giao hàng. Đây là số
            liệu khai báo, chưa phải GPS tự động.
          </p>
          <form
            onSubmit={submit("complete", [
              ["totalDistanceKm", true],
              ["emptyDistanceKm", true],
            ])}
            className="form-grid"
          >
            <label>
              Tổng quãng đường (km)
              <input
                name="totalDistanceKm"
                type="number"
                min="0.001"
                max="100000"
                step="0.001"
                required
              />
            </label>
            <label>
              Quãng đường rỗng (km)
              <input
                name="emptyDistanceKm"
                type="number"
                min="0"
                step="0.001"
                required
              />
            </label>
            <button className="primary" disabled={busy}>
              Hoàn tất chu kỳ
            </button>
          </form>
        </section>
      )}
      {user.role !== "CUSTOMER" && shipment.status === "COMPLETED" && (
        <FuelReview
          entries={fuel}
          canReview={user.role === "OPERATOR"}
          onSaved={load}
          onError={onError}
        />
      )}
      {user.role === "DRIVER" && shipment.status === "COMPLETED" && (
        <FuelForm shipmentId={id} onSaved={load} onError={onError} />
      )}
    </>
  );
}
