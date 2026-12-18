import React, { useEffect, useState } from 'react';
import { FileCheck2, Send, Download } from 'lucide-react';
import { api } from '../../../services/api';

const STATUS = {
  NOT_ISSUED: 'Chờ phát hành hợp đồng',
  INVITED: 'Đã phát hành · chờ nhận hợp đồng',
  PENDING_REVIEW: 'Đang kiểm tra hợp đồng đã ký',
  APPROVED: 'Đã xác nhận hợp đồng gửi lại',
  REJECTED: 'Cần gửi lại hợp đồng'
};
const CHECKS = {
  signerAuthorityChecked: 'Đã đối chiếu người ký với người đại diện / ủy quyền đã được duyệt',
  signatureValidated:
    'Đã kiểm tra tính hợp lệ của chữ ký với đơn vị cấp chứng thư / bộ phận pháp chế',
  documentMatched: 'Đã đối chiếu toàn bộ nội dung với hợp đồng phát hành'
};

export async function readContractPdf(file) {
  if (!file || file.size > 2000000 || file.type !== 'application/pdf') {
    throw new Error('Chọn PDF tối đa 2 MB cho mỗi tài liệu.');
  }
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result).split(',')[1]);
    reader.onerror = () => reject(new Error('Không đọc được tài liệu.'));
    reader.readAsDataURL(file);
  });
}

export default function ContractVerificationPanel({ number, user, contractType = 'SPOT_TRIP' }) {
  const [review, setReview] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [signed, setSigned] = useState(null);
  const [checks, setChecks] = useState({});
  const [evidence, setEvidence] = useState('');
  const [reason, setReason] = useState('');
  const admin = user?.role === 'ADMIN';
  useEffect(() => {
    let active = true;
    setReview(null);
    setError('');
    api
      .getContractVerification(number)
      .then((r) => {
        if (active) setReview(r.result);
      })
      .catch((e) => {
        if (active) setError(e.message);
      });
    return () => {
      active = false;
    };
  }, [number]);
  const run = async (task) => {
    setBusy(true);
    setError('');
    try {
      await task();
      setReview((await api.getContractVerification(number)).result);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  const download = async (attachment = null) => {
    const data = (
      await (attachment === null
        ? api.getIssuedContract(number)
        : api.getContractReviewAttachment(number, attachment))
    ).result;
    const blob = new Blob([Uint8Array.from(atob(data), (c) => c.charCodeAt(0))], {
      type: 'application/pdf'
    });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = number + '.pdf';
    link.click();
    URL.revokeObjectURL(url);
    if (attachment === null && user?.role === 'CUSTOMER') {
      const digest = await crypto.subtle.digest(
        'SHA-256',
        Uint8Array.from(atob(data), (c) => c.charCodeAt(0))
      );
      const downloadedHash = Array.from(new Uint8Array(digest), (b) =>
        b.toString(16).padStart(2, '0')
      ).join('');
      await api.acknowledgeContractReceipt(number, downloadedHash);
    }
  };
  const submit = (event) => {
    event.preventDefault();
    run(async () =>
      api.submitContractVerification(number, {
        representativeName: review.approved_representative_name,
        documentSha256: review.document_sha256,
        signedPdfBase64: await readContractPdf(signed)
      })
    );
  };
  return (
    <section className="contract-verification" aria-label="Xác nhận hợp đồng gửi lại">
      <header>
        <FileCheck2 size={22} />
        <div>
          <h3>
            {contractType === 'MASTER_MSA'
              ? 'Xác nhận hợp đồng hợp tác chính thức'
              : 'Xác nhận hợp đồng từng chuyến'}
          </h3>
          <p role="status">
            {review
              ? review.status === 'INVITED' && review.email_status === 'SENT'
                ? 'Hợp đồng đã gửi qua email'
                : STATUS[review.status] || review.status
              : 'Đang tải hồ sơ…'}
          </p>
        </div>
      </header>
      <p>
        Gửi lại bản hợp đồng có chữ ký. Hệ thống đối chiếu bản phát hành và người đại diện đã duyệt
        trước khi xác nhận hợp đồng.
      </p>
      {review?.verification_method === 'MANUAL_INDEPENDENT_REVIEW' && (
        <p>
          Đã thẩm định độc lập theo biên bản xác minh. Chưa có kết quả xác thực chứng thư số tự
          động.
        </p>
      )}
      {error && (
        <p role="alert" className="contract-verification-error">
          {error}
        </p>
      )}
      {review?.rejection_reason && <p role="status">Yêu cầu bổ sung — {review.rejection_reason}</p>}
      {review?.status === 'NOT_ISSUED' && admin && (
        <button disabled={busy} onClick={() => run(() => api.inviteContract(number))}>
          <Send size={16} /> Phát hành hợp đồng
        </button>
      )}
      {review && review.status !== 'NOT_ISSUED' && (
        <button disabled={busy} onClick={() => run(() => download())}>
          <Download size={16} />{' '}
          {admin ? 'Tải hợp đồng đã phát hành' : 'Tải và xác nhận đã nhận qua cổng'}
        </button>
      )}
      <button disabled={busy} onClick={() => run(async () => {})}>
        Cập nhật trạng thái
      </button>
      {review?.portal_received_by_me && (
        <p role="status">Đã ghi nhận bạn nhận tài liệu qua cổng.</p>
      )}
      {review?.document_sha256 && (
        <p className="contract-verification-hash">
          Mã đối chiếu tài liệu <code>{review.document_sha256}</code>
        </p>
      )}
      {!admin &&
        (review?.status === 'REJECTED' || review?.status === 'INVITED') &&
        (review.email_status === 'SENT' || review.portal_received_by_me === true) && (
          <form onSubmit={submit}>
            <p>
              Người đại diện đã được duyệt{' '}
              <strong>
                {review.approved_representative_name ||
                  'Chưa có thông tin, cần cập nhật hồ sơ doanh nghiệp'}
              </strong>
            </p>
            <label>
              Hợp đồng đã ký · PDF tối đa 2 MB
              <input
                required
                type="file"
                accept="application/pdf"
                onChange={(e) => setSigned(e.target.files[0])}
              />
            </label>
            <p>Bản gửi lại được lưu riêng và kiểm tra với phiên bản đã phát hành.</p>
            <button type="submit" disabled={busy}>
              {busy ? 'Đang gửi…' : 'Gửi lại hợp đồng có chữ ký'}
            </button>
          </form>
        )}
      {review?.document_text_check && (
        <p role="status">
          {review.document_text_check === 'TEXT_MATCH'
            ? 'Đối chiếu tự động cho thấy văn bản trùng với bản phát hành.'
            : 'Bản gửi lại cần được đối chiếu trực quan với bản phát hành.'}{' '}
          Chữ ký được kiểm tra riêng trước khi xác nhận.
        </p>
      )}
      {admin && review?.status === 'PENDING_REVIEW' && (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            run(() =>
              api.reviewContractVerification(number, {
                approve: true,
                ...checks,
                evidenceReference: evidence
              })
            );
          }}
        >
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
            <button type="button" disabled={busy} onClick={() => run(() => download(false))}>
              Tải hợp đồng đã ký
            </button>
          </div>
          <p>
            Kiểm tra độc lập bản hợp đồng gửi lại. Người phát hành và người gửi không được tự xác
            nhận.
          </p>
          {Object.entries(CHECKS).map(([key, label]) => (
            <label key={key} className="contract-verification-check">
              <input
                required
                type="checkbox"
                checked={!!checks[key]}
                onChange={(e) => setChecks({ ...checks, [key]: e.target.checked })}
              />
              {label}
            </label>
          ))}
          <label>
            Tham chiếu biên bản xác minh / kết quả kiểm tra chứng thư
            <textarea
              required
              maxLength={2000}
              value={evidence}
              onChange={(e) => setEvidence(e.target.value)}
            />
          </label>
          <button type="submit" disabled={busy}>
            Xác nhận hợp đồng hợp lệ
          </button>
          <label>
            Nội dung cần ký hoặc gửi lại
            <textarea maxLength={2000} value={reason} onChange={(e) => setReason(e.target.value)} />
          </label>
          <button
            type="button"
            disabled={busy || !reason.trim()}
            onClick={() =>
              run(() => api.reviewContractVerification(number, { approve: false, reason }))
            }
          >
            Yêu cầu gửi lại hợp đồng
          </button>
        </form>
      )}
    </section>
  );
}
