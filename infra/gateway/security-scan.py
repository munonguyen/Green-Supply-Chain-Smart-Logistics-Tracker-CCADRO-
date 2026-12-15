#!/usr/bin/env python3
"""Scan a resolved Maven inventory and source secrets; do not publish secret contents."""
import argparse,collections,hashlib,json,pathlib,re,subprocess,tempfile
ROOT=pathlib.Path(__file__).resolve().parents[2]
IMAGE='aquasec/trivy@sha256:6c905f47039ccead7e05e9c452b9a880e02d5a410d7eb6b70fa71fd9f7f54a36'
p=argparse.ArgumentParser();p.add_argument('dependency_log',type=pathlib.Path);p.add_argument('--output',type=pathlib.Path,default=ROOT/'docs/gateway/evidence');p.add_argument('--cache-dir',type=pathlib.Path);p.add_argument('--offline-db',action='store_true');p.add_argument('--trivy-bin',type=pathlib.Path);args=p.parse_args();args.output.mkdir(exist_ok=True,parents=True)
components={}
for group,name,version,scope in re.findall(r'([\w.-]+):([\w.-]+):jar:(?:[^:\s]+:)?([^:\s]+):(compile|runtime|provided)',args.dependency_log.read_text()):
 if group=='com.ccadro':continue
 ref=f'pkg:maven/{group}/{name}@{version}'
 components[ref]={'type':'library','group':group,'name':name,'version':version,'purl':ref,'bom-ref':ref}
if len(components)<50:raise SystemExit('Incomplete Maven dependency inventory; refusing empty success')
docker=['docker','run','--rm']
if args.cache_dir:docker+=['-v',str(args.cache_dir.resolve())+':/root/.cache/trivy']
if args.offline_db and not args.cache_dir:raise SystemExit('--offline-db requires an explicit local --cache-dir')
with tempfile.TemporaryDirectory(prefix='gateway-security-') as temp:
 stage=pathlib.Path(temp);stage.chmod(0o755)
 bom=stage/'bom.json';bom.write_text(json.dumps({'bomFormat':'CycloneDX','specVersion':'1.5','version':1,'components':list(components.values())}));bom.chmod(0o444)
 if args.trivy_bin:
  binary=args.trivy_bin.resolve()
  if not binary.is_file():raise SystemExit('Native Trivy executable does not exist')
  command=[str(binary)]+(['--cache-dir',str(args.cache_dir.resolve())] if args.cache_dir else [])
  subprocess.run(command+['sbom']+(['--skip-db-update','--offline-scan'] if args.offline_db else [])+['--scanners','vuln','--format','json','--output',str(stage/'vuln.json'),str(bom)],check=True)
  subprocess.run(command+['fs','--offline-scan','--scanners','secret','--skip-dirs',','.join([str(ROOT/'.git'),str(ROOT/'frontend/node_modules'),str(ROOT/'frontend/dist')]+[str(p) for p in (ROOT/'backend').glob('*/target')]),'--format','json','--output',str(stage/'secret.json'),str(ROOT)],check=True)
 else:
  subprocess.run(docker+['-v',str(stage)+':/output','-v',str(bom)+':/bom.json:ro',IMAGE,'sbom']+(['--skip-db-update','--offline-scan'] if args.offline_db else [])+['--scanners','vuln','--format','json','--output','/output/vuln.json','/bom.json'],check=True)
  subprocess.run(docker+['-v',str(stage)+':/output','-v',str(ROOT)+':/scan:ro',IMAGE,'fs','--offline-scan','--scanners','secret','--skip-dirs',','.join(['/scan/.git','/scan/frontend/node_modules','/scan/frontend/dist']+['/scan/'+str(p.relative_to(ROOT)) for p in (ROOT/'backend').glob('*/target')]),'--format','json','--output','/output/secret.json','/scan'],check=True)
 vulns=[v for r in json.loads((stage/'vuln.json').read_text()).get('Results',[]) for v in r.get('Vulnerabilities',[])]
 secrets=sum(len(r.get('Secrets',[])) for r in json.loads((stage/'secret.json').read_text()).get('Results',[]))
 summary={'scannerImage':None if args.trivy_bin else IMAGE,'inventoryComponents':len(components),'inventorySha256':hashlib.sha256('\n'.join(sorted(components)).encode()).hexdigest(),'scope':'Resolved full backend compile/runtime/provided dependencies; inventory scan, not exploit validation or full image scan','secretsDetected':secrets,'vulnerabilitiesBySeverity':dict(collections.Counter(v['Severity'] for v in vulns)),'findings':[{k:v.get(k) for k in ['VulnerabilityID','PkgName','InstalledVersion','FixedVersion','Severity']} for v in vulns]}
 if args.trivy_bin:
  summary['scannerExecutableSha256']=hashlib.sha256(args.trivy_bin.read_bytes()).hexdigest()
  summary['scannerVersion']=subprocess.check_output([str(args.trivy_bin),'--version'],text=True).splitlines()[0]
 metadata=args.cache_dir/'db/metadata.json' if args.cache_dir else None
 if metadata and metadata.exists():summary['vulnerabilityDatabase']=json.loads(metadata.read_text())
 summary['offlineDatabase']=args.offline_db
 (args.output/'security-summary.json').write_text(json.dumps(summary,indent=2)+'\n')
 print(json.dumps({k:v for k,v in summary.items() if k!='findings'}))
 if secrets or any(v['Severity'] in ['CRITICAL','HIGH'] for v in vulns):raise SystemExit(1)
