#!/usr/bin/env python3
"""Scan a resolved Maven inventory and source secrets; do not publish secret contents."""
import argparse,collections,json,pathlib,re,subprocess,tempfile
ROOT=pathlib.Path(__file__).resolve().parents[2]
IMAGE='aquasec/trivy@sha256:6c905f47039ccead7e05e9c452b9a880e02d5a410d7eb6b70fa71fd9f7f54a36'
p=argparse.ArgumentParser();p.add_argument('dependency_log',type=pathlib.Path);p.add_argument('--output',type=pathlib.Path,default=ROOT/'docs/gateway/evidence');args=p.parse_args();args.output.mkdir(exist_ok=True,parents=True)
components={}
for group,name,version,scope in re.findall(r'([\w.-]+):([\w.-]+):jar:([^:\s]+):(compile|runtime|provided)',args.dependency_log.read_text()):
 if group=='com.ccadro':continue
 ref=f'pkg:maven/{group}/{name}@{version}'
 components[ref]={'type':'library','group':group,'name':name,'version':version,'purl':ref,'bom-ref':ref}
if len(components)<50:raise SystemExit('Incomplete Maven dependency inventory; refusing empty success')
with tempfile.TemporaryDirectory(prefix='gateway-security-') as temp:
 stage=pathlib.Path(temp);stage.chmod(0o755)
 bom=stage/'bom.json';bom.write_text(json.dumps({'bomFormat':'CycloneDX','specVersion':'1.5','version':1,'components':list(components.values())}));bom.chmod(0o444)
 subprocess.run(['docker','run','--rm','-v',str(stage)+':/output','-v',str(bom)+':/bom.json:ro',IMAGE,'sbom','--scanners','vuln','--format','json','--output','/output/vuln.json','/bom.json'],check=True)
 subprocess.run(['docker','run','--rm','-v',str(stage)+':/output','-v',str(ROOT)+':/scan:ro',IMAGE,'fs','--scanners','secret','--skip-dirs','/scan/.git,/scan/frontend/node_modules,/scan/frontend/dist,/scan/backend/api-gateway/target,/scan/backend/eureka-server/target,/scan/backend/observability-core/target','--format','json','--output','/output/secret.json','/scan'],check=True)
 vulns=[v for r in json.loads((stage/'vuln.json').read_text()).get('Results',[]) for v in r.get('Vulnerabilities',[])]
 secrets=sum(len(r.get('Secrets',[])) for r in json.loads((stage/'secret.json').read_text()).get('Results',[]))
 summary={'scannerImage':IMAGE,'inventoryComponents':len(components),'scope':'Resolved Gateway/Eureka compile/runtime/provided dependencies; inventory scan, not exploit validation or full image scan','secretsDetected':secrets,'vulnerabilitiesBySeverity':dict(collections.Counter(v['Severity'] for v in vulns)),'findings':[{k:v.get(k) for k in ['VulnerabilityID','PkgName','InstalledVersion','FixedVersion','Severity']} for v in vulns]}
 (args.output/'security-summary.json').write_text(json.dumps(summary,indent=2)+'\n')
 print(json.dumps({k:v for k,v in summary.items() if k!='findings'}))
 if secrets or any(v['Severity'] in ['CRITICAL','HIGH'] for v in vulns):raise SystemExit(1)
