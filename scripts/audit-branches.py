#!/usr/bin/env python3
"""Inventory fetched remote refs without rewriting, moving, deleting or merging any branch."""
import argparse, datetime, json, pathlib, subprocess
ROOT=pathlib.Path(__file__).resolve().parents[1]
def git(*args):return subprocess.check_output(['git',*args],cwd=ROOT,text=True).strip()
def category(name):
 if name=='chore/project-readiness-and-setup':return 'active-readiness'
 if name=='simplify/core-roles-keep-services':return 'active-application'
 if name=='fix/gateway-production-hardening':return 'active-foundation'
 if name in ['fix/carbon-measurement-ledger','simplify/intern-logistics-mvp']:return 'alternative-do-not-combine'
 if 'history-jun-dec' in name:return 'reconstructed-dates-not-project-evidence'
 if name.startswith('backup/'):return 'preserved-backup'
 if name.startswith(('initial/','complete/','feature/')):return 'historical-feature-snapshot'
 return 'historical-baseline'
def main():
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('--output',type=pathlib.Path,default=ROOT/'docs/readiness/branches.json');a=p.parse_args()
 rows=[]
 for line in git('for-each-ref','--format=%(refname) %(objectname)','refs/remotes/origin').splitlines():
  ref,sha=line.split()
  if ref=='refs/remotes/origin/HEAD':continue
  name=ref.removeprefix('refs/remotes/origin/')
  common=subprocess.run(['git','merge-base','HEAD',sha],cwd=ROOT,capture_output=True,text=True)
  ancestor=subprocess.run(['git','merge-base','--is-ancestor',sha,'HEAD'],cwd=ROOT,capture_output=True).returncode==0
  rows.append({'branch':name,'sha':sha,'category':category(name),'ancestorOfAuditHead':ancestor,'commonAncestor':common.stdout.strip() or None})
 result={'generatedAtUtc':datetime.datetime.now(datetime.timezone.utc).isoformat(),'auditHead':git('rev-parse','HEAD'),'remoteBranchCount':len(rows),'scope':'Fetched ref snapshot, not a live GitHub permissions or behavior test. Dates on the historical reconstructed branch are not proof of actual work.','branches':rows}
 a.output.parent.mkdir(parents=True,exist_ok=True);a.output.write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n')
 print(json.dumps({'remoteBranchCount':len(rows),'output':str(a.output),'noCommonAncestor':[r['branch'] for r in rows if not r['commonAncestor']]},ensure_ascii=False))
if __name__=='__main__':main()
