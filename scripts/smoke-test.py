#!/usr/bin/env python3
"""Read-only local smoke checks. Failed/unconfigured checks never become a success."""
import argparse, json, os, pathlib, subprocess, sys, urllib.error, urllib.request
ROOT=pathlib.Path(__file__).resolve().parents[1]

def fetch(base,path,token=None):
    req=urllib.request.Request(base+path,headers={'Authorization':'Bearer '+token} if token else {})
    try:
        with urllib.request.urlopen(req,timeout=6) as r:return r.status,json.loads(r.read())
    except urllib.error.HTTPError as e:return e.code,{}

def latest_migration_version():
    versions=[int(p.name.split('__',1)[0][1:]) for p in (ROOT/'backend/db/mysql').glob('V*__*.sql')]
    if not versions:raise ValueError('No MySQL migrations found in source')
    return max(versions)

def smoke(gateway,frontend,token):
    checks=[]
    def check(label,action):
        try:passed=bool(action())
        except (OSError,ValueError,subprocess.SubprocessError):passed=False
        checks.append({'check':label,'passed':passed});print(('PASS ' if passed else 'FAIL ')+label,flush=True)
    envfile=os.environ.get('CCADRO_ENV_FILE','.env')
    compose=['docker','compose','--env-file',envfile,'exec','-T']
    def sql(query):
        cmd=compose+['mysql','sh','-c','export MYSQL_PWD="$MYSQL_PASSWORD"; exec mysql -u"$MYSQL_USER" -Nse "$1" "$MYSQL_DATABASE"','sh',query]
        return subprocess.check_output(cmd,cwd=ROOT,stderr=subprocess.DEVNULL,timeout=15,text=True).strip()
    check('MySQL migrations match source',lambda:int(sql('SELECT version FROM flyway_schema_history WHERE success=1 ORDER BY installed_rank DESC LIMIT 1'))==latest_migration_version())
    check('MySQL Spatial WGS84',lambda:1500<float(sql("SELECT ST_Length(ST_GeomFromText('LINESTRING(106.7 10.8,106.71 10.81)',4326,'axis-order=long-lat'))"))<1600)
    check('Redis reachable',lambda:subprocess.check_output(compose+['redis','redis-cli','ping'],cwd=ROOT,stderr=subprocess.DEVNULL,timeout=8,text=True).strip()=='PONG')
    check('Gateway denies anonymous shipment access',lambda:fetch(gateway,'/api/v1/shipments')[0]==401)
    check('Gateway routes to Identity',lambda:fetch(gateway,'/api/v1/careers/openings')[0]==200)
    check('Authenticated API read',lambda:bool(token) and fetch(gateway,'/api/v1/users/me',token)[0]==200)
    def web():
        with urllib.request.urlopen(frontend,timeout=6) as r:return r.status==200 and '<html' in r.read().decode().lower()
    check('Frontend reachable',web)
    check('Frontend production build exists',lambda:(ROOT/'frontend/dist/index.html').is_file())
    return checks

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--json',type=pathlib.Path)
    a=p.parse_args();checks=smoke(os.environ.get('API_GATEWAY_URL','http://127.0.0.1:8888').rstrip('/'),os.environ.get('FRONTEND_URL','http://127.0.0.1:'+os.environ.get('FRONTEND_PORT','5173')),os.environ.get('SMOKE_TOKEN'))
    result={'passed':all(c['passed'] for c in checks),'scope':'Read-only startup smoke; not an end-to-end business or CO2-accuracy claim','checks':checks}
    if a.json:a.json.write_text(json.dumps(result,indent=2)+'\n')
    print('Smoke passed' if result['passed'] else 'Smoke failed. Supply a current SMOKE_TOKEN for the authenticated check; inspect failed dependencies.')
    return 0 if result['passed'] else 1
if __name__=='__main__':sys.exit(main())
