import React from 'react';
import { ArrowRight, CheckCircle2, Gauge, Scale } from 'lucide-react';
import Pagination from '../../../../../shared/components/pagination/Pagination';
import { ValidationReport } from './EnergySummary';

export default function EnergyOverview({
  overview,
  profileList,
  profilePicker,
  selected,
  canAudit,
  busy,
  validation,
  setTab
}) {
  return (
    <section className="energy-panel">
      <header>
        <div>
          <h2>Đo → thẩm định → hiệu chỉnh → kiểm chứng</h2>
          <p>
            Các chuyến về sau chỉ dùng kiểm chứng. Hồ sơ phải được tạo trước chuyến để mẫu được tính
            vào việc đánh giá mô hình.
          </p>
        </div>
        <CheckCircle2 size={24} />
      </header>
      <div className="energy-workflow">
        {[
          'Bộ đếm CAN / cân bằng bồn',
          'Thẩm định độc lập',
          'Hiệu chỉnh từ chuyến cũ',
          'Đối chiếu chuyến về sau'
        ].map((label, i) => (
          <div key={label}>
            <span>0{i + 1}</span>
            <strong>{label}</strong>
            {i < 3 && <ArrowRight size={15} />}
          </div>
        ))}
      </div>
      {profileList.loading ? (
        <p role="status" className="energy-empty">
          Đang tải hồ sơ năng lượng…
        </p>
      ) : profileList.error ? null : profileList.items.length ? (
        <>
          {profilePicker}
          <ValidationReport report={selected?.validation} />
          {canAudit && (
            <button className="btn btn-primary" disabled={busy || !selected} onClick={validation}>
              <Scale size={16} />
              Kiểm chứng hồ sơ đang chọn
            </button>
          )}
        </>
      ) : (
        <div className="energy-empty">
          <Gauge size={30} />
          <h3>Chưa có mô hình xe được kiểm chứng</h3>
          <p>
            Bắt đầu từ hồ sơ kỹ thuật của xe và dữ liệu tiêu thụ thực tế. Không điền kết quả mẫu vào
            số liệu vận hành.
          </p>
          <button className="btn btn-primary" onClick={() => setTab('profiles')}>
            Khai báo hồ sơ xe
          </button>
        </div>
      )}
      <Pagination {...profileList} label="hồ sơ năng lượng" />
      <details className="energy-source">
        <summary>Phạm vi và nguồn hệ số phát thải</summary>
        <strong>Hệ số CO₂ tại ống xả</strong>
        <p>{overview?.factorVersion || 'Chưa tải được nguồn hệ số'}</p>
        {overview?.factorSource && (
          <a href={overview.factorSource} target="_blank" rel="noreferrer">
            Xem bảng hệ số EPA
          </a>
        )}
        <p>
          Hóa đơn đổ dầu cho biết lượng mua. Để xác định lượng đã đốt, cần bộ đếm tiêu thụ hoặc tồn
          đầu + nạp − tồn cuối − xuất chuyển.
        </p>
      </details>
    </section>
  );
}
