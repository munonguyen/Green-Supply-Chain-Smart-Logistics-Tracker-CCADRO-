import { beforeEach, describe, expect, it, vi } from 'vitest';

async function loadHelper() {
  vi.resetModules();
  return import('../utils/eotpPopup');
}

describe('eotpPopup helper', () => {
  beforeEach(() => {
    delete window.eOTP;
    document.head.querySelectorAll('script[src*="eotp"]').forEach((el) => el.remove());
    vi.restoreAllMocks();
  });

  it('describes all popup error reasons clearly', async () => {
    const { describeEotpPopupError } = await loadHelper();
    expect(describeEotpPopupError('change_phone')).toMatch(/đổi số điện thoại/i);
    expect(describeEotpPopupError('close')).toMatch(/đóng cửa sổ/i);
    expect(describeEotpPopupError('session_expired')).toMatch(/hết hạn/i);
    expect(describeEotpPopupError('session_closed')).toMatch(/hết hạn/i);
    expect(describeEotpPopupError('load_failed')).toMatch(/Không tải được popup/i);
    expect(describeEotpPopupError('unknown_code')).toMatch(/Không thể hoàn tất/i);
  });

  it('rejects immediately when session is missing', async () => {
    const { openEotpPopup } = await loadHelper();
    await expect(openEotpPopup({ session: '' })).rejects.toMatchObject({
      reason: 'invalid_session'
    });
  });

  it('resolves onVerified when window.eOTP is already available', async () => {
    const { openEotpPopup } = await loadHelper();
    window.eOTP = {
      open: vi.fn(({ onVerified }) => {
        onVerified({ result: 'eopr_ok', session: 'eops_1' });
        onVerified({ result: 'eopr_dup', session: 'eops_1' });
      })
    };
    const payload = await openEotpPopup({ session: 'eops_1', lang: 'vi' });
    expect(payload).toEqual({ result: 'eopr_ok', session: 'eops_1' });
    expect(window.eOTP.open).toHaveBeenCalledWith(
      expect.objectContaining({ session: 'eops_1', lang: 'vi' })
    );
  });

  it('rejects with Error instances for onClose and onError', async () => {
    const { openEotpPopup } = await loadHelper();
    window.eOTP = {
      open: vi.fn(({ onClose }) => onClose('change_phone'))
    };
    await expect(openEotpPopup({ session: 'eops_close' })).rejects.toMatchObject({
      reason: 'change_phone'
    });

    window.eOTP = {
      open: vi.fn(({ onClose }) => onClose(''))
    };
    await expect(openEotpPopup({ session: 'eops_close_default' })).rejects.toMatchObject({
      reason: 'close'
    });

    window.eOTP = {
      open: vi.fn(({ onError }) => onError('session_expired'))
    };
    await expect(openEotpPopup({ session: 'eops_err' })).rejects.toMatchObject({
      reason: 'session_expired'
    });

    window.eOTP = {
      open: vi.fn(({ onError }) => onError(''))
    };
    await expect(openEotpPopup({ session: 'eops_err_default' })).rejects.toMatchObject({
      reason: 'load_failed'
    });
  });

  it('injects SDK script and resolves when onload provides window.eOTP', async () => {
    const { openEotpPopup } = await loadHelper();
    const promise = openEotpPopup({ session: 'eops_load' });
    const script = document.head.querySelector('script[src="https://eotp.com.vn/sdk/eotp-1.js"]');
    expect(script).not.toBeNull();

    window.eOTP = {
      open: vi.fn(({ onVerified }) => onVerified({ result: 'eopr_script_ok' }))
    };
    script.onload();

    await expect(promise).resolves.toEqual({ result: 'eopr_script_ok' });
  });

  it('rejects when injected script omits window.eOTP or fires onerror', async () => {
    const mod1 = await loadHelper();
    const p1 = mod1.openEotpPopup({ session: 'eops_missing_global' });
    const s1 = document.head.querySelector('script[src="https://eotp.com.vn/sdk/eotp-1.js"]');
    s1.onload();
    await expect(p1).rejects.toMatchObject({ reason: 'load_failed' });
    s1.remove();

    const mod2 = await loadHelper();
    const p2 = mod2.openEotpPopup({ session: 'eops_script_err' });
    const s2 = document.head.querySelector('script[src="https://eotp.com.vn/sdk/eotp-1.js"]');
    s2.onerror();
    await expect(p2).rejects.toMatchObject({ reason: 'load_failed' });
    s2.remove();
  });

  it('reuses an existing script tag and handles error, empty global, and load events', async () => {
    const existing = document.createElement('script');
    existing.src = 'https://eotp.com.vn/sdk/eotp-1.js';
    document.head.appendChild(existing);

    const mod1 = await loadHelper();
    const pErr = mod1.openEotpPopup({ session: 'eops_existing_err' });
    existing.dispatchEvent(new Event('error'));
    await expect(pErr).rejects.toMatchObject({ reason: 'load_failed' });

    const mod2 = await loadHelper();
    const pEmpty = mod2.openEotpPopup({ session: 'eops_existing_empty' });
    existing.dispatchEvent(new Event('load'));
    await expect(pEmpty).rejects.toMatchObject({ reason: 'load_failed' });

    const mod3 = await loadHelper();
    const pOk = mod3.openEotpPopup({ session: 'eops_existing_ok' });
    window.eOTP = {
      open: vi.fn(({ onVerified }) => onVerified({ result: 'eopr_reused' }))
    };
    existing.dispatchEvent(new Event('load'));
    await expect(pOk).resolves.toEqual({ result: 'eopr_reused' });
  });
});
