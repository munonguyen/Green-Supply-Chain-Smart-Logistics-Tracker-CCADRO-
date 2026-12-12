"""Small test client: real cookies, CSRF and HTTP; no fake identity headers."""
import http.cookiejar
import json
import urllib.error
import urllib.parse
import urllib.request

class ApiClient:
    def __init__(self,base,username,password):
        self.base=base.rstrip('/')
        self.opener=urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
        self.token=None
        self.csrf()
        self.call('/api/auth/login',{'username':username,'password':password},204,form=True)
        self.csrf()
    def csrf(self):
        self.token=self.call('/api/auth/csrf')
    def call(self,path,data=None,expected=200,form=False,csrf=True,headers=None,method=None):
        headers={**(headers or {}),'Accept':'application/json'}
        body=None
        if data is not None:
            if csrf:headers[self.token['headerName']]=self.token['token']
            headers['Content-Type']='application/x-www-form-urlencoded' if form else 'application/json'
            body=(urllib.parse.urlencode(data) if form else json.dumps(data,ensure_ascii=False)).encode()
        request=urllib.request.Request(self.base+path,data=body,headers=headers,method=method)
        try:
            with self.opener.open(request,timeout=20) as response:code,raw=response.status,response.read()
        except urllib.error.HTTPError as error:code,raw=error.code,error.read()
        assert code in (expected if isinstance(expected,tuple) else (expected,)),f'{path}: HTTP {code}, expected {expected}: {raw[:500]!r}'
        return json.loads(raw) if raw else None
