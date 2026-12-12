#!/usr/bin/env python3
"""Optional browser check against an owned real-stack fixture and frontend on 5173."""
import json,pathlib,datetime,re,os
from playwright.sync_api import sync_playwright,expect
import pymysql
root=pathlib.Path(__file__).resolve().parents[1]
config=json.loads(pathlib.Path('/tmp/verdant-real-stack/state.json').read_text())
out=pathlib.Path(os.environ.get('BOOKING_UI_EVIDENCE','/tmp/verdant-booking-ui'));out.mkdir(parents=True,exist_ok=True)
checks=[];posts=[];lost=[]
def check(name,passed):
 checks.append({'check':name,'passed':bool(passed)});print(('PASS ' if passed else 'FAIL ')+name,flush=True);assert passed,name

def count(code):
 with pymysql.connect(host='127.0.0.1',user='root',password=os.environ.get('E2E_MYSQL_ROOT_PASSWORD','ccadro_isolated_audit_only'),database=config['database']) as c,c.cursor() as q:
  q.execute('SELECT COUNT(*) FROM shipment WHERE shipment_code=%s',(code,));return q.fetchone()[0]

with sync_playwright() as play:
 browser=play.chromium.launch(executable_path=os.environ.get('CHROMIUM_PATH','/usr/bin/chromium'),headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
 page=browser.new_page(viewport={'width':1440,'height':1050},locale='vi-VN')
 page.on('request',lambda r:posts.append({'path':r.url.split('/api/v1')[-1],'key':r.headers.get('idempotency-key')}) if '/api/v1/' in r.url and r.method=='POST' else None)
 page.goto('http://127.0.0.1:5173/login?backend=required')
 page.locator('#login-username').fill(config['users']['alice']);page.locator('#login-password').fill(config['password'])
 page.get_by_role('button',name='Đăng Nhập',exact=True).click();page.wait_for_url('**/customer')
 def open_booking():
  page.get_by_role('button',name='Đặt Thuê Xe & Tối Ưu Lộ Trình',exact=True).click()
  for field in page.locator('input[type="date"]').all():field.fill((datetime.date.today()+datetime.timedelta(days=1)).isoformat())
  for field in page.locator('input[type="time"]').all():field.fill('09:00')
 open_booking()
 def lose_response(route):
  if route.request.method!='POST':route.continue_();return
  result=route.fetch();lost.append({'status':result.status,'saved':result.json().get('result')});route.abort('failed')
 page.route('**/api/v1/shipments',lose_response)
 page.get_by_role('button',name='Tạo vận đơn / Gửi lại yêu cầu chờ',exact=True).click()
 expect(page.get_by_role('alert')).to_contain_text('Chưa xác nhận được kết quả',timeout=30000)
 check('lost HTTP response is surfaced without fake success',len(lost)==1 and lost[0]['status']==200 and lost[0]['saved']['id'])
 saved=lost[0]['saved'];check('server committed exactly one shipment before response loss',count(saved['shipmentCode'])==1)
 page.screenshot(path=str(out/'01-booking-response-lost.png'),full_page=True)
 page.unroute('**/api/v1/shipments',lose_response);page.reload();open_booking()
 with page.expect_response(lambda r:'/api/v1/shipments' in r.url and r.request.method=='POST') as response:
  page.get_by_role('button',name='Tạo vận đơn / Gửi lại yêu cầu chờ',exact=True).click()
 retried=response.value.json().get('result')
 expect(page.get_by_text(re.compile('Máy chủ đã lưu vận đơn '+saved['shipmentCode']))).to_be_visible()
 check('retry after browser reload returns original SQL shipment ID',retried['id']==saved['id'] and count(saved['shipmentCode'])==1)
 booking_posts=[r for r in posts if r['path']=='/shipments']
 check('both browser requests use the same idempotency key',len(booking_posts)==2 and booking_posts[0]['key']==booking_posts[1]['key'] and bool(booking_posts[0]['key']))
 check('booking does not issue container payment or contract creation POSTs',not any(r['path'].startswith(('/assets/containers','/payments','/contracts')) for r in posts))
 check('booking page labels carbon as a model, not actual WTW','Thực tế WTW' not in page.locator('main').inner_text() and 'Chưa có kết quả CO₂ sau chuyến' in page.locator('main').inner_text())
 page.screenshot(path=str(out/'02-booking-retry-confirmed.png'),full_page=True)
 browser.close()
(out/'evidence.json').write_text(json.dumps({'passed':True,'checks':checks,'scope':'Real browser + IAM + gateway + isolated SQL, synthetic customer, response-loss injected after server commit'},ensure_ascii=False,indent=2))
