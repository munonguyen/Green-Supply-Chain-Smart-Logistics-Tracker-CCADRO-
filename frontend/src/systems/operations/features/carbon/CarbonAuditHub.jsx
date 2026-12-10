import React from 'react';
import { Link } from 'react-router-dom';
import { Activity, ClipboardCheck, Leaf, RefreshCw, Scale, ShieldCheck, Truck } from 'lucide-react';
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
          <p>Phân biệt tiêu thụ được đối chiếu, dự báo và sai số đã kiểm chứng.</p>
        </div>
        <button className="btn btn-secondary" onClick={refresh} disabled={busy}>
          <RefreshCw size={16} />
          Cập nhật
        </button>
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
      <nav className="energy-tabs" aria-label="Năng lượng và kiểm chứng">
        {[
          ['overview', 'Bằng chứng & sai số'],
          ['scenario', 'Kịch bản tiêu thụ'],
          ['profiles', 'Hồ sơ xe'],
          ['measurements', 'Phép đo theo chuyến']
        ].map(([key, label]) => (
          <button
            type="button"
            className={tab === key ? 'is-active' : ''}
            aria-pressed={tab === key}
            key={key}
            onClick={() => setTab(key)}
          >
            {label}
          </button>
        ))}
      </nav>
      {tab === 'overview' && <EnergyOverview {...workspace} profilePicker={profilePicker} />}
      {tab === 'profiles' && <EnergyProfiles {...workspace} profilePicker={profilePicker} />}
      {tab === 'scenario' && <EnergyScenario {...workspace} profilePicker={profilePicker} />}
      {tab === 'measurements' && (
        <EnergyMeasurements {...workspace} profilePicker={profilePicker} />
      )}
      <EnergyReviewDialog {...workspace} />
    </main>
  );
}
