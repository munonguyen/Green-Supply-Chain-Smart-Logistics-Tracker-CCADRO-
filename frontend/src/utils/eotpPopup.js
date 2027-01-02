const EOTP_SDK_URL = 'https://eotp.com.vn/sdk/eotp-1.js';

let sdkLoadPromise = null;

export function describeEotpPopupError(reason) {
  switch (reason) {
    case 'change_phone':
      return 'Bạn đã chọn đổi số điện thoại. Vui lòng nhập số mới và gửi lại.';
    case 'close':
      return 'Bạn đã đóng cửa sổ xác thực OTP. Bấm gửi lại để thử tiếp.';
    case 'session_expired':
    case 'session_closed':
      return 'Phiên xác thực OTP đã hết hạn. Vui lòng gửi lại mã mới.';
    case 'load_failed':
      return 'Không tải được popup eOTP (kiểm tra tên miền logivern.online hoặc trình chặn quảng cáo).';
    default:
      return 'Không thể hoàn tất xác thực popup eOTP. Vui lòng thử lại.';
  }
}

function createPopupError(reason) {
  const err = new Error(describeEotpPopupError(reason));
  err.reason = reason;
  return err;
}

function loadEotpSdk() {
  if (typeof window === 'undefined' || typeof document === 'undefined') {
    return Promise.reject(createPopupError('unsupported_env'));
  }
  if (window.eOTP && typeof window.eOTP.open === 'function') {
    return Promise.resolve(window.eOTP);
  }
  if (sdkLoadPromise) {
    return sdkLoadPromise;
  }

  sdkLoadPromise = new Promise((resolve, reject) => {
    const existing = document.querySelector(`script[src="${EOTP_SDK_URL}"]`);
    if (existing) {
      existing.addEventListener('load', () => {
        if (window.eOTP && typeof window.eOTP.open === 'function') {
          resolve(window.eOTP);
        } else {
          sdkLoadPromise = null;
          reject(createPopupError('load_failed'));
        }
      });
      existing.addEventListener('error', () => {
        sdkLoadPromise = null;
        reject(createPopupError('load_failed'));
      });
      return;
    }

    const script = document.createElement('script');
    script.src = EOTP_SDK_URL;
    script.async = true;
    script.onload = () => {
      if (window.eOTP && typeof window.eOTP.open === 'function') {
        resolve(window.eOTP);
      } else {
        sdkLoadPromise = null;
        reject(createPopupError('load_failed'));
      }
    };
    script.onerror = () => {
      sdkLoadPromise = null;
      reject(createPopupError('load_failed'));
    };
    document.head.appendChild(script);
  });

  return sdkLoadPromise;
}

/**
 * Opens the official ViHAT eOTP verification popup using a server-issued session token (eops_...).
 * Always verify the returned `result` token (eopr_...) on the backend before trusting the phone number.
 */
export async function openEotpPopup({ session, lang = 'vi' }) {
  if (!session) {
    throw createPopupError('invalid_session');
  }
  const sdk = await loadEotpSdk();
  return new Promise((resolve, reject) => {
    let settled = false;
    sdk.open({
      session,
      lang,
      onVerified: (payload) => {
        if (settled) return;
        settled = true;
        resolve(payload);
      },
      onClose: (reason) => {
        if (settled) return;
        settled = true;
        reject(createPopupError(reason || 'close'));
      },
      onError: (code) => {
        if (settled) return;
        settled = true;
        reject(createPopupError(code || 'load_failed'));
      }
    });
  });
}
