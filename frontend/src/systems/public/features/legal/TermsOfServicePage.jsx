import { BRAND_NAME } from '@/config/brand';
import React from 'react';
import { Link } from 'react-router-dom';
import { FileText, Mail, ShieldCheck } from 'lucide-react';
import '../../../../styles/landing.css';
import LandingNavbar from '../../shared/LandingNavbar';
import LandingFooter from '../../shared/LandingFooter';

const CARD_STYLE = {
  background: 'var(--bg-surface, #ffffff)',
  border: '1px solid var(--border-subtle, #e2e8f0)',
  borderRadius: 16,
  padding: '28px 32px',
  marginBottom: 20,
  lineHeight: 1.75
};

const H2_STYLE = {
  fontSize: '1.15rem',
  fontWeight: 700,
  color: 'var(--text-main, #0f172a)',
  marginBottom: 10
};

export default function TermsOfServicePage() {
  return (
    <div className="lp-page">
      <LandingNavbar />
      <main className="lp-container" style={{ maxWidth: 900, padding: '120px 20px 72px' }}>
        <section style={{ marginBottom: 32 }}>
          <span className="lp-chip is-active" style={{ cursor: 'default', marginBottom: 14 }}>
            <FileText size={14} /> Terms of Service &bull; Điều Khoản Dịch Vụ
          </span>
          <h1 style={{ fontSize: '2.2rem', fontWeight: 800, lineHeight: 1.25, marginBottom: 12 }}>
            Điều Khoản Dịch Vụ {BRAND_NAME}
          </h1>
          <p style={{ color: 'var(--text-muted, #475569)', fontSize: '0.96rem', lineHeight: 1.7 }}>
            Cập nhật lần cuối: 01/01/2027 &bull; Bằng việc truy cập và sử dụng{' '}
            <strong>https://logivern.online</strong>, Quý khách đồng ý tuân thủ các điều khoản dưới
            đây.
          </p>
        </section>

        <section style={CARD_STYLE}>
          <h2 style={H2_STYLE}>1. Phạm vi dịch vụ (Service Scope)</h2>
          <p>
            {BRAND_NAME} cung cấp nền tảng phần mềm B2B hỗ trợ quản lý đơn hàng vận tải, tối ưu hóa
            tuyến đường đa tiêu chí, giám sát lộ trình GPS, quản lý chứng từ điện tử (ePOD) và báo
            cáo kiểm toán phát thải carbon (GLEC v3 / ISO 14083) cho doanh nghiệp, tài xế và đơn vị
            điều vận.
          </p>
        </section>

        <section style={CARD_STYLE}>
          <h2 style={H2_STYLE}>2. Tài khoản &amp; Xác thực OTP (Account &amp; OTP Verification)</h2>
          <ul style={{ paddingLeft: 20, margin: 0 }}>
            <li>
              Người dùng cam kết cung cấp địa chỉ email và số điện thoại chính xác, thuộc quyền sở
              hữu hợp pháp của mình khi đăng ký tại{' '}
              <Link to="/register" style={{ color: '#059669', fontWeight: 600 }}>
                /register
              </Link>
              , khôi phục mật khẩu tại{' '}
              <Link to="/login" style={{ color: '#059669', fontWeight: 600 }}>
                /login
              </Link>{' '}
              hoặc xác minh trong Cài đặt tài khoản.
            </li>
            <li>
              Mã OTP 6 chữ số gửi qua SMS, Zalo ZBS, Voice (ViHAT eOTP) hoặc Email (Brevo) mang tính
              bảo mật cá nhân. Quý khách chịu trách nhiệm bảo vệ mật khẩu, phiên đăng nhập và không
              chia sẻ mã OTP cho bất kỳ ai.
            </li>
          </ul>
        </section>

        <section style={CARD_STYLE}>
          <h2 style={H2_STYLE}>3. Quy định sử dụng hợp lệ &amp; Chống lạm dụng (Acceptable Use)</h2>
          <ul style={{ paddingLeft: 20, margin: 0 }}>
            <li>
              Nghiêm cấm sử dụng biểu mẫu đăng ký, quên mật khẩu hoặc xác minh OTP để quấy rối,
              spam số điện thoại/email của người khác hoặc tạo tài khoản giả mạo.
            </li>
            <li>
              Nghiêm cấm tấn công kỹ thuật, vượt qua cơ chế giới hạn tốc độ (rate limiting), vượt
              Cloudflare Turnstile hoặc can thiệp trái phép vào dữ liệu của tổ chức khác.
            </li>
            <li>
              {BRAND_NAME} có quyền tạm khóa hoặc chấm dứt tài khoản vi phạm điều khoản hoặc có dấu
              hiệu gian lận nhằm bảo vệ cộng đồng người dùng.
            </li>
          </ul>
        </section>

        <section style={CARD_STYLE}>
          <h2 style={H2_STYLE}>4. Sở hữu trí tuệ &amp; Giới hạn trách nhiệm (IP &amp; Liability)</h2>
          <p>
            Toàn bộ giao diện, mã nguồn, thương hiệu {BRAND_NAME}, thuật toán tính phát thải và tài
            liệu kỹ thuật thuộc quyền sở hữu của nền tảng {BRAND_NAME}. Chúng tôi nỗ lực duy trì hệ
            thống ổn định 24/7 nhưng không chịu trách nhiệm đối với gián đoạn ngoài tầm kiểm soát
            từ nhà mạng viễn thông, đường truyền Internet hoặc bên cung cấp hạ tầng thứ ba.
          </p>
        </section>

        <section style={{ ...CARD_STYLE, borderLeft: '4px solid #059669' }}>
          <h2 style={H2_STYLE}>5. Thay đổi điều khoản &amp; Liên hệ (Updates &amp; Contact)</h2>
          <p style={{ marginBottom: 10 }}>
            Điều khoản có thể được cập nhật để phù hợp với quy định pháp luật và nâng cấp dịch vụ.
            Mọi thắc mắc xin liên hệ:
          </p>
          <div style={{ display: 'grid', gap: 8 }}>
            <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
              <Mail size={16} color="#059669" />
              <strong>support@logivern.online</strong> &bull; <strong>contact@logivern.online</strong>
            </span>
            <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
              <ShieldCheck size={16} color="#059669" />
              Xem thêm:{' '}
              <Link to="/privacy" style={{ color: '#059669', fontWeight: 600 }}>
                Chính sách bảo mật (Privacy Policy)
              </Link>
            </span>
          </div>
        </section>
      </main>
      <LandingFooter />
    </div>
  );
}
