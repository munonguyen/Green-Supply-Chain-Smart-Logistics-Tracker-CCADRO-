import React from 'react';
import '../../../../styles/landing.css';
import LandingNavbar from '../../shared/LandingNavbar';
import LandingFooter from '../../shared/LandingFooter';
import CarbonSavingsHub from '../../shared/CarbonSavingsHub';

const METHOD = [
  { title: 'Dữ liệu người dùng khai báo', text: 'Khi hoàn thành chuyến, người vận hành nhập km và nhiên liệu diesel đã tiêu thụ. Lượng dầu mua hoặc đổ thêm không mặc nhiên là lượng tiêu thụ.' },
  { title: 'Ước tính CO₂ của chuyến', text: 'CO₂ (kg) = diesel tiêu thụ (lít) × hệ số (kg CO₂/lít). Kết quả nghiệp vụ lưu hệ số đã dùng và được tổng hợp theo tháng; thiếu dữ liệu thì chưa tính.' },
  { title: 'Phạm vi và giới hạn', text: 'MVP công bố ước tính CO₂ từ nhiên liệu khai báo, phạm vi sử dụng nhiên liệu TTW. Chưa xác minh thực địa, chưa công bố CO₂e WTW và không cấp chứng nhận ISO 14083. ISO 14083 và GLEC là tài liệu tham khảo cho hướng phát triển.' }
];

export default function CarbonStatsPage() {
  return (
    <div className="lp-root">
      <LandingNavbar />
      <section className="lp-subhero lp-subhero--carbon">
        <div className="lp-container">
          <span className="lp-eyebrow">Phạm vi carbon của MVP</span>
          <h1 className="lp-h2">Ước tính CO₂ từ <em>nhiên liệu khai báo</em></h1>
          <p className="lp-lead" style={{ color: 'rgba(255,255,255,0.85)' }}>
            Báo cáo chuyến và báo cáo tháng trong hệ thống dùng dữ liệu đã lưu của tài khoản.
            Biểu đồ, tỷ lệ tiết kiệm và công cụ so sánh trên trang giới thiệu này là ví dụ minh họa, không phải số đo đội xe.
          </p>
        </div>
      </section>
      <section className="lp-section">
        <div className="lp-container lp-quotes">
          {METHOD.map(item => <article className="lp-panel" key={item.title}>
            <h2 style={{ fontSize: '1.1rem', marginBottom: 12 }}>{item.title}</h2>
            <p className="lp-panel__desc">{item.text}</p>
          </article>)}
        </div>
      </section>
      <CarbonSavingsHub />
      <LandingFooter />
    </div>
  );
}
