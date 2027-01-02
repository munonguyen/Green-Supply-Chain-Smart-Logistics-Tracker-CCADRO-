import { BRAND_NAME } from '@/config/brand';
import React from 'react';
import { Link } from 'react-router-dom';
import { Lock, Mail, Phone, ShieldCheck } from 'lucide-react';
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

export default function PrivacyPolicyPage() {
  return (
    <div className="lp-page">
      <LandingNavbar />
      <main className="lp-container" style={{ maxWidth: 900, padding: '120px 20px 72px' }}>
        <section style={{ marginBottom: 32 }}>
          <span className="lp-chip is-active" style={{ cursor: 'default', marginBottom: 14 }}>
            <ShieldCheck size={14} /> Privacy Policy &bull; Chính Sách Bảo Mật
          </span>
          <h1 style={{ fontSize: '2.2rem', fontWeight: 800, lineHeight: 1.25, marginBottom: 12 }}>
            Chính Sách Bảo Mật {BRAND_NAME}
          </h1>
          <p style={{ color: 'var(--text-muted, #475569)', fontSize: '0.96rem', lineHeight: 1.7 }}>
            Cập nhật lần cuối: 01/01/2027 &bull; Áp dụng cho nền tảng chuỗi cung ứng xanh và điều
            hành vận tải thông minh <strong>{BRAND_NAME}</strong> tại{' '}
            <strong>https://logivern.online</strong>.
          </p>
        </section>

        <section style={CARD_STYLE}>
          <h2 style={H2_STYLE}>1. Giới thiệu &amp; Phạm vi (Overview)</h2>
          <p>
            {BRAND_NAME} (<code>logivern.online</code>) là nền tảng B2B Green Supply Chain &amp;
            Smart Logistics hỗ trợ doanh nghiệp quản lý vận đơn, tối ưu hóa lộ trình xanh, giám sát
            hành trình đội xe theo thời gian thực và kiểm toán phát thải carbon theo chuẩn GLEC v3 /
            ISO 14083. Chúng tôi cam kết bảo vệ dữ liệu cá nhân và thông tin liên hệ của Quý khách
            hàng, đối tác vận tải và người dùng hệ thống.
          </p>
        </section>

        <section style={CARD_STYLE}>
          <h2 style={H2_STYLE}>2. Dữ liệu chúng tôi thu thập (Data We Collect)</h2>
          <ul style={{ paddingLeft: 20, margin: 0 }}>
            <li>
              <strong>Thông tin tài khoản &amp; liên hệ:</strong> Họ tên, tên đăng nhập, địa chỉ
              email, số điện thoại di động và thông tin doanh nghiệp (tên công ty, mã số thuế khi
              đăng ký khách hàng B2B).
            </li>
            <li>
              <strong>Thông tin xác thực &amp; bảo mật:</strong> Trạng thái đã xác minh email/số
              điện thoại, thời điểm xác minh, nhật ký đăng nhập và thông tin kỹ thuật chống spam
              (Cloudflare Turnstile, địa chỉ IP ở mức bảo vệ an ninh).
            </li>
            <li>
              <strong>Dữ liệu vận hành:</strong> Thông tin đơn vận tải, chứng từ điện tử (ePOD),
              tọa độ GPS chuyến xe và báo cáo phát thải carbon phục vụ nghiệp vụ đã thỏa thuận.
            </li>
          </ul>
        </section>

        <section style={CARD_STYLE}>
          <h2 style={H2_STYLE}>3. Mục đích sử dụng Email &amp; Số điện thoại cho mã OTP (OTP Verification Purpose)</h2>
          <p style={{ marginBottom: 10 }}>
            Địa chỉ email và số điện thoại di động do người dùng cung cấp <strong>chỉ</strong> được
            sử dụng để gửi <strong>mã xác thực một lần (OTP 6 chữ số)</strong> qua các kênh:
          </p>
          <ul style={{ paddingLeft: 20, margin: '0 0 12px' }}>
            <li>
              <strong>SMS, Zalo ZBS Template Message hoặc Voice Call</strong> thông qua đối tác hạ
              tầng <strong>ViHAT eOTP (eotp.com.vn)</strong>.
            </li>
            <li>
              <strong>Email giao dịch (Transactional Email)</strong> thông qua đối tác{' '}
              <strong>Brevo</strong> từ địa chỉ <code>no-reply@logivern.online</code>.
            </li>
          </ul>
          <p style={{ marginBottom: 8 }}>Mã OTP chỉ được kích hoạt tại đúng 3 bước nghiệp vụ:</p>
          <ol style={{ paddingLeft: 20, margin: 0 }}>
            <li>
              <strong>Đăng ký tài khoản mới</strong> tại trang{' '}
              <Link to="/register" style={{ color: '#059669', fontWeight: 600 }}>
                /register
              </Link>
              .
            </li>
            <li>
              <strong>Khôi phục mật khẩu (Quên mật khẩu)</strong> tại trang{' '}
              <Link to="/login" style={{ color: '#059669', fontWeight: 600 }}>
                /login
              </Link>
              .
            </li>
            <li>
              <strong>Xác minh bảo mật thông tin liên hệ</strong> trong phần Cài đặt tài khoản tại
              cổng khách hàng (<code>/customer</code>).
            </li>
          </ol>
        </section>

        <section style={CARD_STYLE}>
          <h2 style={H2_STYLE}>4. Cam kết bảo mật &amp; Chống spam (Security &amp; Anti-Spam)</h2>
          <ul style={{ paddingLeft: 20, margin: 0 }}>
            <li>
              <strong>Không bán hoặc chia sẻ cho quảng cáo:</strong> {BRAND_NAME} tuyệt đối không
              bán, cho thuê hay chia sẻ số điện thoại/email của người dùng cho bên thứ ba vì mục
              đích tiếp thị hay spam.
            </li>
            <li>
              <strong>Mã OTP dùng một lần &amp; tự hủy:</strong> Mỗi mã OTP chỉ có hiệu lực trong{' '}
              <strong>5 phút</strong>, chỉ sử dụng một lần duy nhất, được băm bảo mật bằng{' '}
              <strong>HMAC-SHA256</strong> trong bộ nhớ tạm Redis và xóa ngay lập tức sau khi xác
              thực thành công hoặc khi nhập sai quá 5 lần. Không lưu mã OTP dạng văn bản thô trong
              cơ sở dữ liệu hay nhật ký hệ thống.
            </li>
            <li>
              <strong>Giới hạn tần suất:</strong> Áp dụng thời gian chờ gửi lại 60 giây, giới hạn
              số lượt gửi/giờ và số lượt kiểm tra mã/15 phút kết hợp xác minh chống bot Cloudflare
              Turnstile.
            </li>
          </ul>
        </section>

        <section style={CARD_STYLE}>
          <h2 style={H2_STYLE}>5. Lưu trữ &amp; Quyền của người dùng (Retention &amp; User Rights)</h2>
          <p>
            Thông tin tài khoản được lưu trữ trong thời gian Quý khách duy trì dịch vụ hoặc theo yêu
            cầu của pháp luật về chứng từ vận tải/kế toán. Mã OTP tạm thời tự động hết hạn và bị
            xóa khỏi Redis sau 3–5 phút. Quý khách có quyền yêu cầu xem, cập nhật hoặc xóa thông tin
            cá nhân bằng cách gửi email tới bộ phận hỗ trợ bên dưới.
          </p>
        </section>

        <section style={{ ...CARD_STYLE, borderLeft: '4px solid #059669' }}>
          <h2 style={H2_STYLE}>6. Thông tin liên hệ (Contact)</h2>
          <div style={{ display: 'grid', gap: 8 }}>
            <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
              <Mail size={16} color="#059669" />
              Email hỗ trợ &amp; bảo mật: <strong>support@logivern.online</strong> &bull;{' '}
              <strong>contact@logivern.online</strong>
            </span>
            <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
              <Phone size={16} color="#059669" />
              Hotline: <strong>(+84) 28 3888 9999</strong>
            </span>
            <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
              <Lock size={16} color="#059669" />
              Xem thêm:{' '}
              <Link to="/terms" style={{ color: '#059669', fontWeight: 600 }}>
                Điều khoản dịch vụ (Terms of Service)
              </Link>
            </span>
          </div>
        </section>
      </main>
      <LandingFooter />
    </div>
  );
}
