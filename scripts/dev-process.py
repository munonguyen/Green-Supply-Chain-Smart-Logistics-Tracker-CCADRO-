#!/usr/bin/env python3
"""Small Linux/WSL process ledger. Never discover or kill processes by listening port."""
import argparse, json, os, pathlib, signal, socket, subprocess, sys, time
ROOT=pathlib.Path(__file__).resolve().parents[1]

def stamp(pid):
    proc=pathlib.Path('/proc')/str(pid)
    try:
        rest=(proc/'stat').read_text().rsplit(') ',1)[1].split()
        if rest[0]=='Z': return None
        return {'start':rest[19],'boot':pathlib.Path('/proc/sys/kernel/random/boot_id').read_text().strip()}
    except (FileNotFoundError,ProcessLookupError): return None

def path(name):
    if not name.replace('-','').isalnum(): raise ValueError('Invalid service name')
    return ROOT/'.pids'/(name+'.json')

def owned(record):
    return (record.get('root')==str(ROOT) and stamp(record['pid'])==record['stamp']
            and os.getpgid(record['pid'])==record['pid'])

def read(name):
    p=path(name)
    if not p.exists(): return None
    return json.loads(p.read_text())

def status(name):
    record=read(name)
    try: return bool(record and owned(record))
    except ProcessLookupError: return False

def start(name,cwd,command):
    if status(name): raise RuntimeError(name+' is already owned and running')
    if not pathlib.Path('/proc/self/stat').exists(): raise RuntimeError('Development runner requires Linux/WSL2')
    (ROOT/'.pids').mkdir(exist_ok=True);(ROOT/'logs').mkdir(exist_ok=True)
    with (ROOT/'logs'/(name+'.log')).open('ab') as log:
        child=subprocess.Popen(command,cwd=cwd,stdin=subprocess.DEVNULL,stdout=log,stderr=subprocess.STDOUT,start_new_session=True)
    identity=stamp(child.pid)
    if not identity: raise RuntimeError(name+' exited during launch; inspect logs')
    record={'root':str(ROOT),'pid':child.pid,'stamp':identity,'port':os.environ.get('SERVER_PORT')}
    p=path(name);p.write_text(json.dumps(record));p.chmod(0o600)
    print('Started '+name+' (owned PID '+str(child.pid)+')')
    return child

def stop(name):
    record=read(name)
    if not record: return
    if not status(name):
        print('Removed stale record for '+name+'; no signal sent');path(name).unlink();return
    os.killpg(record['pid'],signal.SIGTERM)
    deadline=time.monotonic()+20
    while status(name) and time.monotonic()<deadline: time.sleep(.1)
    if status(name): os.killpg(record['pid'],signal.SIGKILL)
    path(name).unlink(missing_ok=True);print('Stopped owned '+name)

def port_free(port):
    with socket.socket() as listener:
        listener.bind(('0.0.0.0',port))

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action',choices=['start','status','stop','stop-all','port-free','port-matches'])
    parser.add_argument('args',nargs=argparse.REMAINDER)
    a=parser.parse_args()
    if a.action=='start': start(a.args[0],a.args[1],a.args[2:])
    elif a.action=='status': return 0 if status(a.args[0]) else 1
    elif a.action=='stop': stop(a.args[0])
    elif a.action=='stop-all':
        for p in sorted((ROOT/'.pids').glob('*.json')):stop(p.stem)
        for p in (ROOT/'.pids').glob('*.pid'):print('Legacy PID file left untouched: '+p.name)
    elif a.action=='port-free':port_free(int(a.args[0]))
    elif a.action=='port-matches':
        if read(a.args[0]).get('port')!=a.args[1]:raise RuntimeError('Owned process has different port configuration; stop it before changing ports')
    return 0

if __name__=='__main__':
    try:sys.exit(main())
    except (ValueError,RuntimeError,OSError) as e:print(str(e),file=sys.stderr);sys.exit(2)
