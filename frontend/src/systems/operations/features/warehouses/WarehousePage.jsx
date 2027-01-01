import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ArrowRight,
  Building2,
  CheckCircle2,
  ClipboardCheck,
  Package,
  Plus,
  RefreshCw,
  ShieldCheck,
  Upload,
  X
} from 'lucide-react';
import { api } from '@/services/api';
import { useAuth } from '@/context/AuthContext';
import './warehouse.css';

const LABELS = {
  ALLOCATED: 'Đang giữ hàng',
  LOADED: 'Đã kiểm đếm & bốc hàng',
  ISSUED: 'Đã xuất kho',
  CANCELLED: 'Đã hủy',
  PARTIAL_RETURN: 'Đã trả một phần',
  RETURNED: 'Đã nhập trả'
};
const number = (value) =>
  value == null ? '—' : new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 6 }).format(value);
const ref = () => crypto.randomUUID();
function Field({ label, ...props }) {
  return (
    <label className="wh-field">
      <span>{label}</span>
      <input required {...props} />
    </label>
  );
}
function Pager({ data, onPage }) {
  return (
    <div className="wh-pager">
      <span>
        {data.totalElements || 0} bản ghi · Trang {(data.page || 0) + 1}/
        {Math.max(1, data.totalPages || 0)}
      </span>
      <button disabled={!data.page} onClick={() => onPage(data.page - 1)}>
        Trước
      </button>
      <button disabled={!data.hasNext} onClick={() => onPage(data.page + 1)}>
        Sau
      </button>
    </div>
  );
}
const emptyLine = () => ({
  manifestItemCode: '',
  skuCode: '',
  lotCode: '',
  unitCode: '',
  quantity: ''
});

export default function WarehousePage() {
  const { user } = useAuth();
  const isAdmin = user?.role === 'ADMIN';
  const canOperate = ['ADMIN', 'OPERATOR', 'DISPATCHER'].includes(user?.role);
  const [warehouses, setWarehouses] = useState({ content: [] });
  const [selected, setSelected] = useState('');
  const [balances, setBalances] = useState({ content: [] });
  const [releases, setReleases] = useState({ content: [] });
  const [pages, setPages] = useState({ warehouses: 0, balances: 0, releases: 0 });
  const [tab, setTab] = useState('stock');
  const [dialog, setDialog] = useState(null);
  const dialogRef = useRef(null);
  const [detail, setDetail] = useState(null);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const [revision, setRevision] = useState(0);
  useEffect(() => {
    if (!dialog) return;
    const previous = document.activeElement;
    const root = dialogRef.current;
    const selector =
      'button:not(:disabled),input:not(:disabled),select:not(:disabled),[tabindex="0"]';
    root?.querySelector('input,select,button')?.focus();
    const keydown = (event) => {
      if (event.key === 'Escape' && !busy) {
        event.preventDefault();
        setDialog(null);
      }
      if (event.key !== 'Tab' || !root) return;
      const items = [...root.querySelectorAll(selector)];
      if (event.shiftKey && document.activeElement === items[0]) {
        event.preventDefault();
        items.at(-1)?.focus();
      } else if (!event.shiftKey && document.activeElement === items.at(-1)) {
        event.preventDefault();
        items[0]?.focus();
      }
    };
    document.addEventListener('keydown', keydown);
    return () => {
      document.removeEventListener('keydown', keydown);
      previous?.focus?.();
    };
  }, [dialog, busy]);
  const warehouse = warehouses.content.find((row) => row.code === selected);
  const reload = useCallback(() => setRevision((v) => v + 1), []);
  useEffect(() => {
    let active = true;
    setLoading(true);
    Promise.all([
      api.warehouseList('warehouses', pages.warehouses),
      api.warehouseList('warehouse-releases', pages.releases)
    ])
      .then(([w, r]) => {
        if (active) {
          setWarehouses(w.result);
          setReleases(r.result);
        }
      })
      .catch((e) => {
        if (active) setError(e.message);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [pages.warehouses, pages.releases, revision]);
  useEffect(() => {
    let active = true;
    setBalances({ content: [] });
    if (selected)
      api
        .warehouseList(`warehouses/${encodeURIComponent(selected)}/balances`, pages.balances)
        .then((r) => {
          if (active) setBalances(r.result);
        })
        .catch((e) => {
          if (active) setError(e.message);
        });
    return () => {
      active = false;
    };
  }, [selected, pages.balances, revision]);
  async function perform(action, message) {
    setBusy(true);
    setError('');
    setSuccess('');
    try {
      await action();
      setSuccess(message);
      setDialog(null);
      reload();
      if (detail) setDetail((await api.warehouseDetail(detail.id)).result);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }
  function page(name, value) {
    setPages((p) => ({ ...p, [name]: value }));
  }
  async function inspect(id) {
    setError('');
    try {
      setDetail((await api.warehouseDetail(id)).result);
    } catch (e) {
      setError(e.message);
    }
  }
  return (
    <section className="wh-workspace">
      <header className="wh-hero">
        <div>
          <div className="wh-eyebrow">
            <ShieldCheck size={15} /> WAREHOUSE CONTROL
          </div>
          <h1>Từ nguồn kho đến chuyến xe.</h1>
          <p>Mỗi kho một nguồn tồn chính. Mỗi lần bàn giao có phiếu hàng và xác nhận kiểm đếm.</p>
        </div>
        <button onClick={reload} disabled={busy || loading}>
          <RefreshCw size={16} /> Làm mới
        </button>
      </header>
      <div className="wh-flow">
        {['Nguồn tồn', 'Giữ hàng / Phiếu WMS', 'Kiểm đếm độc lập', 'Xuất bến', 'Nhận tại hub'].map(
          (label, i) => (
            <React.Fragment key={label}>
              <span>
                <b>{i + 1}</b>
                {label}
              </span>
              {i < 4 && <ArrowRight size={14} />}
            </React.Fragment>
          )
        )}
      </div>
      {error && (
        <div role="alert" className="wh-alert error">
          {error}
        </div>
      )}
      {success && (
        <div role="status" className="wh-alert success">
          <CheckCircle2 size={18} />
          {success}
        </div>
      )}
      <div className="wh-grid">
        <aside className="wh-card wh-sources">
          <div className="wh-title">
            <h2>
              <Building2 size={18} /> Nguồn kho
            </h2>
            {isAdmin && (
              <button aria-label="Đăng ký nguồn kho" onClick={() => setDialog('register')}>
                <Plus size={16} />
              </button>
            )}
          </div>
          {loading ? (
            <p role="status">Đang tải nguồn kho…</p>
          ) : (
            !warehouses.content.length && (
              <div className="wh-empty">
                <Building2 size={32} />
                <h3>Chưa đăng ký kho</h3>
                <p>Đăng ký chủ hàng và nguồn tồn trước khi lập phiếu.</p>
              </div>
            )
          )}
          {warehouses.content.map((w) => (
            <button
              key={w.code}
              className={`wh-source ${selected === w.code ? 'selected' : ''}`}
              onClick={() => {
                setSelected(w.code);
                page('balances', 0);
              }}
            >
              <strong>{w.code}</strong>
              <span>{w.owner_customer_id}</span>
              <small>{w.authority === 'INTERNAL' ? 'Tồn nội bộ' : 'Nguồn WMS ngoài'}</small>
              {w.authority === 'EXTERNAL' && !w.externalVerificationConfigured && (
                <em>Chưa cấu hình xác thực WMS</em>
              )}
            </button>
          ))}
          <Pager data={warehouses} onPage={(p) => page('warehouses', p)} />
        </aside>
        <div className="wh-card wh-main">
          <nav className="wh-tabs" aria-label="Nghiệp vụ kho">
            <button aria-pressed={tab === 'stock'} onClick={() => setTab('stock')}>
              <Package size={16} /> Tồn khả dụng
            </button>
            <button aria-pressed={tab === 'releases'} onClick={() => setTab('releases')}>
              <ClipboardCheck size={16} /> Phiếu hàng
            </button>
            {canOperate && (
              <button aria-pressed={tab === 'receipt'} onClick={() => setTab('receipt')}>
                Nhận tại hub
              </button>
            )}
          </nav>
          {tab === 'stock' && (
            <>
              <div className="wh-title">
                <div>
                  <h2>{selected || 'Chọn nguồn kho'}</h2>
                  <p>
                    {warehouse?.authority === 'EXTERNAL'
                      ? 'Tồn được quản lý tại WMS. Verdant đối chiếu phiếu xuất đã ký, không trừ tồn lần thứ hai.'
                      : 'Khả dụng = tồn thực tế − lượng đang giữ cho chuyến.'}
                  </p>
                </div>
                {warehouse && canOperate && warehouse.authority === 'INTERNAL' && (
                  <button className="primary" onClick={() => setDialog('stock')}>
                    Nhập kho
                  </button>
                )}
              </div>
              {!selected ? (
                <div className="wh-empty">
                  <Package size={36} />
                  <h3>Chọn kho để kiểm tra hàng</h3>
                  <p>SKU, lô và đơn vị được giữ nguyên theo nguồn khai báo.</p>
                </div>
              ) : warehouse?.authority === 'EXTERNAL' ? (
                <div className="wh-empty">
                  <ShieldCheck size={36} />
                  <h3>WMS là nguồn tồn chính</h3>
                  <p>Chỉ nhận phiếu xuất có chữ ký hợp lệ, khớp chủ hàng, vận đơn và container.</p>
                  <button
                    onClick={() => setDialog('external')}
                    disabled={!warehouse.externalVerificationConfigured}
                  >
                    <Upload size={16} /> Nhận phiếu WMS
                  </button>
                </div>
              ) : (
                <>
                  <div className="wh-table">
                    <table>
                      <thead>
                        <tr>
                          <th>SKU / Lô</th>
                          <th>Đơn vị</th>
                          <th>Tồn thực tế</th>
                          <th>Đang giữ</th>
                          <th>Khả dụng</th>
                          <th>Hạn dùng</th>
                        </tr>
                      </thead>
                      <tbody>
                        {balances.content.map((s) => (
                          <tr key={s.id}>
                            <td data-label="SKU / Lô">
                              <strong>{s.sku_code}</strong>
                              <small>{s.lot_code || 'Không khai báo lô'}</small>
                            </td>
                            <td data-label="Đơn vị">{s.unit_code}</td>
                            <td data-label="Tồn thực tế">{number(s.on_hand)}</td>
                            <td data-label="Đang giữ">{number(s.allocated)}</td>
                            <td data-label="Khả dụng">
                              <strong>{number(s.available)}</strong>
                            </td>
                            <td data-label="Hạn dùng">{s.expires_on || '—'}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                    {!balances.content.length && (
                      <div className="wh-empty">Kho chưa có số dư hàng.</div>
                    )}
                  </div>
                  <Pager data={balances} onPage={(p) => page('balances', p)} />
                </>
              )}
            </>
          )}
          {tab === 'releases' && (
            <>
              <div className="wh-title">
                <div>
                  <h2>Phiếu hàng & đối soát</h2>
                  <p>Phiếu được gắn với vận đơn, container và từng mã kiện.</p>
                </div>
                {canOperate && warehouse?.authority === 'INTERNAL' && (
                  <button className="primary" onClick={() => setDialog('allocate')}>
                    <Plus size={16} /> Giữ hàng
                  </button>
                )}
              </div>
              <div className="wh-table">
                <table>
                  <thead>
                    <tr>
                      <th>Phiếu / Kho</th>
                      <th>Container</th>
                      <th>Trạng thái</th>
                      <th>Người lập</th>
                      <th>Chi tiết</th>
                    </tr>
                  </thead>
                  <tbody>
                    {releases.content.map((r) => (
                      <tr key={r.id}>
                        <td data-label="Phiếu / Kho">
                          <strong>{r.reference_code}</strong>
                          <small>{r.warehouse_code}</small>
                        </td>
                        <td data-label="Container">{r.container_code}</td>
                        <td data-label="Trạng thái">
                          <span className={`wh-badge ${r.state.toLowerCase()}`}>
                            {LABELS[r.state]}
                          </span>
                        </td>
                        <td data-label="Người lập">{r.created_by}</td>
                        <td data-label="Chi tiết">
                          <button onClick={() => inspect(r.id)}>Đối chiếu</button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
                {!releases.content.length && (
                  <div className="wh-empty">
                    <ClipboardCheck size={32} />
                    <h3>Chưa có phiếu hàng</h3>
                    <p>Chọn kho nội bộ để giữ hàng, hoặc nhập phiếu xuất đã ký từ WMS.</p>
                  </div>
                )}
              </div>
              <Pager data={releases} onPage={(p) => page('releases', p)} />
            </>
          )}
          {tab === 'receipt' && (
            <ReceiptForm
              busy={busy}
              onSubmit={(code, body) =>
                perform(
                  () =>
                    api.warehouseMutation(
                      `containers/${encodeURIComponent(code)}/manifest-receipt`,
                      body
                    ),
                  'Đã xác nhận nhận hàng tại hub. Kiện hàng có thể được phân công shipper.'
                )
              }
            />
          )}
        </div>
      </div>
      {detail && (
        <section className="wh-card wh-detail">
          <div className="wh-title">
            <div>
              <h2>{detail.reference_code}</h2>
              <p>
                {detail.warehouse_code} · {detail.container_code} · {LABELS[detail.state]}
              </p>
            </div>
            <button onClick={() => setDetail(null)} aria-label="Đóng chi tiết phiếu">
              <X size={18} />
            </button>
          </div>
          <div className="wh-table">
            <table>
              <thead>
                <tr>
                  <th>Mã kiện</th>
                  <th>SKU / Lô</th>
                  <th>Lượng phiếu</th>
                  <th>Đã bốc</th>
                  <th>Đã trả</th>
                </tr>
              </thead>
              <tbody>
                {detail.lines.map((l) => (
                  <tr key={l.id}>
                    <td data-label="Mã kiện">{l.item_code}</td>
                    <td data-label="SKU / Lô">
                      <strong>{l.sku_code}</strong>
                      <small>{l.lot_code || '—'}</small>
                    </td>
                    <td data-label="Lượng phiếu">
                      {number(l.quantity)} {l.unit_code}
                    </td>
                    <td data-label="Đã bốc">{number(l.loaded_quantity)}</td>
                    <td data-label="Đã trả">{number(l.returned_quantity)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p>
            Người lập: {detail.created_by} · Người kiểm đếm: {detail.loaded_by || 'Chưa xác nhận'}
          </p>
          {canOperate && (
            <div className="wh-actions">
              {detail.state === 'ALLOCATED' && (
                <button className="primary" onClick={() => setDialog('load')}>
                  Kiểm đếm & xác nhận bốc hàng
                </button>
              )}
              {detail.authority === 'INTERNAL' &&
                ['ALLOCATED', 'LOADED'].includes(detail.state) && (
                  <button onClick={() => setDialog('cancel')}>Hủy giữ hàng nội bộ</button>
                )}
              {detail.authority === 'INTERNAL' &&
                ['ISSUED', 'PARTIAL_RETURN'].includes(detail.state) && (
                  <button onClick={() => setDialog('return')}>Xác nhận nhập trả nội bộ</button>
                )}
            </div>
          )}
        </section>
      )}
      {dialog && (
        <div className="wh-overlay">
          <section
            ref={dialogRef}
            className="wh-dialog"
            role="dialog"
            aria-modal="true"
            aria-label="Thao tác kho"
          >
            <div className="wh-title">
              <h2>
                {
                  {
                    register: 'Đăng ký nguồn kho',
                    stock: 'Nhập kho thực tế',
                    allocate: 'Giữ hàng cho container',
                    external: 'Nhận phiếu xuất WMS',
                    load: 'Kiểm đếm độc lập',
                    cancel: 'Hủy giữ hàng',
                    return: 'Nhận hàng trả thực tế'
                  }[dialog]
                }
              </h2>
              <button onClick={() => setDialog(null)} disabled={busy} aria-label="Đóng thao tác">
                <X />
              </button>
            </div>
            {error && (
              <div role="alert" className="wh-alert error">
                {error}
              </div>
            )}
            <WarehouseForm
              key={dialog + (detail?.id || '')}
              mode={dialog}
              detail={detail}
              selected={selected}
              busy={busy}
              perform={perform}
            />
          </section>
        </div>
      )}
    </section>
  );
}

function WarehouseForm({ mode, detail, selected, busy, perform }) {
  const [reference, setReference] = useState(ref);
  const [lines, setLines] = useState([emptyLine()]);
  const [external, setExternal] = useState('');
  const [authority, setAuthority] = useState('INTERNAL');
  const [containerCode, setContainerCode] = useState('');
  const [trip, setTrip] = useState(null);
  const [tripError, setTripError] = useState('');
  async function resolveTrip() {
    setTrip(null);
    setTripError('');
    if (!containerCode.trim()) return;
    try {
      const result = await api.getContainerByCode(encodeURIComponent(containerCode.trim()));
      if (!result.result?.assignedShipmentId) throw new Error('Container chưa được gắn vận đơn.');
      setTrip(result.result);
    } catch (error) {
      setTripError(error.message);
    }
  }

  async function submit(e) {
    e.preventDefault();
    const f = Object.fromEntries(new FormData(e.currentTarget));
    let path, body, headers;
    if (mode === 'register') {
      path = 'warehouses';
      body = {
        code: f.code,
        ownerCustomerId: f.owner,
        authority,
        externalKeyAlias: authority === 'EXTERNAL' ? f.alias : null
      };
    }
    if (mode === 'stock') {
      path = `warehouses/${encodeURIComponent(selected)}/receipts`;
      body = {
        reference,
        skuCode: f.sku,
        lotCode: f.lot,
        unitCode: f.unit,
        quantity: f.quantity,
        expiresOn: f.expiry || null
      };
    }
    if (mode === 'allocate') {
      path = `warehouses/${encodeURIComponent(selected)}/releases`;
      body = {
        reference,
        shipmentId: trip?.assignedShipmentId,
        containerCode: containerCode.trim(),
        expiresAt: f.expires ? new Date(f.expires).toISOString() : null,
        lines: lines.map((l) => ({ ...l, quantity: l.quantity }))
      };
    }
    if (mode === 'external') {
      path = `warehouses/${encodeURIComponent(selected)}/external-releases`;
      body = external;
      headers = { 'X-WMS-Signature': f.signature };
    }
    if (mode === 'load') {
      path = `warehouse-releases/${detail.id}/load`;
      body = {
        reference,
        evidenceReference: f.evidence,
        lines: detail.lines.map((l) => ({ lineId: l.id, quantity: f[`qty-${l.id}`] })),
        items: [...new Set(detail.lines.map((l) => l.item_code))].map((code) => ({
          manifestItemCode: code,
          parcelCount: Number(f[`count-${code}`]),
          weightKg: Number(f[`weight-${code}`])
        }))
      };
    }
    if (mode === 'cancel') {
      path = `warehouse-releases/${detail.id}/cancel`;
      body = { reference, evidenceReference: f.evidence };
    }
    if (mode === 'return') {
      path = `warehouse-releases/${detail.id}/returns`;
      body = {
        reference,
        evidenceReference: f.evidence,
        lines: detail.lines
          .filter((l) => Number(f[`qty-${l.id}`]) > 0)
          .map((l) => ({ lineId: l.id, quantity: f[`qty-${l.id}`] }))
      };
    }
    await perform(
      () => api.warehouseMutation(path, body, headers),
      'Đã ghi nhận nghiệp vụ và đối soát dữ liệu kho.'
    );
  }
  return (
    <form onSubmit={submit} className="wh-form">
      {!['register', 'external'].includes(mode) && (
        <Field
          label="Mã phiếu / yêu cầu (giữ nguyên khi gửi lại)"
          value={reference}
          onChange={(e) => setReference(e.target.value)}
          maxLength={120}
        />
      )}
      {mode === 'register' && (
        <>
          <Field label="Mã kho" name="code" pattern="[A-Za-z0-9_-]{1,40}" />
          <Field label="Mã doanh nghiệp chủ hàng" name="owner" />
          <label className="wh-field">
            <span>Nguồn tồn chính</span>
            <select value={authority} onChange={(e) => setAuthority(e.target.value)}>
              <option value="INTERNAL">Quản lý trong Verdant</option>
              <option value="EXTERNAL">WMS của khách hàng</option>
            </select>
          </label>
          {authority === 'EXTERNAL' && <Field label="Tên cấu hình xác thực WMS" name="alias" />}
          <p>
            Nguồn tồn và chủ hàng được cố định sau đăng ký. Không nhập khóa bí mật vào biểu mẫu.
          </p>
        </>
      )}
      {mode === 'stock' && (
        <>
          <div className="wh-form-grid">
            <Field label="SKU" name="sku" />
            <Field label="Lô hàng" name="lot" required={false} />
            <Field label="Đơn vị" name="unit" />
            <Field
              label="Lượng nhập thực tế"
              name="quantity"
              type="number"
              min="0.000001"
              step="0.000001"
            />
            <Field label="Hạn dùng" name="expiry" type="date" required={false} />
          </div>
          <p>Ghi nhận đúng đơn vị từ kho; hệ thống không tự quy đổi kiện sang SKU.</p>
        </>
      )}
      {mode === 'allocate' && (
        <>
          <Field
            label="Mã container đã phân công"
            name="container"
            value={containerCode}
            onChange={(e) => {
              setContainerCode(e.target.value);
              setTrip(null);
            }}
            onBlur={resolveTrip}
          />
          {trip && (
            <p role="status">
              Vận đơn hiện hành: <strong>{trip.assignedShipmentCode}</strong>
            </p>
          )}
          {tripError && <p role="alert">{tripError}</p>}
          <Field
            label="Giữ đến (giờ địa phương, tùy chọn)"
            name="expires"
            type="datetime-local"
            required={false}
          />
          {lines.map((line, i) => (
            <fieldset key={i}>
              <legend>Dòng hàng {i + 1}</legend>
              <div className="wh-form-grid">
                {[
                  ['manifestItemCode', 'Mã kiện'],
                  ['skuCode', 'SKU'],
                  ['lotCode', 'Lô hàng'],
                  ['unitCode', 'Đơn vị'],
                  ['quantity', 'Số lượng']
                ].map(([key, label]) => (
                  <Field
                    key={key}
                    label={label}
                    required={key !== 'lotCode'}
                    value={line[key]}
                    type={key === 'quantity' ? 'number' : 'text'}
                    min={key === 'quantity' ? '0.000001' : undefined}
                    step={key === 'quantity' ? '0.000001' : undefined}
                    onChange={(e) =>
                      setLines((old) =>
                        old.map((l, index) => (index === i ? { ...l, [key]: e.target.value } : l))
                      )
                    }
                  />
                ))}
              </div>
              {lines.length > 1 && (
                <button
                  type="button"
                  onClick={() => setLines((old) => old.filter((_, index) => i !== index))}
                >
                  Bỏ dòng
                </button>
              )}
            </fieldset>
          ))}
          <button type="button" onClick={() => setLines((old) => [...old, emptyLine()])}>
            Thêm dòng SKU
          </button>
        </>
      )}
      {mode === 'external' && (
        <>
          <p>
            Chọn tệp JSON nguyên bản do WMS xuất. Chữ ký phải được tạo trên đúng nội dung tệp này.
          </p>
          <Field
            label="Tệp phiếu đã ký"
            type="file"
            accept="application/json,.json"
            onChange={async (e) => {
              const file = e.target.files?.[0];
              setExternal(file ? await file.text() : '');
            }}
          />
          <Field label="Chữ ký HMAC-SHA256 từ WMS" name="signature" pattern="[a-fA-F0-9]{64}" />
        </>
      )}
      {['load', 'cancel', 'return'].includes(mode) && (
        <Field
          label="Tham chiếu bằng chứng / biên bản thực tế"
          name="evidence"
          minLength={10}
          maxLength={2000}
        />
      )}
      {['load', 'return'].includes(mode) && (
        <>
          {mode === 'load' && (
            <p>Nhập kết quả đếm thực tế. Người lập phiếu không được tự xác nhận bốc hàng.</p>
          )}
          {detail.lines.map((l) => (
            <Field
              key={l.id}
              label={`${l.item_code} · ${l.sku_code} / ${l.lot_code || 'không lô'} · ${l.unit_code} (${mode === 'load' ? 'khai báo ' + number(l.quantity) : 'còn được trả ' + number(Number(l.quantity) - Number(l.returned_quantity))})`}
              name={`qty-${l.id}`}
              type="number"
              min={mode === 'load' ? '0.000001' : '0'}
              step="0.000001"
              required={mode === 'load'}
            />
          ))}
          {mode === 'load' &&
            [...new Set(detail.lines.map((l) => l.item_code))].map((code) => (
              <fieldset key={code}>
                <legend>Đối chiếu kiện {code}</legend>
                <Field
                  label="Tổng số kiện thực đếm"
                  name={`count-${code}`}
                  type="number"
                  min="1"
                  step="1"
                />
                <Field
                  label="Khối lượng cân thực (kg)"
                  name={`weight-${code}`}
                  type="number"
                  min="0.000001"
                  step="0.000001"
                />
              </fieldset>
            ))}
        </>
      )}
      <button
        className="primary"
        type="submit"
        disabled={busy || (mode === 'external' && !external) || (mode === 'allocate' && !trip)}
      >
        {busy ? 'Đang đối soát…' : 'Xác nhận & ghi nhận'}
      </button>
    </form>
  );
}
export function ReceiptForm({ busy, onSubmit }) {
  return (
    <form
      className="wh-form"
      onSubmit={(e) => {
        e.preventDefault();
        const f = Object.fromEntries(new FormData(e.currentTarget));
        onSubmit(f.container, {
          shipmentCode: f.shipment,
          hubCode: f.hub,
          sealNumber: f.seal,
          parcelCount: Number(f.count),
          weightKg: Number(f.weight),
          evidenceReference: f.evidence
        });
      }}
    >
      <div>
        <h2>Nhận hàng thực tế tại hub</h2>
        <p>
          Thông báo hàng sắp đến không thay thế biên bản nhận. Sai niêm phong, số kiện hoặc cân nặng
          sẽ chặn xác nhận.
        </p>
      </div>
      <div className="wh-form-grid">
        <Field label="Container" name="container" />
        <Field label="Mã vận đơn" name="shipment" />
        <Field label="Hub nhận" name="hub" />
        <Field label="Số niêm phong thực tế" name="seal" />
        <Field label="Số kiện thực nhận" name="count" type="number" min="1" step="1" />
        <Field
          label="Khối lượng thực nhận (kg)"
          name="weight"
          type="number"
          min="0.000001"
          step="0.000001"
        />
      </div>
      <Field label="Tham chiếu biên bản nhận" name="evidence" minLength={10} />
      <button type="submit" className="primary" disabled={busy}>
        Xác nhận đã nhận hàng
      </button>
    </form>
  );
}
