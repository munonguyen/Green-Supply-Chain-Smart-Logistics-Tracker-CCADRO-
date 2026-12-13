import RelayRecoveryPanel from './RelayRecoveryPanel';
import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Activity,
  AlertTriangle,
  ArrowRight,
  CheckCircle2,
  Copy,
  GitBranch,
  HeartPulse,
  RefreshCw,
  Search,
  ShieldCheck
} from 'lucide-react';
import { Link } from 'react-router-dom';
import { api } from '../../../../services/api';
import { useRemoteList, useListPage } from '../../../../hooks/usePagedList';
import Pagination from '../../../../shared/components/pagination/Pagination';
import SearchField from '../../../../shared/components/search/SearchField';
import './observability.css';

const statusLabels = {
  UP: 'Hoạt động',
  NOT_READY: 'Chưa sẵn sàng',
  UNREACHABLE: 'Không kết nối',
  UNKNOWN: 'Chưa xác định',
  STARTED: 'Chưa có kết quả',
  COMMITTED: 'Đã commit',
  ROLLED_BACK: 'Đã rollback',
  REJECTED: 'Bị từ chối',
  DUPLICATE: 'Bản tin lặp',
  COMPLETED: 'Hoàn tất',
  AVAILABLE: 'Đã kết nối',
  UNAVAILABLE: 'Chưa kết nối',
  NOT_CONFIGURED: 'Chưa cấu hình',
  NOT_FOUND: 'Chưa tìm thấy',
  WARMING_UP: 'Đang khởi tạo',
  DISABLED: 'Đã tắt thu thập Kafka'
};
const operations = {
  INVOICE_CREATE: 'Tạo hóa đơn',
  PAYOS_CHECKOUT: 'Mở phiên PayOS',
  PAYOS_WEBHOOK: 'Đối soát PayOS',
  MANUAL_CONFIRM: 'Đối soát thủ công',
  LEGACY_WEBHOOK: 'Webhook đối tác',
  REFUND_RECONCILE: 'Đối soát hoàn tiền'
};
const num = (value) => (value == null ? '—' : Number(value).toLocaleString('vi-VN'));
const duration = (value) =>
  value == null
    ? '—'
    : Number(value) >= 1000
      ? `${(Number(value) / 1000).toFixed(2)} s`
      : `${Number(value).toFixed(1)} ms`;
const time = (value) => (value ? new Date(value).toLocaleTimeString('vi-VN') : 'Chưa ghi nhận');
function Badge({ value }) {
  return (
    <span
      className={`obs-badge tone-${['UP', 'COMMITTED', 'COMPLETED', 'AVAILABLE'].includes(value) ? 'good' : ['ROLLED_BACK', 'UNREACHABLE', 'REJECTED'].includes(value) ? 'bad' : 'muted'}`}
    >
      {statusLabels[value] || value || 'Chưa xác định'}
    </span>
  );
}
function SourceState({ data, children }) {
  return data?.status === 'AVAILABLE' ? (
    children
  ) : (
    <div className="obs-empty">
      <Activity size={24} />
      <strong>{statusLabels[data?.status] || 'Đang tải nguồn dữ liệu'}</strong>
      <p>Không thay dữ liệu thiếu bằng số 0. Kiểm tra nguồn thu thập và thời điểm lấy mẫu.</p>
    </div>
  );
}

export default function ObservabilityPage() {
  const [tab, setTab] = useState('workflow');
  const [data, setData] = useState({});
  const [busy, setBusy] = useState(false);
  const [errors, setErrors] = useState([]);
  const [query, setQuery] = useState('');
  const [outcome, setOutcome] = useState('ALL');
  const [hours, setHours] = useState(24);
  const [traceInput, setTraceInput] = useState('');
  const [selectedTrace, setSelectedTrace] = useState('');
  const [trace, setTrace] = useState(null);
  const [traceError, setTraceError] = useState('');
  const [traceBusy, setTraceBusy] = useState(false);
  const [copied, setCopied] = useState(false);
  const remote = useRemoteList(
    'financialAttempts',
    { q: query, outcome, hours },
    { refreshMs: 15000 }
  );
  const list = useListPage(remote.items, remote, [query, outcome]);
  const loading = useRef(null);
  const refreshGeneration = useRef(0);
  const refresh = useCallback(async () => {
    if (loading.current === hours) return;
    loading.current = hours;
    const generation = ++refreshGeneration.current;
    setBusy(true);
    const names = ['overview', 'health', 'latency', 'kafka'];
    const results = await Promise.allSettled([
      api.getFinancialObservability('overview', { hours }),
      api.getFinancialObservability('health'),
      api.getFinancialObservability('latency'),
      api.getFinancialObservability('kafka')
    ]);
    if (generation !== refreshGeneration.current) return;
    const failed = [];
    const updates = {};
    results.forEach((r, i) => {
      if (r.status === 'fulfilled') updates[names[i]] = r.value.result;
      else failed.push(`${names[i]}: ${r.reason.message}`);
    });
    setData((old) => ({ ...old, ...updates }));
    setErrors(failed);
    setBusy(false);
    loading.current = null;
  }, [hours]);
  useEffect(() => {
    refresh();
    const timer = setInterval(() => {
      if (!document.hidden) refresh();
    }, 15000);
    return () => clearInterval(timer);
  }, [refresh]);
  useEffect(() => {
    if (!selectedTrace) return undefined;
    let current = true;
    const controller = new AbortController();
    setTraceBusy(true);
    setTraceError('');
    setTrace(null);
    api
      .getFinancialTrace(selectedTrace, { signal: controller.signal })
      .then((r) => {
        if (current) setTrace(r.result);
      })
      .catch((error) => {
        if (current) setTraceError(error.message);
      })
      .finally(() => {
        if (current) setTraceBusy(false);
      });
    return () => {
      current = false;
      controller.abort();
    };
  }, [selectedTrace]);
  const openTrace = (id) => {
    if (!/^[a-f0-9]{32}$/.test(id)) {
      setTraceError('Nhập trace ID gồm 32 ký tự hex.');
      return;
    }
    setTraceInput(id);
    setSelectedTrace(id);
    setTab('traces');
  };
  const summary = data.overview?.summary;
  const services = data.health?.services || [];
  const ready = services.filter((s) => s.readiness === 'UP').length;
  const latency = data.latency?.services || [];
  const spanStart = trace?.trace?.spans?.length
    ? Math.min(...trace.trace.spans.map((s) => Number(s.startTimeNs) / 1e6))
    : 0;
  const traceLength = trace?.trace?.spans?.length
    ? Math.max(...trace.trace.spans.map((s) => Number(s.startTimeNs) / 1e6 + s.durationMs)) -
      spanStart
    : 1;
  return (
    <main className="page-body obs-page">
      <header className="obs-header">
        <div>
          <span className="obs-eyebrow">
            <Activity size={14} /> VERDANT / OPERATIONS INTELLIGENCE
          </span>
          <h1>Quan sát hệ thống</h1>
          <RelayRecoveryPanel />
          <p>Từ sức khỏe dịch vụ đến bằng chứng của từng giao dịch.</p>
        </div>
        <div className="obs-header-actions">
          <select
            aria-label="Khoảng thời gian quan sát"
            value={hours}
            onChange={(e) => setHours(Number(e.target.value))}
          >
            <option value={1}>1 giờ gần nhất</option>
            <option value={24}>24 giờ gần nhất</option>
            <option value={168}>7 ngày gần nhất</option>
          </select>
          <button
            className="btn btn-secondary"
            type="button"
            onClick={() => {
              refresh();
              remote.reload();
            }}
            disabled={busy}
          >
            <RefreshCw size={16} className={busy ? 'obs-spin' : ''} /> Cập nhật
          </button>
        </div>
      </header>
      <div className="obs-freshness">
        <span className="obs-live-dot" />
        Lấy mẫu mỗi 15 giây khi mở · Cập nhật {time(data.overview?.observedAt)}
        <Link to="/admin/data">
          Kiểm soát hồ sơ & email <ArrowRight size={14} />
        </Link>
      </div>
      {errors.length > 0 && (
        <div role="alert" className="obs-warning">
          <AlertTriangle size={17} />
          <span>Một phần dữ liệu chưa cập nhật. {errors.join(' · ')}</span>
        </div>
      )}
      {Number(data.overview?.journalFailuresSinceRestart) > 0 && (
        <div className="obs-warning" role="alert">
          Có {num(data.overview.journalFailuresSinceRestart)} lần không ghi được nhật ký từ khi
          instance khởi động. Không kết luận số lần thử đã được thu thập đầy đủ.
        </div>
      )}
      <section className="obs-questions" aria-label="Ba lớp quan sát">
        {[
          [
            'health',
            HeartPulse,
            '01',
            'Instance có hoạt động?',
            data.health?.status === 'AVAILABLE' ? `${ready}/${services.length}` : '—',
            'Sẵn sàng nhận yêu cầu'
          ],
          [
            'latency',
            Activity,
            '02',
            'Độ chậm lan tới đâu?',
            data.latency?.status === 'AVAILABLE' ? num(latency.length) : '—',
            'Dịch vụ có mẫu metric'
          ],
          [
            'traces',
            GitBranch,
            '03',
            'Request đã đi đâu?',
            num(summary?.attempts),
            'Lượt xử lý trong khoảng chọn'
          ]
        ].map(([key, Icon, index, title, value, caption]) => (
          <button
            className={`obs-question ${tab === key ? 'is-selected' : ''}`}
            type="button"
            onClick={() => setTab(key)}
            key={key}
          >
            <div>
              <Icon size={22} />
              <span>{index}</span>
            </div>
            <h2>{title}</h2>
            <strong>{value}</strong>
            <p>{caption}</p>
            <span className="obs-question-link">
              Mở chi tiết <ArrowRight size={15} />
            </span>
          </button>
        ))}
      </section>
      <div className="obs-tabs" role="tablist" aria-label="Lớp dữ liệu quan sát">
        {[
          ['workflow', 'Nghiệp vụ thanh toán'],
          ['health', 'Liveness / Readiness'],
          ['latency', 'Độ trễ dịch vụ'],
          ['traces', 'Trace & log'],
          ['kafka', 'Kafka & hàng đợi']
        ].map(([key, label]) => (
          <button
            key={key}
            type="button"
            role="tab"
            aria-selected={tab === key}
            onClick={() => setTab(key)}
          >
            {label}
          </button>
        ))}
      </div>
      {tab === 'workflow' && (
        <>
          <section className="obs-metrics" aria-label="Kết quả nghiệp vụ">
            {[
              ['Lần thử', summary?.attempts, 'Mọi lượt vào xử lý'],
              [
                'Transition đã commit',
                summary?.committedTransitions,
                'Đếm ledger cùng transaction'
              ],
              ['Đã rollback', summary?.rolled_back, 'Nhật ký tồn tại ngoài rollback'],
              ['Bản tin lặp', summary?.duplicates, 'Không tính thêm thành công']
            ].map(([title, value, caption]) => (
              <article key={title}>
                <span>{title}</span>
                <strong>{num(value)}</strong>
                <small>{caption}</small>
              </article>
            ))}
          </section>
          <section className="obs-panel">
            <header>
              <div>
                <h2>Dòng tiền có bằng chứng</h2>
                <p>
                  Chữ ký được thẩm định trước khi mở phiên thanh toán. Chỉ ghi nhận PAID sau đối
                  soát phía máy chủ.
                </p>
              </div>
              <ShieldCheck size={23} />
            </header>
            <div className="obs-flow">
              {[
                'Hợp đồng được duyệt',
                'Phiên PayOS',
                'Webhook hợp lệ',
                'Đối soát đủ tiền',
                'Commit + outbox',
                'Kafka → inbox',
                'Email xác nhận'
              ].map((step, i) => (
                <React.Fragment key={step}>
                  <div>
                    <span>{String(i + 1).padStart(2, '0')}</span>
                    {step}
                  </div>
                  {i < 6 && <ArrowRight size={15} />}
                </React.Fragment>
              ))}
            </div>
          </section>
          <section className="obs-panel">
            <header>
              <div>
                <h2>Count theo từng transition</h2>
                <p>
                  Attempt và rollback không suy ra từ trạng thái cuối của đơn. Bản ghi chưa kết thúc
                  vẫn được giữ để đối soát.
                </p>
              </div>
              <span className="obs-small">p95 thao tác: {duration(summary?.p95_ms)}</span>
            </header>
            <div className="obs-table-scroll">
              <table>
                <thead>
                  <tr>
                    <th>Thao tác</th>
                    <th>Transition</th>
                    <th>Lần thử</th>
                    <th>Commit</th>
                    <th>Rollback</th>
                  </tr>
                </thead>
                <tbody>
                  {data.overview?.transitions?.map((row) => (
                    <tr key={`${row.operation}-${row.from_state}-${row.to_state}`}>
                      <td>{operations[row.operation] || row.operation}</td>
                      <td>
                        <span className="obs-transition">
                          {row.from_state}
                          <ArrowRight size={13} />
                          {row.to_state}
                        </span>
                      </td>
                      <td>{num(row.attempted)}</td>
                      <td className="obs-positive">{num(row.committed)}</td>
                      <td className={Number(row.rolled_back) > 0 ? 'obs-negative' : ''}>
                        {num(row.rolled_back)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {!data.overview?.transitions?.length && (
              <div className="obs-empty">
                Chưa có transition được ghi nhận trong khoảng chọn. Dữ liệu lịch sử trước khi bật
                quan sát không được suy diễn lại.
              </div>
            )}
          </section>
        </>
      )}
      {tab === 'health' && (
        <section className="obs-panel">
          <header>
            <div>
              <h2>Sống và sẵn sàng là hai câu hỏi khác nhau</h2>
              <p>
                Liveness chỉ đo trạng thái tiến trình. Readiness kiểm tra kho dữ liệu đồng bộ cần
                thiết; lỗi Kafka không tự làm tiến trình thanh toán bị khởi động lại.
              </p>
            </div>
            <span className="obs-small">Mẫu {time(data.health?.observedAt)}</span>
          </header>
          <SourceState data={data.health}>
            <div className="obs-table-scroll">
              <table>
                <thead>
                  <tr>
                    <th>Dịch vụ</th>
                    <th>Liveness</th>
                    <th>Readiness</th>
                    <th>Phạm vi</th>
                  </tr>
                </thead>
                <tbody>
                  {services.map((service) => (
                    <tr key={service.service}>
                      <td className="obs-service">
                        <span />
                        {service.service}
                      </td>
                      <td>
                        <Badge value={service.liveness} />
                      </td>
                      <td>
                        <Badge value={service.readiness} />
                      </td>
                      <td>Endpoint đã cấu hình</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </SourceState>
          <footer>
            Danh sách endpoint cấu hình; không phải thống kê toàn bộ replica trong cluster.
          </footer>
        </section>
      )}
      {tab === 'latency' && (
        <section className="obs-panel">
          <header>
            <div>
              <h2>Vùng ảnh hưởng của độ chậm</h2>
              <p>
                Metric Prometheus trong cửa sổ 5 phút; tách khỏi độ trễ của probe. Không gồm kết nối
                SSE kéo dài.
              </p>
            </div>
            <Badge value={data.latency?.status} />
          </header>
          <SourceState data={data.latency}>
            <div className="obs-table-scroll">
              <table>
                <thead>
                  <tr>
                    <th>Dịch vụ</th>
                    <th>p95 request</th>
                    <th>Request / giây</th>
                    <th>Lỗi 5xx / giây</th>
                  </tr>
                </thead>
                <tbody>
                  {latency.map((row) => (
                    <tr key={row.service}>
                      <td>{row.service}</td>
                      <td>
                        <div className="obs-latency-value">
                          <strong>
                            {duration(row.p95Seconds == null ? null : row.p95Seconds * 1000)}
                          </strong>
                          <span
                            style={{ width: `${Math.min(100, (row.p95Seconds || 0) * 25)}%` }}
                          />
                        </div>
                      </td>
                      <td>
                        {row.requestsPerSecond == null
                          ? '—'
                          : Number(row.requestsPerSecond).toFixed(2)}
                      </td>
                      <td className={row.errorsPerSecond > 0 ? 'obs-negative' : ''}>
                        {row.errorsPerSecond == null ? '—' : Number(row.errorsPerSecond).toFixed(2)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {!latency.length && (
              <div className="obs-empty">
                Nguồn đã kết nối nhưng chưa đủ mẫu request trong cửa sổ 5 phút.
              </div>
            )}
          </SourceState>
        </section>
      )}
      {(tab === 'workflow' || tab === 'traces') && (
        <section className="obs-panel">
          <header>
            <div>
              <h2>
                {tab === 'traces' ? 'Tìm đường đi của một request' : 'Các lượt xử lý gần đây'}
              </h2>
              <p>
                Trace ID nối log và span. Mã giao dịch nối các request độc lập của cùng một nghiệp
                vụ.
              </p>
            </div>
          </header>
          <div className="obs-toolbar">
            <SearchField
              label="Tìm lượt xử lý"
              value={query}
              onValueChange={setQuery}
              placeholder="Mã giao dịch hoặc trace ID…"
            />
            <select
              aria-label="Kết quả xử lý"
              value={outcome}
              onChange={(e) => setOutcome(e.target.value)}
            >
              <option value="ALL">Tất cả kết quả</option>
              {['COMMITTED', 'ROLLED_BACK', 'REJECTED', 'DUPLICATE', 'STARTED'].map((key) => (
                <option value={key} key={key}>
                  {statusLabels[key]}
                </option>
              ))}
            </select>
          </div>
          <div className="obs-table-scroll">
            <table>
              <thead>
                <tr>
                  <th>Thời điểm</th>
                  <th>Thao tác / giao dịch</th>
                  <th>Kết quả</th>
                  <th>Thời gian</th>
                  <th>Trace</th>
                </tr>
              </thead>
              <tbody>
                {list.items.map((row) => (
                  <tr key={row.id}>
                    <td>{time(row.started_at)}</td>
                    <td>
                      <strong>{operations[row.operation] || row.operation}</strong>
                      <small>{row.reference || 'Chưa phát sinh mã giao dịch'}</small>
                    </td>
                    <td>
                      <Badge value={row.effective_outcome || row.outcome} />
                    </td>
                    <td>{duration(row.duration_ms)}</td>
                    <td>
                      {row.trace_id ? (
                        <button
                          className="obs-trace-link"
                          type="button"
                          title={row.trace_id}
                          onClick={() => openTrace(row.trace_id)}
                        >
                          {row.trace_id.slice(0, 12)}… <ArrowRight size={13} />
                        </button>
                      ) : (
                        <span className="obs-small">Chưa có trace ID</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination {...list} label="lượt xử lý thanh toán" />
        </section>
      )}
      {tab === 'traces' && (
        <section className="obs-panel">
          <header>
            <div>
              <h2>Trace explorer</h2>
              <p>Waterfall từ Tempo, log từ Loki và nhật ký nghiệp vụ được hiển thị riêng.</p>
            </div>
            <GitBranch size={23} />
          </header>
          <form
            className="obs-trace-search"
            onSubmit={(e) => {
              e.preventDefault();
              openTrace(traceInput.trim().toLowerCase());
            }}
          >
            <SearchField
              label="Trace ID"
              value={traceInput}
              onValueChange={setTraceInput}
              placeholder="32 ký tự hex"
            />
            <button className="btn btn-primary" type="submit" disabled={traceBusy}>
              <Search size={15} /> Tra cứu
            </button>
          </form>
          {traceError && (
            <p role="alert" className="obs-negative">
              {traceError}
            </p>
          )}
          {traceBusy && (
            <div role="status" className="obs-empty">
              Đang nối các dấu vết của request…
            </div>
          )}
          {!trace && !traceBusy && (
            <div className="obs-empty">
              <GitBranch size={30} />
              <strong>Chọn một request để bắt đầu</strong>
              <p>
                Một trace có thể đi qua gateway, dịch vụ thanh toán, outbox và consumer bất đồng bộ.
              </p>
            </div>
          )}
          {trace && (
            <>
              <div className="obs-trace-caption">
                <code>{trace.traceId}</code>
                <button
                  type="button"
                  onClick={async () => {
                    try {
                      await navigator.clipboard.writeText(trace.traceId);
                      setCopied(true);
                    } catch {
                      setCopied(false);
                    }
                  }}
                >
                  <Copy size={14} />
                  {copied ? 'Đã sao chép' : 'Sao chép'}
                </button>
                <span>{trace.trace?.spans?.length || 0} span</span>
              </div>
              <h3>Đường đi phân tán</h3>
              <SourceState data={trace.trace}>
                <div className="obs-waterfall">
                  {trace.trace.spans?.map((span) => (
                    <div className="obs-span" key={`${span.spanId}-${span.service}`}>
                      <div>
                        <strong>{span.service}</strong>
                        <small>{span.name}</small>
                      </div>
                      <div className="obs-span-track">
                        <span
                          className={span.error ? 'is-error' : ''}
                          style={{
                            marginLeft: `${Math.max(0, ((Number(span.startTimeNs) / 1e6 - spanStart) / Math.max(1, traceLength)) * 100)}%`,
                            width: `${Math.max(0.5, Math.min(100, (span.durationMs / Math.max(1, traceLength)) * 100))}%`
                          }}
                        />
                      </div>
                      <span>{duration(span.durationMs)}</span>
                    </div>
                  ))}
                </div>
              </SourceState>
              <h3>Nhật ký có cùng trace ID</h3>
              <SourceState data={trace.logs}>
                <div className="obs-log-list">
                  {trace.logs.entries?.map((log, i) => (
                    <div key={`${log.timestamp}-${i}`}>
                      <time>{time(log.timestamp)}</time>
                      <Badge value={log.level} />
                      <strong>{log.service}</strong>
                      <code>{log.message}</code>
                    </div>
                  ))}
                  {!trace.logs.entries?.length && (
                    <p>
                      Chưa tìm thấy log trong cửa sổ lưu trữ. Kiểm tra bộ thu và thời gian đồng bộ.
                    </p>
                  )}
                </div>
              </SourceState>
              <h3>Bằng chứng nghiệp vụ</h3>
              <div className="obs-business-trace">
                {trace.business.map((row) => (
                  <article key={row.id}>
                    <CheckCircle2 size={17} />
                    <div>
                      <strong>{operations[row.operation] || row.operation}</strong>
                      <span>
                        {row.reference || 'Không có mã giao dịch'} · {duration(row.duration_ms)}
                      </span>
                    </div>
                    <Badge value={row.outcome} />
                  </article>
                ))}
                {!trace.business.length && (
                  <p>Trace này không có thao tác tài chính được ghi trong journal.</p>
                )}
              </div>
            </>
          )}
        </section>
      )}
      {tab === 'kafka' && (
        <>
          <section className="obs-kafka-policy">
            <div>
              <span className="obs-eyebrow">CHÍNH SÁCH ĐÃ CHỌN</span>
              <h2>At least once, xử lý có chống trùng</h2>
              <p>
                Ghi inbox thành công rồi mới ACK. Bản tin lỗi chỉ được bỏ qua sau khi DLT được
                broker xác nhận; lỗi tạm thời được thử lại có giới hạn.
              </p>
            </div>
            <dl>
              <div>
                <dt>AckMode</dt>
                <dd>RECORD</dd>
              </div>
              <div>
                <dt>Auto commit</dt>
                <dd>Tắt</dd>
              </div>
              <div>
                <dt>Offset commit</dt>
                <dd>Đồng bộ</dd>
              </div>
              <div>
                <dt>Retry</dt>
                <dd>Tối đa 3 lần</dd>
              </div>
            </dl>
          </section>
          <section className="obs-metrics">
            {[
              ['Outbox chờ publish', data.overview?.outbox?.pending, 'Đã lưu bền vững trong DB'],
              [
                'Outbox cần xử lý',
                data.overview?.outbox?.failed,
                'Không được suy thành gửi thành công'
              ],
              ['Email đang chờ', data.overview?.email?.pending, 'Inbox / worker xử lý'],
              [
                'Email cần đối soát',
                data.overview?.email?.review_required,
                'Trạng thái nhà cung cấp chưa rõ'
              ]
            ].map(([label, value, caption]) => (
              <article key={label}>
                <span>{label}</span>
                <strong>{num(value)}</strong>
                <small>{caption}</small>
              </article>
            ))}
          </section>
          <section className="obs-panel">
            <header>
              <div>
                <h2>Offset và consumer lag</h2>
                <p>
                  Committed offset là vị trí tiếp theo sẽ đọc. Không có offset không đồng nghĩa với
                  lag bằng 0.
                </p>
              </div>
              <span className="obs-small">Mẫu {time(data.kafka?.observedAt)}</span>
            </header>
            <SourceState data={data.kafka}>
              <div className="obs-table-scroll">
                <table>
                  <thead>
                    <tr>
                      <th>Consumer group / topic</th>
                      <th>Partition</th>
                      <th>Log end</th>
                      <th>Committed</th>
                      <th>Lag</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.kafka?.partitions?.map((row) => (
                      <tr key={`${row.group}-${row.topic}-${row.partition}`}>
                        <td>
                          <strong>{row.group}</strong>
                          <small>{row.topic}</small>
                        </td>
                        <td>{row.partition}</td>
                        <td>{num(row.logEndOffset)}</td>
                        <td>{num(row.committedOffset)}</td>
                        <td>
                          {num(row.lag)}
                          {row.status !== 'AVAILABLE' && (
                            <small>
                              {row.status === 'NO_COMMITTED_OFFSET' ? 'Chưa có offset' : row.status}
                            </small>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </SourceState>
          </section>
        </>
      )}
      <footer className="obs-page-note">
        <ShieldCheck size={15} /> Metric và trace giải thích hành vi; trạng thái tài chính và ledger
        giao dịch xác nhận kết quả nghiệp vụ.
      </footer>
    </main>
  );
}
