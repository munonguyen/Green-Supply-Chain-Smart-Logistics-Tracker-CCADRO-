import { Button, Input } from '@/shared/components/ui/Controls';
import Pagination from '../../../shared/components/pagination/Pagination';
import { useRemoteList, useListPage, hasBackendListSession } from '../../../hooks/usePagedList';
import React, { useCallback, useEffect, useState } from 'react';
import { api } from '../../../services/api';
import { readContractPdf } from './ContractVerificationPanel';

const FIELDS = [
  ['companyName', 'Tên pháp lý doanh nghiệp', 'text', 200],
  ['taxCode', 'Mã số thuế', 'text', 14],
  ['businessLicenseNumber', 'Số đăng ký kinh doanh', 'text', 80],
  ['companyEmail', 'Email liên hệ doanh nghiệp', 'email', 120],
  ['companyPhone', 'Số điện thoại doanh nghiệp', 'tel', 30],
  ['address', 'Địa chỉ trụ sở', 'text', 1000],
  ['representativeName', 'Người đại diện / người được ủy quyền', 'text', 120],
  ['representativeTitle', 'Chức danh người đại diện', 'text', 100]
];
const CHECKS = {
  registryChecked: 'Đã đối chiếu đăng ký doanh nghiệp và mã số thuế',
  authorityChecked: 'Đã xác minh người đại diện và căn cứ ủy quyền',
  contactVerified: 'Đã xác nhận liên hệ doanh nghiệp qua nguồn độc lập'
};
function profileOf(row) {
  return typeof row.profile_json === 'string'
    ? JSON.parse(row.profile_json)
    : row.profile_json || {};
}
async function attachment(id, authority) {
  const result = (await api.getCompanyApplicationDocument(id, authority)).result;
  const blob = new Blob([Uint8Array.from(atob(result), (c) => c.charCodeAt(0))], {
    type: 'application/pdf'
  });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = authority ? 'ho-so-dai-dien.pdf' : 'dang-ky-kinh-doanh.pdf';
  link.click();
  URL.revokeObjectURL(url);
}
function ApplicationReview({ row, onChange }) {
  const [checks, setChecks] = useState({});
  const [reference, setReference] = useState('');
  const [reason, setReason] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const profile = profileOf(row);
  const decide = async (approve) => {
    setBusy(true);
    setError('');
    try {
      await api.reviewCompanyApplication(row.id, {
        approve,
        ...checks,
        evidenceReference: reference,
        reason
      });
      await onChange();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  return (
    <details className="contract-verification">
      <summary>
        {profile.companyName} · {profile.taxCode}
      </summary>
      <dl>
        {FIELDS.map(([key, label]) => (
          <div key={key}>
            <dt>{label}</dt>
            <dd>{profile[key]}</dd>
          </div>
        ))}
      </dl>
      <Button onClick={() => attachment(row.id, false).catch((e) => setError(e.message))}>
        Tải đăng ký kinh doanh
      </Button>
      <Button onClick={() => attachment(row.id, true).catch((e) => setError(e.message))}>
        Tải hồ sơ đại diện
      </Button>
      {error && <p role="alert">{error}</p>}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          decide(true);
        }}
      >
        {Object.entries(CHECKS).map(([key, label]) => (
          <label className="contract-verification-check" key={key}>
            <Input
              required
              type="checkbox"
              checked={!!checks[key]}
              onChange={(e) => setChecks({ ...checks, [key]: e.target.checked })}
            />
            {label}
          </label>
        ))}
        <label>
          Biên bản xác minh doanh nghiệp
          <textarea
            required
            maxLength={2000}
            value={reference}
            onChange={(e) => setReference(e.target.value)}
          />
        </label>
        <Button type="submit" disabled={busy}>
          Duyệt đăng ký doanh nghiệp
        </Button>
        <label>
          Lý do yêu cầu bổ sung
          <textarea maxLength={2000} value={reason} onChange={(e) => setReason(e.target.value)} />
        </label>
        <Button type="button" disabled={busy || !reason.trim()} onClick={() => decide(false)}>
          Yêu cầu bổ sung đăng ký
        </Button>
      </form>
    </details>
  );
}
export default function CompanyRegistrationPanel({ admin = false }) {
  const [state, setState] = useState(null);
  const [rows, setRows] = useState([]);
  const [error, setError] = useState('');
  const [fields, setFields] = useState({});
  const [registration, setRegistration] = useState(null);
  const [authority, setAuthority] = useState(null);
  const [busy, setBusy] = useState(false);
  const remote = useRemoteList(
    'companyApplications',
    { status: 'PENDING_REVIEW' },
    { enabled: admin && typeof hasBackendListSession === 'function' && hasBackendListSession() }
  );
  const { enabled: remoteEnabled, reload: reloadPage } = remote;
  const applicationPage = useListPage(remote.enabled ? remote.items : rows, remote);

  const load = useCallback(async () => {
    setError('');
    try {
      if (admin && remoteEnabled) {
        reloadPage();
        return;
      }
      if (admin) setRows((await api.getCompanyApplications()).result || []);
      else setState((await api.getOwnCompanyApplication()).result);
    } catch (e) {
      setError(e.message);
    }
  }, [admin, remoteEnabled, reloadPage]);
  useEffect(() => {
    load();
  }, [load]);
  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      const result = await api.submitCompanyApplication({
        ...fields,
        registrationPdfBase64: await readContractPdf(registration),
        authorityPdfBase64: await readContractPdf(authority)
      });
      setState(result.result);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  const refreshCompanySession = async () => {
    setBusy(true);
    setError('');
    try {
      await api.refreshToken(window.localStorage.getItem('ccadro_refresh_token'));
      window.location.reload();
    } catch (e) {
      setError(e.message);
      setBusy(false);
    }
  };
  return (
    <section className="contract-verification" aria-label="Đăng ký doanh nghiệp hợp tác">
      <h3>{admin ? 'Thẩm định đăng ký doanh nghiệp' : 'Đăng ký doanh nghiệp hợp tác'}</h3>
      <p>
        Hồ sơ pháp lý và thẩm quyền đại diện được xét duyệt tại giai đoạn đăng ký. Hợp tác chính
        thức có hiệu lực sau khi hợp đồng khung được xác nhận.
      </p>
      {error && <p role="alert">{error}</p>}
      <Button onClick={load} disabled={busy}>
        Cập nhật đăng ký doanh nghiệp
      </Button>
      {admin ? (
        <>
          {applicationPage.items.map((row) => (
            <ApplicationReview key={row.id} row={row} onChange={load} />
          ))}
          <Pagination {...applicationPage} label="hồ sơ doanh nghiệp" />
        </>
      ) : (
        <>
          {state?.status === 'COMPANY_LINKED' && (
            <p role="status">
              Doanh nghiệp {state.company_name} đã được liên kết ·{' '}
              {state.kyc_status === 'VERIFIED' ? 'Đã xác minh hồ sơ' : 'Chờ xác minh hồ sơ'}. Theo
              dõi hợp đồng hợp tác chính thức tại mục Hợp đồng.
            </p>
          )}
          {state?.status === 'COMPANY_LINKED' && (
            <Button disabled={busy} onClick={refreshCompanySession}>
              Cập nhật phiên doanh nghiệp
            </Button>
          )}
          {state?.status === 'PENDING_REVIEW' && (
            <p role="status">Đã nhận hồ sơ đăng ký doanh nghiệp, đang chờ xét duyệt.</p>
          )}
          {state?.rejection_reason && (
            <p role="status">Cần bổ sung đăng ký — {state.rejection_reason}</p>
          )}
          {['NOT_REGISTERED', 'REJECTED'].includes(state?.status) && (
            <form onSubmit={submit}>
              {FIELDS.map(([key, label, type, max]) => (
                <label key={key}>
                  {label}
                  <Input
                    required
                    type={type}
                    maxLength={max}
                    value={fields[key] || ''}
                    onChange={(e) => setFields({ ...fields, [key]: e.target.value })}
                  />
                </label>
              ))}
              <label>
                Giấy đăng ký kinh doanh · PDF tối đa 2 MB
                <Input
                  required
                  type="file"
                  accept="application/pdf"
                  onChange={(e) => setRegistration(e.target.files[0])}
                />
              </label>
              <label>
                Hồ sơ đại diện / ủy quyền · PDF tối đa 2 MB
                <Input
                  required
                  type="file"
                  accept="application/pdf"
                  onChange={(e) => setAuthority(e.target.files[0])}
                />
              </label>
              <Button type="submit" disabled={busy}>
                {busy ? 'Đang gửi…' : 'Gửi đăng ký doanh nghiệp'}
              </Button>
            </form>
          )}
        </>
      )}
    </section>
  );
}
