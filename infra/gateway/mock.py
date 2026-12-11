"""Isolated HA acceptance fixture, never a production identity or business service."""
import json, os, threading, time, urllib.request
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler
from urllib.parse import urlparse, parse_qs
NAME = os.environ.get('INSTANCE', 'mock-a')
SERVICES = ['identity-service','asset-service','shipment-service','routing-service','tracking-service','carbon-service','incident-service','notification-service','payment-service','hub-shipper-service','chat-service']
REGISTRIES = os.environ.get('REGISTRIES','http://registry-a:8761/eureka/,http://registry-b:8761/eureka/').split(',')
COUNTS = {}
INTERNAL = urllib.request.build_opener(urllib.request.ProxyHandler({}))
class Handler(BaseHTTPRequestHandler):
    def log_message(self, *_): pass  # no URL/header/body logging
    def respond(self, code, body):
        data=json.dumps(body, ensure_ascii=False).encode()
        self.send_response(code); self.send_header('Content-Type','application/json'); self.send_header('Content-Length',str(len(data))); self.end_headers(); self.wfile.write(data)
    def do_GET(self): self.handle_api()
    def do_PUT(self): self.handle_api()
    def do_POST(self): self.handle_api()
    def handle_api(self):
        parsed=urlparse(self.path); query=parse_qs(parsed.query)
        n=int(self.headers.get('Content-Length','0')); data=self.rfile.read(n) if n else b''
        if parsed.path == '/api/v1/auth/introspect':
            token=json.loads(data).get('token','')
            if token=='identity-offline': self.respond(503,{});return
            self.respond(200,{'code':1000,'result':{'valid':token!='invalid','username':'demo-operator','scope':'ROLE_OPERATOR','sessionId':'demo-session'}});return
        if parsed.path.endswith('/stream'):
            self.send_response(200);self.send_header('Content-Type','text/event-stream');self.end_headers()
            for i in range(8):
                try:self.wfile.write(f'event: heartbeat\ndata: {i}\n\n'.encode());self.wfile.flush();time.sleep(1)
                except BrokenPipeError:break
            return
        if parsed.path == '/__lab/counts': self.respond(200,COUNTS);return
        if parsed.path.endswith('/writes') and self.command == 'POST': COUNTS[parsed.path]=COUNTS.get(parsed.path,0)+1
        if query.get('delay'): time.sleep(min(float(query['delay'][0]),10))
        self.respond(int(query.get('status',['200'])[0]),{'instance':NAME,'path':parsed.path,'writes':COUNTS.get(parsed.path,0),'bytes':len(data), 'username':self.headers.get('X-Auth-Username'), 'traceparent':self.headers.get('traceparent')})
def register():
    while True:
        for service in SERVICES:
            for base in REGISTRIES:
                instance={'instance':{'instanceId':service+':'+NAME,'hostName':NAME,'app':service.upper(),'ipAddr':'127.0.0.1','vipAddress':service,'status':'UP','port':{'$':8080,'@enabled':'true'},'dataCenterInfo':{'@class':'com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo','name':'MyOwn'},'leaseInfo':{'renewalIntervalInSecs':5,'durationInSecs':15},'homePageUrl':f'http://{NAME}:8080/','healthCheckUrl':f'http://{NAME}:8080/health'}}
                try:
                    req=urllib.request.Request(base+'apps/'+service.upper(), json.dumps(instance).encode(), {'Content-Type':'application/json'},method='POST')
                    INTERNAL.open(req,timeout=2).close()
                except Exception: pass
        time.sleep(5)
threading.Thread(target=register,daemon=True).start()
ThreadingHTTPServer(('0.0.0.0',8080), Handler).serve_forever()
