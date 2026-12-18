"""Optional headless browser checks against the native synthetic stack (requires Playwright/Chromium)."""
import os
from pathlib import Path
import subprocess
import time
import urllib.request


def run(stack, config, number, actor, check):
    from playwright.sync_api import sync_playwright, expect
    root = Path(__file__).resolve().parents[1]
    out = Path(os.environ['TMPDIR'])
    environment = {**os.environ, 'API_GATEWAY_URL': 'http://127.0.0.1:' + str(stack.network_port(18888))}
    with (out / 'browser-preview.log').open('wb') as log:
        web = subprocess.Popen(['node', 'node_modules/vite/bin/vite.js', 'preview', '--host', '127.0.0.1', '--port', '5173', '--strictPort'],
                               cwd=root / 'frontend', env=environment, stdout=log, stderr=subprocess.STDOUT)
    try:
        for _ in range(80):
            try:
                if urllib.request.urlopen('http://127.0.0.1:5173/login', timeout=2).status == 200:
                    break
            except OSError:
                time.sleep(.25)
        else:
            raise RuntimeError('Owned browser preview not ready')
        with sync_playwright() as play:
            browser = play.chromium.launch(executable_path='/usr/bin/chromium', headless=True, args=['--no-sandbox', '--disable-dev-shm-usage'])
            page = browser.new_page(viewport={'width': 1440, 'height': 1000}, locale='vi-VN')
            errors = []
            page.on('pageerror', lambda error: errors.append(type(error).__name__))
            page.goto('http://127.0.0.1:5173/login?backend=required')
            # Persisted demo archive flags must never hide live financial records.
            page.evaluate('(number) => localStorage.setItem("ccadro_soft_deleted_cp_v1", JSON.stringify({contracts:[number],payments:[]}))', number)
            page.locator('#login-username').fill(config['users'][actor])
            page.locator('#login-password').fill(config['password'])
            page.get_by_role('button', name='Đăng Nhập', exact=True).click()
            page.wait_for_url('**/customer', timeout=30000)
            page.get_by_role('button', name='Hợp Đồng & SLA', exact=False).click()
            row = page.get_by_role('row').filter(has_text=number)
            expect(row).to_be_visible(timeout=30000)
            check('live contract ignores legacy local trash state', True)
            check('live customer has no unsupported archive or legacy sign action', row.get_by_title('Xóa mềm hợp đồng (chuyển vào Thùng rác)', exact=True).count() == 0 and row.get_by_role('button', name='Ký SHA-256', exact=True).count() == 0)
            page.reload()
            page.get_by_role('button', name='Hợp Đồng & SLA', exact=False).click()
            row = page.get_by_role('row').filter(has_text=number)
            expect(row).to_be_visible(timeout=30000)
            row.get_by_role('button', name='Hồ sơ thẩm định', exact=True).click()
            panel = page.get_by_role('region', name='Xác nhận hợp đồng gửi lại')
            expect(panel).to_be_visible(timeout=15000)
            expect(panel.get_by_role('button', name='Gửi lại hợp đồng có chữ ký')).to_have_count(0)
            page.route('**/verification/receipt', lambda route: route.fulfill(status=503, content_type='application/json', body='{"code":1503,"message":"Synthetic receipt unavailable"}'))
            panel.get_by_role('button', name='Tải và xác nhận đã nhận qua cổng').click()
            expect(panel.get_by_role('alert')).to_contain_text('Synthetic receipt unavailable')
            expect(panel.get_by_role('button', name='Gửi lại hợp đồng có chữ ký')).to_have_count(0)
            check('failed receipt request does not report success or unlock submission', True)
            page.unroute('**/verification/receipt')
            panel.get_by_role('button', name='Tải và xác nhận đã nhận qua cổng').click()
            expect(panel.get_by_text('Đã ghi nhận bạn nhận tài liệu qua cổng.')).to_be_visible(timeout=15000)
            expect(panel.get_by_role('button', name='Gửi lại hợp đồng có chữ ký')).to_be_visible()
            check('browser downloads real PDF and persists a server-backed receipt', True)
            page.screenshot(path=str(out / 'customer-portal-receipt.png'), full_page=True)
            check('browser contract actions have no unhandled error', not errors, {'errors': errors})
            browser.close()
    except Exception as error:
        # Playwright call logs can include credential input; retain only the exception type.
        raise RuntimeError('Portal browser regression failed (' + type(error).__name__ + ')') from None
    finally:
        web.terminate()
        try:
            web.wait(timeout=10)
        except subprocess.TimeoutExpired:
            web.kill();web.wait()
