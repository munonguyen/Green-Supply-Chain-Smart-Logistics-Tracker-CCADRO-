import React, { useId } from 'react';
import { Link } from 'react-router-dom';
import { Activity, ClipboardCheck, Leaf, RefreshCw, Scale, ShieldCheck, Truck } from 'lucide-react';
import EnergyNavigation from './components/EnergyNavigation';
import useEnergyWorkspace from './useEnergyWorkspace';
import { fmt } from './energyModel';
import { Metric } from './components/EnergySummary';
import ProfilePicker from './components/ProfilePicker';
import EnergyReviewDialog from './components/EnergyReviewDialog';
import EnergyOverview from './components/EnergyOverview';
import EnergyProfiles from './components/EnergyProfiles';
import EnergyScenario from './components/EnergyScenario';
import EnergyMeasurements from './components/EnergyMeasurements';
import './energy-audit.css';

export default function CarbonAuditHub({ tripId: fixedTripId = null }) {
  const panelId = useId();
  const workspace = useEnergyWorkspace(fixedTripId);
  const {
    tab,
    setTab,
    overview,
    error,
    notice,
    busy,
    refresh,
    selected,
    profileList,
    setSelectedProfile,
    setEstimate
  } = workspace;
  const profilePicker = (
    <ProfilePicker
      profiles={profileList.items}
      selected={selected}
      onChange={(id) => {
        setSelectedProfile(id);
        setEstimate(null);
      }}
    />
  );
  return (
    <main className="page-body energy-page">
      <header className="energy-heading">
        <div>
          <span className="energy-eyebrow">
            <Leaf size={15} /> VERDANT / FUEL & CARBON EVIDENCE
          </span>
          <h1>Nhiên liệu & CO₂ có căn cứ</h1>
          <Link to="/reports/carbon">Báo cáo CO₂ từ nhiên liệu khai báo theo tháng</Link>
          <p>Phân biệt tiêu thụ được đối chiếu, dự báo và sai số đã kiểm chứng.</p>
        </div>
        <div className="energy-heading-actions">
          <span className="energy-scope">
            <ShieldCheck size={14} /> CO₂ tại ống xả · TTW
          </span>
          <button className="btn btn-secondary" onClick={refresh} disabled={busy}>
            <RefreshCw size={16} />
            Cập nhật
          </button>
        </div>
      </header>
      {fixedTripId && (
        <p>
          <Link to="/operations/carbon">Tất cả phép đo</Link> · Chuyến <code>{fixedTripId}</code>
        </p>
      )}
      {error && (
        <div role="alert" className="energy-alert">
          {error}
        </div>
      )}
      {notice && (
        <div role="status" className="energy-notice">
          {notice}
        </div>
      )}
      <div className="energy-boundary">
        <ShieldCheck size={20} />
        <p>
          <strong>Mục tiêu sai số 1–10% cần dữ liệu thật để kiểm chứng.</strong> CO₂ được tính từ
          nhiên liệu và hệ số có nguồn, chưa phải cảm biến khí thải. TTW không gồm khai thác/sản
          xuất nhiên liệu; không tự nhận chứng nhận ISO/GLEC.
        </p>
      </div>
      <section className="energy-metrics">
        <Metric
          icon={Truck}
          label="Hồ sơ xe"
          value={fmt(overview?.profileCount)}
          note="Phiên bản kỹ thuật có căn cứ"
        />
        <Metric
          icon={ClipboardCheck}
          label="Phép đo được duyệt"
          value={fmt(overview?.observations?.approved)}
          note="Thẩm định bởi người khác"
        />
        <Metric
          icon={Scale}
          label="Chờ thẩm định"
          value={fmt(overview?.observations?.awaiting_review)}
          note="Chưa dùng để hiệu chỉnh"
        />
        <Metric
          icon={Activity}
          label="Tối thiểu mỗi tập kiểm chứng"
          value={fmt(overview?.minimumValidationTrips, ' chuyến')}
          note="Chia theo thời gian; giữ 30% chuyến về sau"
        />
      </section>
      <EnergyNavigation id={panelId} value={tab} onChange={setTab} />
      <div
        key={tab}
        role="tabpanel"
        id={`${panelId}-panel`}
        aria-labelledby={`${panelId}-${tab}`}
        className="energy-tab-panel"
      >
        {tab === 'overview' && <EnergyOverview {...workspace} profilePicker={profilePicker} />}
        {tab === 'profiles' && <EnergyProfiles {...workspace} profilePicker={profilePicker} />}
        {tab === 'scenario' && <EnergyScenario {...workspace} profilePicker={profilePicker} />}
        {tab === 'measurements' && (
          <EnergyMeasurements {...workspace} profilePicker={profilePicker} />
        )}
      </div>
      <EnergyReviewDialog {...workspace} />
    </main>
  );
}
