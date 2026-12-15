import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ArrowRight,
  Check,
  CheckCircle2,
  Clock,
  Download,
  ExternalLink,
  FileCheck,
  FileText,
  LockKeyhole,
  Mail,
  RefreshCw,
  ShieldCheck,
  X
} from 'lucide-react';
import { api } from '../../../services/api';
import { BRAND_NAME } from '../../../config/brand';
import './payment-checkout.css';
const money = (value) =>
  value == null ? 'Chờ phát hành hóa đơn' : `${Number(value).toLocaleString('vi-VN')} ₫`;
const labels = {
  INVITED: 'Chờ bản hợp đồng có chữ ký',
  PENDING_REVIEW: 'Đang thẩm định bản ký',
  REJECTED: 'Cần bổ sung hợp đồng',
  APPROVED: 'Đã thẩm định độc lập',
  PROVIDER_ACCEPTED: 'Nhà cung cấp đã tiếp nhận',
  DELIVERED: 'Đã xác nhận giao email',
  PENDING: 'Đang chờ xử lý',
  PROCESSING: 'Đang xử lý',
  QUEUED: 'Đã vào hàng đợi',
  REVIEW_REQUIRED: 'Cần đối soát gửi email',
  FAILED: 'Gửi email chưa thành công'
};
export default function PaymentCheckoutExperience({
  invoice,
  order,
  user,
  onClose,
  onCreateInvoice
}) {
  const [journey, setJourney] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [traceId, setTraceId] = useState('');
  const [working, setWorking] = useState(false);
  const [download, setDownload] = useState('');
  const generation = useRef(0);
  const dialog = useRef(null);
  const mounted = useRef(true);
  const closeAction = useRef(onClose);
  closeAction.current = onClose;
  const returnFocus = useRef(document.activeElement);
  const code = invoice?.transactionCode;
  const pollStatus = useRef(null);
  pollStatus.current = journey;
  const refresh = useCallback(async () => {
    if (!code) return;
    const epoch = ++generation.current;
    setLoading(true);
    try {
      const response = await api.getPaymentJourney(code);
      if (epoch === generation.current) {
        setJourney(response.result);
        setError('');
      }
    } catch (e) {
      if (epoch === generation.current) {
        setError(e.message);
        setTraceId(e.traceId || '');
      }
    } finally {
      if (epoch === generation.current) setLoading(false);
    }
  }, [code]);
  useEffect(() => {
    const requests = generation;
    setJourney(null);
    refresh();
    const timer = setInterval(() => {
      const latest = pollStatus.current;
      const state = latest?.invoice?.payment_status;
      const email = latest?.email?.inbox_status || latest?.email?.delivery_status;
      const finished = ['REFUNDED', 'CANCELLED'].includes(state) ||
        (state === 'PAID' && ['PROVIDER_ACCEPTED', 'DELIVERED'].includes(email));
      if (!document.hidden && !finished) refresh();
    }, 30000);
    return () => {
      requests.current++;
      clearInterval(timer);
    };
  }, [refresh]);
  useEffect(() => {
    mounted.current = true;
    const previous = returnFocus.current;
    const overlay = dialog.current;
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    overlay?.querySelector('button')?.focus();
    const handler = (e) => {
      if (e.key === 'Escape') {
        closeAction.current();
        return;
      }
      if (e.key !== 'Tab' || !overlay) return;
      const nodes = [
        ...overlay.querySelectorAll(
          'button:not(:disabled),a[href],input:not(:disabled),select:not(:disabled),[tabindex="0"]'
        )
      ];
      if (!nodes.length) return;
      const first = nodes[0],
        last = nodes[nodes.length - 1];
      if (e.shiftKey && document.activeElement === first) {
        e.preventDefault();
        last.focus();
      } else if (!e.shiftKey && document.activeElement === last) {
        e.preventDefault();
        first.focus();
      }
    };
    window.addEventListener('keydown', handler);
    return () => {
      mounted.current = false;
      window.removeEventListener('keydown', handler);
      document.body.style.overflow = overflow;
      if (previous?.isConnected) previous.focus();
    };
  }, []);

  const current = journey?.invoice;
  const paid = Boolean(journey?.paymentEvidenceAvailable);
  const emailStatus = journey?.email?.inbox_status || journey?.email?.delivery_status;
  const accepted = ['PROVIDER_ACCEPTED', 'DELIVERED'].includes(emailStatus);
  const refunded = current?.payment_status === 'REFUNDED';
  const net30 = current?.payment_status === 'NET30_CREDIT';
  const cancelled = current?.payment_status === 'CANCELLED';
  const unknown = journey?.provider?.provider_state === 'UNKNOWN';
  const reconcile = async () => {
    setWorking(true); setError('');
    try { await api.reconcilePayment(code); await refresh(); }
    catch (e) { setError(e.message); setTraceId(e.traceId || ''); await refresh(); }
    finally { setWorking(false); }
  };
  const begin = async () => {
    setWorking(true);
    setError('');
    setTraceId('');
    try {
      if (!code) {
        await onCreateInvoice(order, {
          paymentMethod: 'VIETQR_NAPAS',
          payerName: user?.companyName || user?.fullName,
          instantConfirm: false
        });
        return;
      }
      const response = await api.createPaymentCheckoutSession(code, 'PAYOS');
      const url = new URL(response.result.checkoutUrl);
      if (url.protocol !== 'https:' || url.hostname !== 'pay.payos.vn')
        throw new Error('Đường dẫn thanh toán chưa hợp lệ.');
      if (mounted.current) window.location.assign(url.href);
    } catch (e) {
      setError(e.message);
      setTraceId(e.traceId || '');
    } finally {
      setWorking(false);
    }
  };
  const downloadDocument = async (kind) => {
    setDownload(kind);
    setError('');
    try {
      const result = await api.getPaymentEvidence(code);
      const evidence = result.result;
      const b64 = kind === 'contract' ? evidence.contract_pdf_base64 : evidence.receipt_pdf_base64;
      if (!b64) throw new Error('Tài liệu chưa sẵn sàng.');
      const bytes = Uint8Array.from(atob(b64), (c) => c.charCodeAt(0));
      const url = URL.createObjectURL(new Blob([bytes], { type: 'application/pdf' }));
      const link = document.createElement('a');
      link.href = url;
      link.download = `${kind === 'contract' ? 'Hop-dong' : 'Bien-nhan'}-${code}.pdf`;
      link.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      setError(e.message);
      setTraceId(e.traceId || '');
    } finally {
      setDownload('');
    }
  };
  const steps = [
    {
      title: 'Thẩm định hợp đồng',
      detail: labels[journey?.contract?.review_status] || 'Kiểm tra bản ký gửi lại',
      done: journey?.contractApproved,
      Icon: FileCheck
    },
    {
      title: 'Thanh toán qua PayOS',
      detail: paid
        ? 'Đã đối soát phía máy chủ'
        : net30
          ? 'Theo điều khoản công nợ'
          : 'Mở trang thanh toán bảo mật',
      done: paid,
      Icon: LockKeyhole
    },
    {
      title: 'Ghi nhận & đối soát',
      detail: paid ? 'Giao dịch và bằng chứng đã lưu' : 'Chờ PayOS xác nhận và đối soát đủ tiền',
      done: paid,
      Icon: ShieldCheck
    },
    {
      title: 'Email xác nhận',
      detail: labels[emailStatus] || 'Chỉ gửi sau khi giao dịch được ghi nhận',
      done: accepted,
      Icon: Mail
    }
  ];
  return (
    <div
      className="checkout-overlay"
      role="dialog"
      aria-modal="true"
      aria-labelledby="checkout-title"
    >
      <section className="checkout-dialog" ref={dialog}>
        <header className="checkout-header">
          <div>
            <span className="checkout-brand">
              <ShieldCheck size={17} />
              {BRAND_NAME} · SECURE BILLING
            </span>
            <h2 id="checkout-title">
              {paid ? 'Thanh toán đã được ghi nhận' : 'Hoàn tất thanh toán'}
            </h2>
            <p>
              {invoice?.shipmentCode || order?.shipmentCode} ·{' '}
              {user?.companyName || 'Doanh nghiệp của bạn'}
            </p>
          </div>
          <button type="button" aria-label="Đóng cửa sổ thanh toán" onClick={onClose}>
            <X size={20} />
          </button>
        </header>
        <div className="checkout-content">
          <div className="checkout-main">
            <div className={`checkout-status ${paid ? 'is-paid' : ''}`}>
              <div>{paid ? <CheckCircle2 size={23} /> : <Clock size={23} />}</div>
              <section>
                <strong>
                  {paid
                    ? 'Đã xác minh giao dịch'
                    : cancelled
                      ? 'Hóa đơn đã hủy'
                      : journey?.needsReconciliation
                      ? 'Giao dịch cần đối soát'
                      : refunded
                        ? 'Đã ghi nhận bút toán hoàn tiền'
                        : net30
                          ? 'Hóa đơn theo điều khoản công nợ'
                          : 'Sẵn sàng cho bước tiếp theo'}
                </strong>
                <p>
                  {paid
                    ? 'Đã đối soát giao dịch, hóa đơn và hồ sơ lưu trữ.'
                    : 'Theo dõi từng bước xử lý ngay tại đây. Hệ thống tự cập nhật khi có kết quả.'}
                </p>
              </section>
            </div>
            <div className="checkout-section-title">
              <h3>Tiến trình hồ sơ</h3>
              <span>{steps.filter((s) => s.done).length}/4 bước</span>
            </div>
            <ol className="checkout-steps">
              {steps.map(({ title, detail, done, Icon }, i) => (
                <li className={done ? 'done' : ''} key={title}>
                  <span className="checkout-step-icon">
                    {done ? <Check size={17} /> : <Icon size={17} />}
                  </span>
                  <div>
                    <strong>{title}</strong>
                    <p>{detail}</p>
                    {i === 0 && journey?.contract?.contract_number && (
                      <code>{journey.contract.contract_number}</code>
                    )}
                  </div>
                  {done && <span className="checkout-step-complete">Đã xác nhận</span>}
                </li>
              ))}
            </ol>
            {code && !journey && !error && (
              <p role="status" className="checkout-muted">
                Đang kiểm tra hóa đơn và điều kiện thanh toán…
              </p>
            )}
            {journey && !journey.gatewayConfigured && !paid && (
              <div className="checkout-note">
                <LockKeyhole size={17} />
                <p>
                  Cổng PayOS đang chờ cấu hình. Hóa đơn vẫn được giữ; liên hệ đơn vị vận tải để được
                  hỗ trợ.
                </p>
              </div>
            )}
            {unknown && (
              <div className="checkout-note is-warning" role="status">
                Chưa rõ kết quả từ PayOS. Nếu đã chuyển tiền, không chuyển lại. Dùng nút đối soát để kiểm tra cùng mã đơn.
              </div>
            )}
            {journey?.canReconcile && (
              <button className="checkout-primary" type="button" disabled={working} onClick={reconcile}>
                <RefreshCw size={17} /> {working ? 'Đang đối soát…' : 'Đối soát PayOS'}
              </button>
            )}
            {journey?.needsReconciliation && (
              <div className="checkout-note is-warning">
                Giao dịch cần đơn vị vận tải kiểm tra. Không thanh toán lại khi kết quả chưa rõ;
                biên nhận chỉ có khi máy chủ xác nhận đủ bằng chứng.
              </div>
            )}
            {paid && (
              <div className="checkout-documents">
                <h3>Hồ sơ giao dịch</h3>
                {[
                  ['contract', 'Hợp đồng đã lưu'],
                  ['receipt', 'Biên nhận thanh toán']
                ].map(([kind, label]) => (
                  <button
                    type="button"
                    key={kind}
                    disabled={Boolean(download)}
                    onClick={() => downloadDocument(kind)}
                  >
                    <FileText size={18} />
                    <span>
                      {label}
                      <small>PDF · tải khi bạn yêu cầu</small>
                    </span>
                    <Download size={16} />
                  </button>
                ))}
              </div>
            )}
          </div>
          <aside className="checkout-invoice">
            <span className="checkout-overline">CHI TIẾT HÓA ĐƠN</span>
            <h3>{current?.invoice_number || invoice?.invoiceNumber || 'Hóa đơn mới'}</h3>
            <dl>
              <div>
                <dt>Cước vận tải</dt>
                <dd>{money(current?.base_freight_vnd ?? invoice?.baseFreightVnd)}</dd>
              </div>
              <div>
                <dt>Chiết khấu xanh</dt>
                <dd>{money(current?.green_esg_discount_vnd ?? invoice?.greenEsgDiscountVnd)}</dd>
              </div>
              <div>
                <dt>Thuế VAT</dt>
                <dd>{money(current?.vat_amount_vnd ?? invoice?.vatAmountVnd)}</dd>
              </div>
            </dl>
            <div className="checkout-total">
              <span>Tổng thanh toán</span>
              <strong>{money(current?.total_amount_vnd ?? invoice?.totalAmountVnd)}</strong>
              <small>Đơn vị tiền tệ VND</small>
            </div>
            {code && <code className="checkout-reference">{code}</code>}
            {!paid && !refunded && !net30 && !cancelled && (
              <button
                className="checkout-primary"
                type="button"
                disabled={working || Boolean(code && !journey?.canCheckout)}
                onClick={begin}
              >
                {working ? 'Đang xử lý…' : code ? 'Tiếp tục với PayOS' : 'Phát hành hóa đơn'}
                {code ? <ExternalLink size={17} /> : <ArrowRight size={17} />}
              </button>
            )}
            {net30 && (
              <p className="checkout-muted">
                Công nợ được xử lý theo hợp đồng đã duyệt. Không mở phiên thanh toán PayOS từ hóa
                đơn công nợ này.
              </p>
            )}
            <div className="checkout-trust">
              <LockKeyhole size={13} />
              <p>Không nhập thông tin thẻ tại đây. Việc thanh toán diễn ra trên tên miền PayOS.</p>
            </div>
          </aside>
        </div>
        {error && (
          <div className="checkout-error" role="alert">
            <strong>{error}</strong>
            {traceId && <code>Mã hỗ trợ: {traceId}</code>}
          </div>
        )}
        <footer className="checkout-footer">
          <span>
            <span className="checkout-live-dot" />
            {journey
              ? `Cập nhật ${new Date(journey.observedAt).toLocaleTimeString('vi-VN')}`
              : 'Chờ dữ liệu máy chủ'}
          </span>
          <button type="button" disabled={loading || !code} onClick={refresh}>
            <RefreshCw size={13} /> Kiểm tra lại
          </button>
        </footer>
      </section>
    </div>
  );
}
