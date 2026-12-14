import { BRAND_NAME } from '@/config/brand';
import React, { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Briefcase,
  CheckCircle2,
  ClipboardCheck,
  FileSearch,
  ArrowRight,
  ArrowUpRight,
  ChevronDown,
  Leaf,
  MapPin,
  ShieldCheck,
  UserCheck
} from 'lucide-react';
import { api } from '../../../../services/api';
import { Button, Input, Select } from '../../../../shared/components/ui/Controls';
import './CareersApplyPage.css';
import { useRetryDelay } from '../../../../hooks/useRetryDelay';
import { isClientHttpError, unwrapApiData } from '../../../../utils/formatters';
import {
  APPLICATION_STATUS_META,
  CONTROLLER_ROLE_CODES,
  DRIVER_ROLE_CODES,
  PUBLIC_CAREER_OPENINGS,
  STAFF_ROLE_LABELS,
  getLocalBranches,
  lookupLocalCareerStatus,
  submitLocalApplication
} from '../../../../utils/adminOrgSync';

const STAGE_STEPS = [
  { code: 'SUBMITTED', label: 'Nộp hồ sơ' },
  { code: 'SCREENING', label: 'Sơ loại hồ sơ' },
  { code: 'INTERVIEW_OR_DRIVE_TEST', label: 'Phỏng vấn / Lái thử' },
  { code: 'COMPLIANCE_CHECKING', label: 'Kiểm tra hồ sơ' },
  { code: 'APPROVED_ONBOARDED', label: 'Tiếp nhận' }
];

const INITIAL_FORM = {
  fullName: '',
  email: '',
  phone: '',
  nationalId: '',
  dateOfBirth: '',
  address: '',
  roleCode: 'DRIVER',
  preferredBranchId: '',
  preferredBranchCode: '',
  experienceYears: 2,
  expectedSalaryVnd: 20000000,
  licenseNumber: '',
  licenseClass: 'CE',
  licenseIssueDate: '',
  licenseExpiryDate: '',
  certificationCode: '',
  certificateExpiryDate: '2029-12-31',
  issuingAuthority: '',
  inspectionScope: '',
  healthCheckDeclared: true,
  safetyTrainingDeclared: false,
  candidateNotes: ''
};

const CATEGORY_LABELS = {
  DRIVER_FLEET: 'Vận tải & giao nhận',
  CONTROL_AUDIT: 'An toàn & kiểm soát',
  OPS_DISPATCH: 'Điều hành vận tải'
};

function normalizeOpening(opening) {
  return {
    ...opening,
    title:
      opening.roleTitle ||
      opening.title ||
      STAFF_ROLE_LABELS[opening.roleCode] ||
      'Vị trí tuyển dụng',
    department: opening.department || CATEGORY_LABELS[opening.category] || 'Verdant Logistics'
  };
}

export default function CareersApplyPage() {
  const demoMode = import.meta.env.VITE_DEMO_MODE === 'true';
  const [activeTab, setActiveTab] = useState('apply');
  const [catalogueLoading, setCatalogueLoading] = useState(false);
  const [catalogueError, setCatalogueError] = useState('');
  const [catalogueRevision, setCatalogueRevision] = useState(0);
  const [catalogueRetryAt, setCatalogueRetryAt] = useState(null);
  const [submitRetryAt, setSubmitRetryAt] = useState(null);
  const [lookupRetryAt, setLookupRetryAt] = useState(null);
  const catalogueWait = useRetryDelay(catalogueRetryAt);
  const submitWait = useRetryDelay(submitRetryAt);
  const lookupWait = useRetryDelay(lookupRetryAt);
  const [openings, setOpenings] = useState(() => (demoMode ? PUBLIC_CAREER_OPENINGS : []));
  const [branches, setBranches] = useState(() => (demoMode ? getLocalBranches(false) : []));
  const [form, setForm] = useState(INITIAL_FORM);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState('');
  const [receipt, setReceipt] = useState(null);

  const [lookupCode, setLookupCode] = useState('');
  const [lookupCredential, setLookupCredential] = useState('');
  const [lookupLoading, setLookupLoading] = useState(false);
  const [lookupError, setLookupError] = useState('');
  const [lookupResult, setLookupResult] = useState(null);

  useEffect(() => {
    let mounted = true;
    setCatalogueLoading(true);
    setCatalogueError('');
    setCatalogueRetryAt(null);
    (async () => {
      try {
        const res = await api.getCareerOpenings();
        if (!Array.isArray(res?.result) && !Array.isArray(res))
          throw new Error('Danh mục tuyển dụng chưa có phản hồi hợp lệ.');
        const rows = Array.isArray(res?.result) ? res.result : Array.isArray(res) ? res : [];
        if (mounted && (Array.isArray(res?.result) || Array.isArray(res))) {
          setOpenings(rows.map(normalizeOpening));
          if (rows.length === 0 || rows.some((opening) => Array.isArray(opening.activeBranches))) {
            const publicBranches = rows.flatMap((opening) => opening.activeBranches || []);
            setBranches([
              ...new Map(publicBranches.map((branch) => [branch.branchCode, branch])).values()
            ]);
          }
        }
      } catch (error) {
        if (mounted && !demoMode) {
          setOpenings([]);
          setBranches([]);
          setCatalogueRetryAt(error.retryAt || null);
          setCatalogueError(error.message || 'Không tải được danh mục tuyển dụng.');
        }
      } finally {
        if (mounted) setCatalogueLoading(false);
      }
    })();
    return () => {
      mounted = false;
    };
  }, [demoMode, catalogueRevision]);

  useEffect(() => {
    if (
      (branches.length > 0 || form.preferredBranchCode) &&
      !branches.some((branch) => branch.branchCode === form.preferredBranchCode)
    ) {
      const first = branches[0];
      setForm((prev) => ({
        ...prev,
        preferredBranchId: first?.id || '',
        preferredBranchCode: first?.branchCode || ''
      }));
    }
  }, [branches, form.preferredBranchCode]);

  useEffect(() => {
    if (openings.length && !openings.some((op) => op.roleCode === form.roleCode)) {
      setForm((prev) => ({ ...prev, roleCode: openings[0].roleCode }));
    }
  }, [openings, form.roleCode]);

  const isDriverRole = useMemo(() => DRIVER_ROLE_CODES.includes(form.roleCode), [form.roleCode]);
  const isControllerRole = useMemo(
    () => CONTROLLER_ROLE_CODES.includes(form.roleCode),
    [form.roleCode]
  );

  const handleSelectOpening = (opening) => {
    const roleCode = opening.roleCode;
    setForm((prev) => ({
      ...prev,
      roleCode,
      licenseClass:
        roleCode === 'HUB_SHIPPER' ? 'B2' : roleCode === 'DRIVER' ? 'CE' : prev.licenseClass
    }));
    setSubmitError('');
  };

  const handleBranchChange = (branchCode) => {
    const found = branches.find((b) => b.branchCode === branchCode);
    setForm((prev) => ({
      ...prev,
      preferredBranchCode: branchCode,
      preferredBranchId: found?.id || ''
    }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (submitWait > 0) return;
    setSubmitRetryAt(null);
    setSubmitError('');
    setReceipt(null);
    if (!form.fullName.trim() || !form.email.trim() || !form.phone.trim()) {
      setSubmitError('Vui lòng nhập đầy đủ Họ tên, Email và Số điện thoại liên hệ.');
      return;
    }
    setSubmitting(true);
    const payload = {
      ...form,
      appliedRoleCode: form.roleCode,
      resumeSummary: form.candidateNotes.trim(),
      dateOfBirth: form.dateOfBirth || null,
      licenseIssueDate: form.licenseIssueDate || null,
      licenseExpiryDate: form.licenseExpiryDate || null,
      experienceYears: Number(form.experienceYears || 0),
      expectedSalaryVnd: Number(form.expectedSalaryVnd || 0),
      preferredBranchId: form.preferredBranchId || null
    };
    try {
      const res = await api.submitPublicApplication(payload);
      setReceipt(unwrapApiData(res));
    } catch (err) {
      setSubmitRetryAt(err.retryAt || null);
      if (!demoMode || isClientHttpError(err)) {
        setSubmitError(err.message || 'Chưa nộp được hồ sơ. Vui lòng thử lại.');
      } else {
        try {
          const localReceipt = submitLocalApplication(payload);
          setReceipt(localReceipt);
        } catch (localErr) {
          setSubmitError(localErr.message || 'Không thể nộp hồ sơ ứng tuyển.');
        }
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleLookup = async (e) => {
    e.preventDefault();
    if (lookupWait > 0) return;
    setLookupRetryAt(null);
    setLookupError('');
    setLookupResult(null);
    if (!lookupCode.trim() || !lookupCredential.trim()) {
      setLookupError('Vui lòng nhập Mã hồ sơ (VD: APP-2026-0001) và Email hoặc Mã PIN 6 số.');
      return;
    }
    setLookupLoading(true);
    try {
      const res = await api.lookupCareerStatus(lookupCode.trim(), lookupCredential.trim());
      setLookupResult(unwrapApiData(res));
    } catch (err) {
      setLookupRetryAt(err.retryAt || null);
      if (!demoMode) {
        setLookupError(err.message || 'Chưa tra cứu được hồ sơ. Vui lòng thử lại.');
      } else {
        try {
          setLookupResult(lookupLocalCareerStatus(lookupCode.trim(), lookupCredential.trim()));
        } catch (localError) {
          setLookupError(localError.message || 'Không tìm thấy hồ sơ.');
        }
      }
    } finally {
      setLookupLoading(false);
    }
  };

  const handleTabKeyDown = (event) => {
    if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return;
    event.preventDefault();
    const next =
      event.key === 'Home'
        ? 'apply'
        : event.key === 'End'
          ? 'status'
          : activeTab === 'apply'
            ? 'status'
            : 'apply';
    setActiveTab(next);
    document.getElementById(`careers-${next}-tab`)?.focus();
  };

  const activeOpening = openings.find((o) => o.roleCode === form.roleCode) || openings[0];
  const lookupRoleCode = lookupResult?.appliedRoleCode || lookupResult?.roleCode;
  const lookupRoleTitle =
    openings.find((op) => op.roleCode === lookupRoleCode)?.title ||
    STAFF_ROLE_LABELS[lookupRoleCode] ||
    lookupRoleCode;
  const stageIdx = lookupResult
    ? STAGE_STEPS.findIndex((s) => s.code === lookupResult.applicationStatus)
    : -1;

  return (
    <div className="careers-page">
      <header className="careers-header">
        <div className="careers-shell careers-header-inner">
          <Link to="/" className="careers-brand" aria-label={`${BRAND_NAME} — Trang chủ`}>
            <span className="careers-brand-mark">
              <Leaf size={24} aria-hidden="true" />
            </span>
            <span>
              <strong>{BRAND_NAME}</strong>
              <small>Cơ hội nghề nghiệp</small>
            </span>
          </Link>
          <nav className="careers-header-links" aria-label="Điều hướng tuyển dụng">
            <Link to="/">Trang chủ</Link>
            <Link to="/login" className="careers-login-link">
              Đăng nhập hệ thống <ArrowUpRight size={15} aria-hidden="true" />
            </Link>
          </nav>
        </div>
      </header>

      <main className="careers-shell careers-main">
        <section className="careers-intro" aria-labelledby="careers-title">
          <div>
            <p className="careers-eyebrow">TUYỂN DỤNG VERDANT</p>
            <h1 id="careers-title">
              Cùng xây dựng những
              <br />
              hành trình xanh.
            </h1>
            <p className="careers-intro-copy">
              Tìm vị trí phù hợp, gửi hồ sơ và theo dõi tiến độ ứng tuyển của bạn tại một nơi.
            </p>
          </div>
          <ol className="careers-intro-steps" aria-label="Các bước ứng tuyển">
            <li>
              <span>01</span>
              <div>
                <strong>Chọn vị trí</strong>
                <small>Xem yêu cầu công việc phù hợp</small>
              </div>
            </li>
            <li>
              <span>02</span>
              <div>
                <strong>Gửi thông tin</strong>
                <small>Điền hồ sơ và thông tin chuyên môn</small>
              </div>
            </li>
            <li>
              <span>03</span>
              <div>
                <strong>Theo dõi hồ sơ</strong>
                <small>Tra cứu bằng mã hồ sơ và PIN</small>
              </div>
            </li>
          </ol>
        </section>

        <div className="careers-tabs" role="tablist" aria-label="Hồ sơ ứng tuyển">
          <button
            type="button"
            id="careers-apply-tab"
            role="tab"
            aria-selected={activeTab === 'apply'}
            aria-controls="careers-apply-panel"
            tabIndex={activeTab === 'apply' ? 0 : -1}
            onClick={() => setActiveTab('apply')}
            onKeyDown={handleTabKeyDown}
          >
            <Briefcase size={17} aria-hidden="true" /> Nộp hồ sơ ứng tuyển
          </button>
          <button
            type="button"
            id="careers-status-tab"
            role="tab"
            aria-selected={activeTab === 'status'}
            aria-controls="careers-status-panel"
            tabIndex={activeTab === 'status' ? 0 : -1}
            onClick={() => setActiveTab('status')}
            onKeyDown={handleTabKeyDown}
          >
            <FileSearch size={17} aria-hidden="true" /> Tra cứu hồ sơ
          </button>
        </div>

        {activeTab === 'apply' && (
          <div
            className="careers-layout"
            id="careers-apply-panel"
            role="tabpanel"
            aria-labelledby="careers-apply-tab"
          >
            <aside className="careers-openings" aria-labelledby="careers-openings-title">
              <div className="careers-openings-heading">
                <h2 id="careers-openings-title">Vị trí đang tuyển</h2>
                <span>{openings.length}</span>
              </div>
              <p className="careers-muted">Chọn một vị trí để xem yêu cầu và hoàn thiện hồ sơ.</p>
              {catalogueError && (
                <div className="careers-empty" role="alert">
                  {catalogueError}
                  <button
                    type="button"
                    disabled={catalogueWait > 0}
                    onClick={() => setCatalogueRevision((value) => value + 1)}
                  >
                    {catalogueWait > 0 ? `Thử lại sau ${catalogueWait}s` : 'Thử tải lại'}
                  </button>
                </div>
              )}
              {catalogueError ? null : catalogueLoading && openings.length === 0 ? (
                <p role="status" className="careers-muted">
                  Đang tải vị trí tuyển dụng…
                </p>
              ) : openings.length === 0 && !catalogueError ? (
                <p className="careers-empty">
                  Hiện chưa có vị trí đang mở. Bạn có thể quay lại sau để xem thông tin mới.
                </p>
              ) : (
                <>
                  <div className="careers-mobile-picker">
                    <CareerField label="Vị trí muốn ứng tuyển">
                      <CareerSelect
                        value={form.roleCode}
                        onChange={(e) =>
                          handleSelectOpening(openings.find((op) => op.roleCode === e.target.value))
                        }
                      >
                        {openings.map((op) => (
                          <option key={op.roleCode} value={op.roleCode}>
                            {op.title}
                          </option>
                        ))}
                      </CareerSelect>
                    </CareerField>
                    <p className="careers-job-requirements">{activeOpening?.requirementsSummary}</p>
                  </div>
                  <div className="careers-job-list">
                    {openings.map((op) => {
                      const selected = form.roleCode === op.roleCode;
                      return (
                        <button
                          key={op.roleCode}
                          type="button"
                          className={`careers-job${selected ? ' is-selected' : ''}`}
                          aria-pressed={selected}
                          aria-label={`Ứng tuyển: ${op.title}`}
                          onClick={() => handleSelectOpening(op)}
                        >
                          <span className="careers-job-topline">
                            <span>{op.department}</span>
                            {selected && <CheckCircle2 size={17} aria-hidden="true" />}
                          </span>
                          <strong>{op.title}</strong>
                          {op.salaryRangeVnd && (
                            <span className="careers-job-salary">{op.salaryRangeVnd}</span>
                          )}
                          <span className="careers-job-requirements">{op.requirementsSummary}</span>
                        </button>
                      );
                    })}
                  </div>
                </>
              )}
              <div className="careers-review-note">
                <ShieldCheck size={19} aria-hidden="true" />
                <p>Hồ sơ được xét duyệt trước khi tiếp nhận và cấp tài khoản làm việc.</p>
              </div>
            </aside>

            <section className="careers-application" aria-labelledby="careers-form-title">
              <div className="careers-form-header">
                <p className="careers-eyebrow">HỒ SƠ ỨNG TUYỂN</p>
                <h2 id="careers-form-title">Thông tin của bạn</h2>
                <p className="careers-selected-position">
                  <Briefcase size={17} aria-hidden="true" />
                  {activeOpening?.title || 'Chưa có vị trí đang tuyển'}
                </p>
                <p className="careers-required-note">
                  Các mục có dấu <span aria-hidden="true">*</span> là bắt buộc.
                </p>
              </div>

              {receipt && (
                <div className="careers-feedback careers-feedback-success" role="status">
                  <CheckCircle2 size={22} aria-hidden="true" />
                  <div>
                    <h3>Nộp hồ sơ thành công!</h3>
                    <p>
                      Mã hồ sơ:{' '}
                      <strong data-testid="receipt-app-code">
                        {receipt.application?.applicationCode}
                      </strong>
                    </p>
                    <p>
                      Mã PIN tra cứu 6 số:{' '}
                      <strong data-testid="receipt-lookup-pin">{receipt.lookupPin}</strong>
                    </p>
                    <p>{receipt.message}</p>
                    <Button
                      type="button"
                      variant="secondary"
                      onClick={() => {
                        setLookupCode(receipt.application?.applicationCode || '');
                        setLookupCredential(receipt.lookupPin || '');
                        setLookupResult(receipt.application || null);
                        setActiveTab('status');
                      }}
                    >
                      Tra cứu tiến độ hồ sơ ngay <ArrowRight size={15} aria-hidden="true" />
                    </Button>
                  </div>
                </div>
              )}
              {submitError && (
                <div className="careers-feedback careers-feedback-error" role="alert">
                  {submitError}
                  {submitWait > 0 && ` Thử lại sau ${submitWait} giây.`}
                </div>
              )}

              <form onSubmit={handleSubmit} className="careers-form" aria-label="Hồ sơ ứng tuyển">
                <CareerSection
                  number="01"
                  title="Thông tin cá nhân"
                  description="Thông tin để chúng tôi liên hệ với bạn về hồ sơ ứng tuyển."
                >
                  <div className="careers-field-grid">
                    <CareerField label="Họ và tên ứng viên" required>
                      <Input
                        required
                        autoComplete="name"
                        value={form.fullName}
                        onChange={(e) => setForm({ ...form, fullName: e.target.value })}
                        placeholder="VD: Đỗ Văn Khải"
                      />
                    </CareerField>
                    <CareerField label="Email cá nhân" required>
                      <Input
                        required
                        type="email"
                        autoComplete="email"
                        value={form.email}
                        onChange={(e) => setForm({ ...form, email: e.target.value })}
                        placeholder="khai.driver@gmail.com"
                      />
                    </CareerField>
                    <CareerField label="Số điện thoại" required>
                      <Input
                        required
                        type="tel"
                        autoComplete="tel"
                        value={form.phone}
                        onChange={(e) => setForm({ ...form, phone: e.target.value })}
                        placeholder="0912-345-678"
                      />
                    </CareerField>
                    <CareerField label="Số CCCD / CMND" required>
                      <Input
                        required
                        inputMode="numeric"
                        value={form.nationalId}
                        onChange={(e) => setForm({ ...form, nationalId: e.target.value })}
                        placeholder="079092004512"
                      />
                    </CareerField>
                    <CareerField label="Ngày sinh" required={form.roleCode === 'DRIVER'}>
                      <Input
                        type="date"
                        required={form.roleCode === 'DRIVER'}
                        autoComplete="bday"
                        value={form.dateOfBirth}
                        onChange={(e) => setForm({ ...form, dateOfBirth: e.target.value })}
                      />
                    </CareerField>
                    <CareerField label="Chi nhánh mong muốn làm việc">
                      <CareerSelect
                        value={form.preferredBranchCode}
                        onChange={(e) => handleBranchChange(e.target.value)}
                      >
                        {branches.length === 0 && (
                          <option value="">Chưa có chi nhánh để chọn</option>
                        )}
                        {branches.map((br) => (
                          <option key={br.branchCode} value={br.branchCode}>
                            {br.branchName} ({br.branchCode})
                          </option>
                        ))}
                      </CareerSelect>
                    </CareerField>
                    <CareerField label="Địa chỉ hiện tại" wide>
                      <Input
                        autoComplete="street-address"
                        value={form.address}
                        onChange={(e) => setForm({ ...form, address: e.target.value })}
                        placeholder="Số nhà, Phường/Xã, Quận/Huyện, Tỉnh/TP"
                      />
                    </CareerField>
                  </div>
                </CareerSection>

                {isDriverRole && (
                  <CareerSection
                    number="02"
                    title="Giấy phép & điều kiện lái xe"
                    description="Khai báo theo giấy phép và giấy tờ hiện có của bạn."
                  >
                    <div className="careers-field-grid">
                      <CareerField label="Số Giấy phép lái xe (GPLX)" required>
                        <Input
                          required
                          inputMode="numeric"
                          value={form.licenseNumber}
                          onChange={(e) => setForm({ ...form, licenseNumber: e.target.value })}
                          placeholder="790192004512"
                        />
                      </CareerField>
                      <CareerField label="Hạng GPLX" required>
                        <CareerSelect
                          value={form.licenseClass}
                          onChange={(e) => setForm({ ...form, licenseClass: e.target.value })}
                        >
                          <option value="FC">FC · GPLX cấp trước 01/01/2025</option>
                          <option value="CE">CE · Đầu kéo sơ mi rơ moóc</option>
                          <option value="C">C · Xe tải trên 3,5 tấn</option>
                          <option value="C1">C1 · Xe tải trung</option>
                          <option value="B2">B2 · Xe tải nhẹ / Van EV</option>
                          <option value="A1">A1 · Xe máy giao hàng</option>
                        </CareerSelect>
                      </CareerField>
                      {form.roleCode === 'DRIVER' && (
                        <CareerField label="Ngày cấp GPLX" required>
                          <Input
                            required
                            type="date"
                            value={form.licenseIssueDate}
                            onChange={(e) => setForm({ ...form, licenseIssueDate: e.target.value })}
                          />
                        </CareerField>
                      )}
                      <CareerField label="Hạn GPLX" required>
                        <Input
                          required
                          type="date"
                          value={form.licenseExpiryDate}
                          onChange={(e) => setForm({ ...form, licenseExpiryDate: e.target.value })}
                        />
                      </CareerField>
                    </div>
                    <div className="careers-declarations">
                      <label>
                        <input
                          type="checkbox"
                          checked={form.healthCheckDeclared}
                          onChange={(e) =>
                            setForm({ ...form, healthCheckDeclared: e.target.checked })
                          }
                        />
                        <span>Đã có giấy khám sức khỏe lái xe hợp lệ</span>
                      </label>
                      <label>
                        <input
                          type="checkbox"
                          checked={form.safetyTrainingDeclared}
                          onChange={(e) =>
                            setForm({ ...form, safetyTrainingDeclared: e.target.checked })
                          }
                        />
                        <span>Đã qua tập huấn An toàn Pin EV / PCCC</span>
                      </label>
                    </div>
                  </CareerSection>
                )}

                {isControllerRole && (
                  <CareerSection
                    number="02"
                    title="Chứng chỉ chuyên môn"
                    description="Cung cấp chứng chỉ phù hợp với vị trí kiểm soát hoặc kiểm toán."
                  >
                    <div className="careers-field-grid">
                      <CareerField label="Mã chứng chỉ hành nghề" required>
                        <Input
                          required
                          value={form.certificationCode}
                          onChange={(e) => setForm({ ...form, certificationCode: e.target.value })}
                          placeholder="HSE-VN-2026-309 / ISO14083..."
                        />
                      </CareerField>
                      <CareerField label="Hiệu lực chứng chỉ" required>
                        <Input
                          required
                          type="date"
                          value={form.certificateExpiryDate}
                          onChange={(e) =>
                            setForm({ ...form, certificateExpiryDate: e.target.value })
                          }
                        />
                      </CareerField>
                      <CareerField label="Cơ quan / Tổ chức cấp">
                        <Input
                          value={form.issuingAuthority}
                          onChange={(e) => setForm({ ...form, issuingAuthority: e.target.value })}
                          placeholder="Tên cơ quan hoặc tổ chức cấp"
                        />
                      </CareerField>
                      <CareerField label="Phạm vi kiểm soát nghiệp vụ" required>
                        <Input
                          required
                          value={form.inspectionScope}
                          onChange={(e) => setForm({ ...form, inspectionScope: e.target.value })}
                          placeholder="VD: An toàn kỹ thuật, kiểm toán carbon"
                        />
                      </CareerField>
                    </div>
                  </CareerSection>
                )}

                <CareerSection
                  number={isDriverRole || isControllerRole ? '03' : '02'}
                  title="Kinh nghiệm & nguyện vọng"
                  description="Chia sẻ thêm kinh nghiệm và mong muốn của bạn."
                >
                  <div className="careers-field-grid">
                    <CareerField label="Số năm kinh nghiệm">
                      <Input
                        type="number"
                        min="0"
                        max="45"
                        value={form.experienceYears}
                        onChange={(e) => setForm({ ...form, experienceYears: e.target.value })}
                      />
                    </CareerField>
                    <CareerField
                      label="Mức lương kỳ vọng (VNĐ)"
                      hint={`${new Intl.NumberFormat('vi-VN').format(Number(form.expectedSalaryVnd) || 0)} ₫ / tháng`}
                    >
                      <Input
                        type="number"
                        min="0"
                        step="500000"
                        value={form.expectedSalaryVnd}
                        onChange={(e) => setForm({ ...form, expectedSalaryVnd: e.target.value })}
                      />
                    </CareerField>
                    <CareerField label="Kinh nghiệm thực tế & ghi chú ứng tuyển" wide>
                      <textarea
                        className="ds-input"
                        rows={4}
                        value={form.candidateNotes}
                        onChange={(e) => setForm({ ...form, candidateNotes: e.target.value })}
                        placeholder="Tóm tắt kinh nghiệm chạy tuyến, chứng chỉ bổ sung hoặc thời gian có thể nhận việc..."
                      />
                    </CareerField>
                  </div>
                </CareerSection>
                <div className="careers-submit-bar">
                  <p>
                    Kiểm tra thông tin trước khi gửi. Bạn sẽ nhận mã hồ sơ và PIN để theo dõi tiến
                    độ.
                  </p>
                  <Button
                    type="submit"
                    busy={submitting}
                    disabled={
                      submitWait > 0 ||
                      !activeOpening ||
                      (!demoMode && (catalogueLoading || Boolean(catalogueError)))
                    }
                  >
                    {submitting ? 'Đang gửi hồ sơ...' : 'Gửi Hồ Sơ Ứng Tuyển'}
                    <ArrowRight size={17} aria-hidden="true" />
                  </Button>
                </div>
              </form>
            </section>
          </div>
        )}

        {activeTab === 'status' && (
          <section
            className="careers-status"
            id="careers-status-panel"
            role="tabpanel"
            aria-labelledby="careers-status-tab"
          >
            <div className="careers-status-heading">
              <span className="careers-status-icon">
                <FileSearch size={24} aria-hidden="true" />
              </span>
              <div>
                <p className="careers-eyebrow">THEO DÕI ỨNG TUYỂN</p>
                <h2>Tra cứu tiến độ hồ sơ</h2>
                <p className="careers-muted">
                  Nhập mã hồ sơ cùng email ứng tuyển hoặc mã PIN 6 số đã nhận.
                </p>
              </div>
            </div>
            <form
              onSubmit={handleLookup}
              className="careers-lookup-form"
              aria-label="Tra cứu hồ sơ"
            >
              <CareerField label="Mã hồ sơ">
                <Input
                  required
                  value={lookupCode}
                  onChange={(e) => setLookupCode(e.target.value)}
                  placeholder="Mã hồ sơ (VD: APP-2026-0001)"
                />
              </CareerField>
              <CareerField label="Email hoặc mã PIN">
                <Input
                  required
                  value={lookupCredential}
                  onChange={(e) => setLookupCredential(e.target.value)}
                  placeholder="Email hoặc Mã PIN 6 số"
                />
              </CareerField>
              <Button type="submit" busy={lookupLoading} disabled={lookupWait > 0}>
                {lookupLoading ? 'Đang tra cứu...' : 'Kiểm Tra'}
                <ArrowRight size={16} aria-hidden="true" />
              </Button>
            </form>
            {lookupError && (
              <div className="careers-feedback careers-feedback-error" role="alert">
                {lookupError}
                {lookupWait > 0 && ` Thử lại sau ${lookupWait} giây.`}
              </div>
            )}
            {lookupResult && (
              <div className="careers-lookup-result" role="status">
                <div className="careers-result-summary">
                  <div>
                    <h3>
                      {lookupResult.fullName} — {lookupResult.applicationCode}
                    </h3>
                    <p>{lookupRoleTitle}</p>
                    <p>
                      <MapPin size={14} aria-hidden="true" />
                      {lookupResult.preferredBranchName ||
                        lookupResult.preferredBranchCode ||
                        'Chưa chọn chi nhánh'}
                    </p>
                  </div>
                  <span className="careers-status-badge">
                    {APPLICATION_STATUS_META[lookupResult.applicationStatus]?.label ||
                      lookupResult.applicationStatus}
                  </span>
                </div>
                {lookupResult.applicationStatus !== 'REJECTED' && (
                  <ol className="careers-progress" aria-label="Tiến độ hồ sơ">
                    {STAGE_STEPS.map((stage, index) => (
                      <li
                        key={stage.code}
                        className={stageIdx >= index ? 'is-done' : ''}
                        aria-current={stageIdx === index ? 'step' : undefined}
                      >
                        <span>
                          {stageIdx >= index ? (
                            <CheckCircle2 size={17} aria-hidden="true" />
                          ) : (
                            String(index + 1).padStart(2, '0')
                          )}
                        </span>
                        {stage.label}
                      </li>
                    ))}
                  </ol>
                )}
                <div className="careers-result-details">
                  {lookupResult.screeningNotes && (
                    <p>
                      <ClipboardCheck size={16} aria-hidden="true" />
                      <span>
                        <strong>Ghi chú thẩm định: </strong>
                        {lookupResult.screeningNotes}
                      </span>
                    </p>
                  )}
                  {lookupResult.interviewScore != null && (
                    <p>
                      <strong>Điểm phỏng vấn / Lái thử: </strong>
                      {lookupResult.interviewScore}/100{' '}
                      {lookupResult.driveTestPassed ? '(Đạt kiểm tra tay lái)' : ''}
                    </p>
                  )}
                  {lookupResult.rejectionReason && (
                    <p className="careers-rejection">
                      <strong>Lý do từ chối: </strong>
                      {lookupResult.rejectionReason}
                    </p>
                  )}
                  {lookupResult.applicationStatus === 'APPROVED_ONBOARDED' && (
                    <p className="careers-onboarded">
                      <UserCheck size={20} aria-hidden="true" />
                      <span>
                        Hồ sơ đã được tiếp nhận! Tài khoản nội bộ:{' '}
                        <strong>@{lookupResult.createdUsername || 'staff'}</strong>. Liên hệ bộ phận
                        tuyển dụng nhận mật khẩu tạm và đổi mật khẩu ở lần đăng nhập đầu tiên.
                      </span>
                    </p>
                  )}
                </div>
              </div>
            )}
          </section>
        )}
        <footer className="careers-footer">
          <span>
            © {new Date().getFullYear()} {BRAND_NAME}
          </span>
          <span>Cổng thông tin tuyển dụng</span>
        </footer>
      </main>
    </div>
  );
}

function CareerField({ label, required, hint, wide, children }) {
  return (
    <label className={`careers-field${wide ? ' careers-field-wide' : ''}`}>
      <span>
        {label}
        {required && (
          <span className="careers-asterisk" aria-hidden="true">
            {' '}
            *
          </span>
        )}
      </span>
      {children}
      {hint && <small>{hint}</small>}
    </label>
  );
}

function CareerSelect({ children, ...props }) {
  return (
    <span className="careers-select">
      <Select {...props}>{children}</Select>
      <ChevronDown size={16} aria-hidden="true" />
    </span>
  );
}

function CareerSection({ number, title, description, children }) {
  return (
    <fieldset className="careers-form-section">
      <legend>
        <span>{number}</span>
        {title}
      </legend>
      <p className="careers-section-description">{description}</p>
      {children}
    </fieldset>
  );
}
