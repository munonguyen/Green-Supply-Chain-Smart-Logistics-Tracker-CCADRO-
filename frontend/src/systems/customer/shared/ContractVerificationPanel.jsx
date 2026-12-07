import React, { useEffect, useState } from 'react';
import { FileCheck2, Send, Download } from 'lucide-react';
import { api } from '../../../services/api';

const STATUS = {
  NOT_ISSUED: 'Chờ phát hành hợp đồng',
  INVITED: 'Đã xếp hàng gửi hợp đồng',
  PENDING_REVIEW: 'Đang thẩm định hồ sơ',
  APPROVED: 'Đã thẩm định độc lập',
  REJECTED: 'Cần bổ sung hồ sơ'
};
const CHECKS = {
  companyRegistryChecked: 'Đã đối chiếu đăng ký doanh nghiệp và mã số thuế',
  signerAuthorityChecked: 'Đã xác minh độc lập người đại diện và giấy ủy quyền',
  signatureValidated:
    'Đã kiểm tra tính hợp lệ của chữ ký với đơn vị cấp chứng thư / bộ phận pháp chế',
  documentMatched: 'Đã đối chiếu toàn bộ nội dung với hợp đồng phát hành'
};

async function pdf(file) {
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

export default function ContractVerificationPanel({ number, user }) {
  const [review, setReview] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [name, setName] = useState('');
  const [authority, setAuthority] = useState('');
  const [signed, setSigned] = useState(null);
  const [proof, setProof] = useState(null);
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
  };
  const submit = (event) => {
    event.preventDefault();
    run(async () =>
      api.submitContractVerification(number, {
        representativeName: name,
        authorityReference: authority,
        documentSha256: review.document_sha256,
        signedPdfBase64: await pdf(signed),
        authorityPdfBase64: await pdf(proof)
      })
    );
  };
  return (
    <section className="contract-verification" aria-label="Xác minh hợp đồng">
      <header>
        <FileCheck2 size={22} />
        <div>
          <h3>Xác minh hợp đồng doanh nghiệp</h3>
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
        Doanh nghiệp nộp hợp đồng do người có thẩm quyền ký và hồ sơ đại diện. Nhân sự độc lập thẩm
        định trước khi mở thanh toán.
      </p>
      {error && (
        <p role="alert" className="contract-verification-error">
          {error}
        </p>
      )}
      {review?.rejection_reason && <p role="status">Yêu cầu bổ sung — {review.rejection_reason}</p>}
      {review?.status === 'NOT_ISSUED' && admin && (
        <button disabled={busy} onClick={() => run(() => api.inviteContract(number))}>
          <Send size={16} /> Phát hành qua email doanh nghiệp
        </button>
      )}
      {review && review.status !== 'NOT_ISSUED' && (
        <button disabled={busy} onClick={() => run(() => download())}>
          <Download size={16} /> Tải hợp đồng đã phát hành
        </button>
      )}
      <button disabled={busy} onClick={() => run(async () => {})}>
        Cập nhật trạng thái
      </button>
      {review?.document_sha256 && (
        <p className="contract-verification-hash">
          Mã đối chiếu tài liệu <code>{review.document_sha256}</code>
        </p>
      )}
      {(review?.status === 'REJECTED' ||
        (review?.status === 'INVITED' && review.email_status === 'SENT')) && (
        <form onSubmit={submit}>
          <label>
            Họ tên người ký đại diện
            <input
              required
              maxLength={200}
              value={name}
              onChange={(e) => setName(e.target.value)}
            />
          </label>
          <label>
            Căn cứ đại diện / số giấy ủy quyền
            <input
              required
              maxLength={500}
              value={authority}
              onChange={(e) => setAuthority(e.target.value)}
            />
          </label>
          <label>
            Hợp đồng đã ký · PDF tối đa 2 MB
            <input
              required
              type="file"
              accept="application/pdf"
              onChange={(e) => setSigned(e.target.files[0])}
            />
          </label>
          <label>
            Hồ sơ đại diện, ủy quyền · PDF tối đa 2 MB
            <input
              required
              type="file"
              accept="application/pdf"
              onChange={(e) => setProof(e.target.files[0])}
            />
          </label>
          <p>Tệp nộp sẽ được lưu để thẩm định. Mã SHA-256 dùng đối chiếu nội dung tài liệu.</p>
          <button type="submit" disabled={busy}>
            {busy ? 'Đang gửi…' : 'Nộp hồ sơ thẩm định'}
          </button>
        </form>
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
            <button type="button" disabled={busy} onClick={() => run(() => download(true))}>
              Tải hồ sơ đại diện
            </button>
          </div>
          <p>Thẩm định độc lập. Người phát hành và người nộp không được tự duyệt.</p>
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
            Duyệt sau thẩm định
          </button>
          <label>
            Lý do yêu cầu bổ sung
            <textarea maxLength={2000} value={reason} onChange={(e) => setReason(e.target.value)} />
          </label>
          <button
            type="button"
            disabled={busy || !reason.trim()}
            onClick={() =>
              run(() => api.reviewContractVerification(number, { approve: false, reason }))
            }
          >
            Trả hồ sơ bổ sung
          </button>
        </form>
      )}
    </section>
  );
}
