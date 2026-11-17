import React, { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { Activity, ArrowRight, ArrowUpRight, BookOpen, CircleAlert, Headphones, RefreshCw } from 'lucide-react';
import { BRAND_ICON, BRAND_NAME } from '@/config/brand';
import { getHttpStatus, httpStatuses } from '@/config/httpStatus';
import { getDefaultPortalPath, useAuth } from '@/context/AuthContext';
import { api } from '@/services/api';
import ErrorReportModal from './ErrorReportModal';
import NotFoundPage from './NotFoundPage';
import './httpStatus.css';

function StatusChart({ code }) {
  return (
    <div className="http-chart" aria-hidden="true">
      <svg className="http-path" viewBox="0 0 480 320" preserveAspectRatio="xMidYMid slice" fill="none">
        <g stroke="currentColor" strokeWidth="1">
          <path d="M-35 130 72 30h66l64 62 90 1L425-40M-20 161 83 64h44l58 58h120L467-40M-10 189l102-95h22l58 57h142L490-18M181 345l51-51 57-1 95-92h66l47-49M145 342l77-77h57l92-92h70l42-42M102 351l114-114h55l93-91h65l60-60"/>
        </g>
        <path d="M-15 240h97l60-60h91l60-59h86l75-75" stroke="#a9da98" strokeWidth="3" strokeDasharray="6 5"/>
        <circle cx="142" cy="180" r="5" fill="#d4ecb7"/>
        <circle cx="379" cy="121" r="12" fill="#163f36" stroke="#d4ecb7" strokeWidth="2"/>
        <path d="M374 121h10" stroke="#d4ecb7" strokeWidth="2"/>
      </svg>
      <div className="http-code"><span>HTTP</span><b>{code}</b></div>
    </div>
  );
}

function ConnectionCheck() {
  const [pending, setPending] = useState(false);
  const [message, setMessage] = useState('');
  async function checkConnection() {
    setPending(true);
    setMessage('');
    try {
      const health = await api.getHealth({ signal: AbortSignal.timeout?.(8000) });
      setMessage(health?.status === 'UP' ? 'Đã kết nối được với dịch vụ xác thực.'
        : 'Dịch vụ xác thực chưa xác nhận sẵn sàng.');
    } catch {
      setMessage('Chưa kiểm tra được kết nối. Hãy thử lại sau.');
    } finally {
      setPending(false);
    }
  }
  return (
    <div className="http-check">
      <button type="button" onClick={checkConnection} disabled={pending}><RefreshCw size={16} />{pending ? 'Đang kiểm tra…' : 'Kiểm tra kết nối'}</button>
      <p role="status">{message}</p>
    </div>
  );
}

export default function SystemErrorPage({ errorCode }) {
  const { status } = useParams();
  const code = errorCode ?? status;
  const info = getHttpStatus(code);
  const { user } = useAuth();
  const [reportOpen, setReportOpen] = useState(false);
  if (code && !info) return <NotFoundPage />;

  const home = user ? getDefaultPortalPath(user) : '/';
  const homeLabel = user ? 'Về không gian làm việc' : 'Về trang chủ';
  const category = { 401: 'AUTH_EXPIRY', 403: 'ROLE_MISMATCH', 404: 'ROUTE_404' }[code]
    || (Number(code) >= 500 ? 'GATEWAY_500' : 'OTHER');

  return (
    <div className="http-screen">
      <header className="http-bar">
        <Link className="http-brand" to={home}><img src={BRAND_ICON} width="34" height="34" alt="" />{BRAND_NAME}</Link>
        <Link className="http-bar-link" to={info ? '/system-status' : home}>
          {info ? <BookOpen size={16} /> : <ArrowUpRight size={16} />}
          {info ? 'Tra cứu mã HTTP' : homeLabel}
        </Link>
      </header>
      {info ? (
        <main className="http-stage" key={code}>
          <article className="http-card">
            <StatusChart code={code} />
            <div className="http-content">
              <span className="http-label"><CircleAlert size={15} />{Number(code) >= 500 ? 'Phản hồi máy chủ' : 'Trạng thái yêu cầu'}</span>
              <h1>{info.title}</h1>
              <p className="http-detail">{info.detail}</p>
              <div className="http-guidance"><h2>Bước tiếp theo</h2><p>{info.guidance}</p></div>
              <div className="http-actions">
                <Link className="http-primary" to={String(code) === '401' ? '/login' : home}>
                  {String(code) === '401' ? 'Đăng nhập' : homeLabel}<ArrowRight size={17} />
                </Link>
                <button className="http-report" type="button" onClick={() => setReportOpen(true)}><Headphones size={17} /> Báo cáo sự cố</button>
              </div>
            </div>
          </article>
        </main>
      ) : (
        <main className="http-guide">
          <span className="http-label"><BookOpen size={16} /> Hỗ trợ vận hành</span>
          <h1>Tra cứu mã HTTP</h1>
          <p className="http-detail">Chọn mã xuất hiện trên màn hình để xem nguyên nhân và cách tiếp tục công việc.</p>
          {user && <ConnectionCheck />}
          {[4, 5].map(family => (
            <section key={family}>
              <h2>{family === 4 ? '4xx · Yêu cầu và truy cập' : '5xx · Phản hồi máy chủ'}</h2>
              <div className="http-index">
                {Object.entries(httpStatuses).filter(([key]) => key.startsWith(String(family))).map(([key, entry]) => (
                  <Link to={`/error/${key}`} key={key}><b>{key}</b>{entry.title}<ArrowUpRight size={16} /></Link>
                ))}
              </div>
            </section>
          ))}
        </main>
      )}
      <footer className="http-footer"><Activity size={15} /> {BRAND_NAME} <span> / </span> Hỗ trợ vận hành</footer>
      {reportOpen && info && <ErrorReportModal isOpen onClose={() => setReportOpen(false)} initialCategory={category}
        initialError={{ message: `HTTP ${code} · ${info.title}` }} contextPath={`/error/${code}`} />}
    </div>
  );
}
