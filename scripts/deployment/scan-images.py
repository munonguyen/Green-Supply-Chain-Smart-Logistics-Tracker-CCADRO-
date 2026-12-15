#!/usr/bin/env python3
"""Scan exact final Compose image references, retaining only nonsecret findings."""
import argparse
import collections
import json
from pathlib import Path
import subprocess
import tempfile
from config import environment, compose

p=argparse.ArgumentParser(description=__doc__)
p.add_argument('--config',type=Path,required=True)
p.add_argument('--images',type=Path,required=True)
p.add_argument('--trivy-bin',type=Path,required=True)
p.add_argument('--cache-dir',type=Path,required=True)
p.add_argument('--output',type=Path,required=True)
p.add_argument('--services',help='Optional comma-separated service subset; partial reports cannot authorize startup')
a=p.parse_args()
env=environment(a.config,a.images)
model=json.loads(compose(env,'--profile','ops','config','--format','json',capture_output=True,text=True).stdout)
selected=set(a.services.split(',')) if a.services else set(model['services'])
if not selected or not selected<=set(model['services']):raise SystemExit('Unknown or empty image-scan service subset')
results=[]
with tempfile.TemporaryDirectory(prefix='verdant-image-scan-') as temp:
    for name in sorted({s['image'] for n,s in model['services'].items() if n in selected}):
        out=Path(temp)/'scan.json'
        identifier=subprocess.check_output(['docker','image','inspect',name,'--format','{{.Id}}'],text=True).strip()
        subprocess.run([str(a.trivy_bin.resolve()),'--cache-dir',str(a.cache_dir),'image','--image-src','docker','--scanners','vuln','--format','json','--output',str(out),name],check=True)
        report=json.loads(out.read_text())
        found=[dict(v, Target=r.get('Target'), PkgPath=v.get('PkgPath')) for r in report.get('Results',[]) for v in r.get('Vulnerabilities',[])]
        results.append({'image':name,'imageId':identifier,'severity':dict(collections.Counter(v['Severity'] for v in found)),
                        'findings':[{k:v.get(k) for k in ['VulnerabilityID','PkgName','InstalledVersion','FixedVersion','Severity','Target','PkgPath']} for v in found]})
passed=not any(r['severity'].get(level) for r in results for level in ['HIGH','CRITICAL'])
metadata=a.cache_dir/'db/metadata.json'
a.output.parent.mkdir(parents=True,exist_ok=True)
a.output.write_text(json.dumps({'passed':passed,'release':env['RELEASE_TAG'],'scannerVersion':subprocess.check_output([str(a.trivy_bin.resolve()),'--version'],text=True).splitlines()[0],
                               'vulnerabilityDatabase':json.loads(metadata.read_text()),'services':sorted(selected),'scope':'Final image inventories for the listed services, including unfixed CVEs. Not exploit validation.','images':results},indent=2)+'\n')
print(('PASS' if passed else 'FAIL')+': scanned '+str(len(results))+' exact final image references; High/Critical findings block release.')
raise SystemExit(0 if passed else 1)
