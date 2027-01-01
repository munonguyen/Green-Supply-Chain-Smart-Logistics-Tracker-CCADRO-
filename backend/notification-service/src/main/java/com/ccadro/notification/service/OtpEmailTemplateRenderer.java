package com.ccadro.notification.service;

import java.util.Locale;
import org.springframework.web.util.HtmlUtils;

/**
 * Renders responsive, table-based HTML OTP emails for Logivern with inline CSS
 * compatible with Apple Mail (iOS/macOS), Gmail, and Outlook — no external images or SVGs.
 */
public final class OtpEmailTemplateRenderer {
    private static final String BRAND_HOME_URL = "https://logivern.online";
    private static final String SUPPORT_EMAIL = "support@logivern.online";

    private OtpEmailTemplateRenderer() {}

    public static String resolveSubject(String purpose) {
        String normalized = normalizePurpose(purpose);
        return switch (normalized) {
            case "REGISTER" -> "Logivern — Mã OTP xác thực đăng ký tài khoản";
            case "FORGOT_PASSWORD" -> "Logivern — Mã OTP khôi phục mật khẩu";
            case "VERIFY_EMAIL" -> "Logivern — Mã OTP xác minh địa chỉ email";
            default -> "Logivern — Mã OTP xác thực bảo mật tài khoản";
        };
    }

    public static String renderHtml(
            String purpose, String otpCode, int ttlMinutes, String recipientName, String referenceCode) {
        String normalized = normalizePurpose(purpose);
        int safeTtl = Math.max(1, ttlMinutes);
        String safeOtp = escape(otpCode != null ? otpCode.trim() : "");
        String safeRef = (referenceCode != null && !referenceCode.isBlank()) ? escape(referenceCode.trim()) : "";

        PurposeCopy copy = resolveCopy(normalized);
        String greeting = (recipientName != null && !recipientName.isBlank())
                ? "Xin chào <strong style=\"color:#0f172a;\">" + escape(recipientName.trim()) + "</strong>,"
                : "Xin chào Quý khách,";

        String preheader = "Mã OTP " + safeOtp + " của bạn có hiệu lực trong " + safeTtl
                + " phút. Tuyệt đối không chia sẻ mã này cho bất kỳ ai.";

        String referenceRow = safeRef.isEmpty()
                ? ""
                : """
                  <tr>
                    <td style="padding:14px 28px 0 28px;" class="px-mobile">
                      <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="border-top:1px solid #e2e8f0;">
                        <tr>
                          <td style="padding-top:12px;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:12px;color:#64748b;">
                            Mã tham chiếu
                          </td>
                          <td align="right" style="padding-top:12px;font-family:'SFMono-Regular',Consolas,'Liberation Mono',Menlo,monospace;font-size:12px;font-weight:600;color:#334155;">
                            %s
                          </td>
                        </tr>
                      </table>
                    </td>
                  </tr>
                  """.formatted(safeRef);

        return """
                <!DOCTYPE html>
                <html lang="vi" xmlns="http://www.w3.org/1999/xhtml">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <meta http-equiv="X-UA-Compatible" content="IE=edge" />
                  <meta name="x-apple-disable-message-reformatting" />
                  <meta name="color-scheme" content="light" />
                  <meta name="supported-color-schemes" content="light" />
                  <title>%s</title>
                  <style type="text/css">
                    body, table, td, a { -webkit-text-size-adjust: 100%%; -ms-text-size-adjust: 100%%; }
                    table, td { mso-table-lspace: 0pt; mso-table-rspace: 0pt; }
                    body { margin: 0 !important; padding: 0 !important; width: 100%% !important; background-color: #f1f5f4; }
                    @media only screen and (max-width: 600px) {
                      .outer-pad { padding: 16px 12px !important; }
                      .px-mobile { padding-left: 20px !important; padding-right: 20px !important; }
                      .header-pad { padding: 24px 20px !important; }
                      .otp-digits { font-size: 30px !important; letter-spacing: 8px !important; padding-left: 8px !important; }
                      .title-mobile { font-size: 20px !important; }
                    }
                  </style>
                </head>
                <body style="margin:0;padding:0;background-color:#f1f5f4;">
                  <!-- Hidden Preheader -->
                  <div style="display:none;font-size:1px;color:#f1f5f4;line-height:1px;max-height:0px;max-width:0px;opacity:0;overflow:hidden;">
                    %s&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;&#847;
                  </div>

                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="background-color:#f1f5f4;">
                    <tr>
                      <td align="center" class="outer-pad" style="padding:36px 16px;">
                        <!-- Main Card -->
                        <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="max-width:560px;background-color:#ffffff;border:1px solid #dce5e2;border-radius:16px;overflow:hidden;border-collapse:separate;">
                          <!-- Header -->
                          <tr>
                            <td class="header-pad" style="background-color:#065f46;background-image:linear-gradient(135deg,#064e3b 0%%,#047857 100%%);padding:26px 28px;">
                              <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0">
                                <tr>
                                  <td valign="middle">
                                    <table role="presentation" cellpadding="0" cellspacing="0" border="0">
                                      <tr>
                                        <td align="center" valign="middle" width="38" height="38" style="width:38px;height:38px;border-radius:10px;background-color:#10b981;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:20px;font-weight:800;color:#052e16;line-height:38px;">
                                          L
                                        </td>
                                        <td style="padding-left:12px;" valign="middle">
                                          <div style="font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:18px;font-weight:800;letter-spacing:1.2px;color:#ffffff;line-height:1.15;">
                                            LOGIVERN
                                          </div>
                                          <div style="font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:10px;font-weight:600;letter-spacing:1.4px;color:#a7f3d0;padding-top:2px;">
                                            GREEN SUPPLY CHAIN &amp; LOGISTICS
                                          </div>
                                        </td>
                                      </tr>
                                    </table>
                                  </td>
                                  <td align="right" valign="middle">
                                    <span style="display:inline-block;padding:5px 10px;border-radius:999px;background-color:#064e3b;border:1px solid #34d399;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:10px;font-weight:700;letter-spacing:0.6px;color:#ecfdf5;white-space:nowrap;">
                                      %s
                                    </span>
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>

                          <!-- Body Intro -->
                          <tr>
                            <td class="px-mobile" style="padding:30px 28px 0 28px;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;">
                              <h1 class="title-mobile" style="margin:0 0 12px 0;font-size:22px;font-weight:700;line-height:1.3;color:#0f172a;">
                                %s
                              </h1>
                              <p style="margin:0 0 10px 0;font-size:14px;line-height:1.65;color:#334155;">
                                %s
                              </p>
                              <p style="margin:0;font-size:14px;line-height:1.65;color:#475569;">
                                %s
                              </p>
                            </td>
                          </tr>

                          <!-- Highlighted OTP Box -->
                          <tr>
                            <td class="px-mobile" style="padding:24px 28px 0 28px;">
                              <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="background-color:#f0fdf4;border:1px solid #a7f3d0;border-radius:12px;">
                                <tr>
                                  <td align="center" style="padding:22px 16px;">
                                    <div style="font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:11px;font-weight:700;letter-spacing:1.2px;color:#047857;text-transform:uppercase;padding-bottom:10px;">
                                      Mã xác thực một lần (OTP)
                                    </div>
                                    <div class="otp-digits" style="font-family:'SFMono-Regular',Consolas,'Liberation Mono',Menlo,Courier,monospace;font-size:36px;font-weight:800;letter-spacing:10px;padding-left:10px;line-height:1.2;color:#065f46;-webkit-user-select:all;user-select:all;">
                                      %s
                                    </div>
                                    <div style="padding-top:12px;">
                                      <span style="display:inline-block;padding:4px 12px;border-radius:999px;background-color:#d1fae5;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:12px;font-weight:600;color:#065f46;">
                                        Hiệu lực trong %d phút &bull; Chỉ sử dụng 1 lần
                                      </span>
                                    </div>
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>

                          <!-- Security Callout -->
                          <tr>
                            <td class="px-mobile" style="padding:22px 28px 0 28px;">
                              <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="background-color:#f8fafc;border-left:3px solid #059669;border-radius:0 8px 8px 0;">
                                <tr>
                                  <td style="padding:14px 16px;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:12.5px;line-height:1.6;color:#475569;">
                                    <strong style="color:#0f172a;">Lưu ý bảo mật:</strong> Nhân viên Logivern sẽ không bao giờ yêu cầu bạn cung cấp mã OTP qua điện thoại, tin nhắn hay email. Nếu bạn không thực hiện yêu cầu này, vui lòng bỏ qua email — tài khoản của bạn vẫn an toàn.
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>

                          %s

                          <!-- Footer -->
                          <tr>
                            <td class="px-mobile" style="padding:24px 28px 28px 28px;">
                              <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="border-top:1px solid #e2e8f0;">
                                <tr>
                                  <td align="center" style="padding-top:18px;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:12px;line-height:1.6;color:#64748b;">
                                    Cần hỗ trợ? Liên hệ <a href="mailto:%s" style="color:#047857;text-decoration:none;font-weight:600;">%s</a> &bull; <a href="%s" style="color:#047857;text-decoration:none;font-weight:600;">logivern.online</a>
                                    <br />
                                    <span style="font-size:11px;color:#94a3b8;">
                                      Đây là email tự động từ hệ thống Logivern — vui lòng không trả lời trực tiếp.
                                      <br />
                                      &copy; 2027 Logivern Green Supply Chain &amp; Logistics.
                                    </span>
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(
                escape(copy.title()),
                preheader,
                escape(copy.badge()),
                escape(copy.title()),
                greeting,
                copy.instruction(),
                safeOtp,
                safeTtl,
                referenceRow,
                SUPPORT_EMAIL,
                SUPPORT_EMAIL,
                BRAND_HOME_URL);
    }

    private static String normalizePurpose(String purpose) {
        return purpose == null ? "" : purpose.trim().toUpperCase(Locale.ROOT);
    }

    private static PurposeCopy resolveCopy(String purpose) {
        return switch (purpose) {
            case "REGISTER" -> new PurposeCopy(
                    "ĐĂNG KÝ TÀI KHOẢN",
                    "Xác thực đăng ký tài khoản",
                    "Cảm ơn bạn đã lựa chọn Logivern. Vui lòng nhập mã xác thực bên dưới để hoàn tất đăng ký tài khoản của bạn.");
            case "FORGOT_PASSWORD" -> new PurposeCopy(
                    "KHÔI PHỤC MẬT KHẨU",
                    "Yêu cầu đặt lại mật khẩu",
                    "Chúng tôi nhận được yêu cầu khôi phục mật khẩu cho tài khoản Logivern của bạn. Vui lòng sử dụng mã xác thực bên dưới để tiếp tục.");
            case "VERIFY_EMAIL" -> new PurposeCopy(
                    "XÁC MINH EMAIL",
                    "Xác minh địa chỉ email",
                    "Vui lòng nhập mã xác thực bên dưới để liên kết và xác minh địa chỉ email này cho tài khoản Logivern của bạn.");
            default -> new PurposeCopy(
                    "XÁC THỰC BẢO MẬT",
                    "Xác thực bảo mật tài khoản",
                    "Vui lòng sử dụng mã xác thực bên dưới để hoàn tất thao tác bảo mật trên hệ thống Logivern.");
        };
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value, "UTF-8");
    }

    private record PurposeCopy(String badge, String title, String instruction) {}
}
