#!/usr/bin/env python3
"""Render source-linked business diagrams. Requires Graphviz (`dot`), no Python packages."""
import argparse
import hashlib
import html
import json
from pathlib import Path
import re
import subprocess
from urllib.parse import quote

ROOT=Path(__file__).resolve().parents[1]
DATA=ROOT/'docs/flows/business-flows.json'
OUT=ROOT/'docs/flows/images'
COLORS={'tested':('#eaf7ee','#30946a'),'module':('#edf4ff','#6587c6'),
        'external':('#fff4de','#c9912f'),'infra':('#eef1f5','#718096')}

def q(value): return json.dumps(value,ensure_ascii=False)
def label(node):
    rows=''.join('<TR><TD><FONT POINT-SIZE="11">'+html.escape(line)+'</FONT></TD></TR>' for line in node['detail'].split('\n'))
    return '<<TABLE BORDER="0" CELLBORDER="0" CELLPADDING="3"><TR><TD><FONT POINT-SIZE="14"><B>'+html.escape(node['title'])+'</B></FONT></TD></TR>'+rows+'</TABLE>>'

def validate(data):
    assert len({f['id'] for f in data['flows']})==len(data['flows'])
    for f in data['flows']:
        ids={n['id'] for n in f['nodes']}
        assert len(ids)==len(f['nodes']),f['id']
        for n in f['nodes']:
            assert n['kind'] in COLORS
            if n['source']: assert (ROOT/n['source']).is_file(),n['source']
        for e in f['edges']: assert e['source'] in ids and e['target'] in ids,e

def render(data):
    OUT.mkdir(parents=True,exist_ok=True)
    hashes={}
    for f in data['flows']:
        title=html.escape(f['title']);scope=html.escape(f['scope'])
        lines=['digraph business {',
          f'graph [rankdir={f["direction"]}, bgcolor="white", pad="0.35", nodesep="0.35", ranksep="0.48", fontname="DejaVu Sans", labelloc=t, label=<<FONT POINT-SIZE="24"><B>{title}</B></FONT><BR/><FONT POINT-SIZE="12">{scope}</FONT><BR/><FONT POINT-SIZE="10">Xanh lá: có test kịch bản · Xanh dương: có mã, chưa nghiệm thu toàn chuỗi · Vàng: cần đối chứng thật · Xám: hạ tầng</FONT>>, dpi=140];',
          'node [shape=box,style="rounded,filled",fontname="DejaVu Sans",margin="0.12,0.10",penwidth=1.2];',
          'edge [fontname="DejaVu Sans",fontsize=10,color="#718096",arrowsize=0.7,penwidth=1.1];']
        for n in f['nodes']:
            fill,stroke=COLORS[n['kind']]
            attrs=[f'label={label(n)}',f'fillcolor="{fill}"',f'color="{stroke}"']
            if n['source']:
                url='https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/blob/'+quote(data['branch'],safe='')+'/'+n['source']
                attrs += [f'URL={q(url)}','target="_blank"',f'tooltip={q(n["source"])}']
            lines.append(q(n['id'])+' ['+','.join(attrs)+'];')
        for e in f['edges']:
            attrs=[f'label={q(e["label"])}']
            if e['conditional']:attrs+=['style=dashed','color="#9b8c6d"']
            lines.append(q(e['source'])+' -> '+q(e['target'])+' ['+','.join(attrs)+'];')
        lines.append('}')
        dot=OUT/(f['id']+'.dot');dot.write_text('\n'.join(lines)+'\n')
        for fmt in ['svg','png']:
            target=OUT/(f['id']+'.'+fmt)
            subprocess.run(['dot','-T'+fmt,str(dot),'-o',str(target)],check=True)
            hashes[str(target.relative_to(ROOT))]=hashlib.sha256(target.read_bytes()).hexdigest()
    (ROOT/'docs/flows/render-manifest.json').write_text(json.dumps({'sourceSha256':hashlib.sha256(DATA.read_bytes()).hexdigest(),'files':hashes},indent=2)+'\n')

def endpoint_inventory():
    # Source inventory, not an endpoint-level authorization certification.
    modules=[]
    for service in sorted((ROOT/'backend').glob('*-service')):
        controllers=[]
        for file in sorted(service.glob('src/main/java/**/*Controller.java')):
            text=file.read_text();mappings=re.findall(r'@(Get|Post|Put|Patch|Delete|Request)Mapping\s*(?:\([^)]*\))?',text,re.S)
            controllers.append({'source':str(file.relative_to(ROOT)),'mappingAnnotations':len(mappings)})
        modules.append({'service':service.name,'controllers':controllers})
    (ROOT/'docs/flows/controller-inventory.json').write_text(json.dumps(modules,ensure_ascii=False,indent=2)+'\n')

def viewer(data):
    review_date='/'.join(reversed(data['reviewDate'].split('-')))
    tabs=''.join(f'<button data-flow="{f["id"]}">{html.escape(f["title"])}</button>' for f in data['flows'])
    sections=[]
    for i,f in enumerate(data['flows']):
        svg=(OUT/(f['id']+'.svg')).read_text();svg=svg[svg.index('<svg'):]
        sections.append(f'<section id="{f["id"]}" {"hidden" if i else ""}><h2>{html.escape(f["title"])}</h2><p>{html.escape(f["scope"])}</p><p><a href="images/{f["id"]}.png" download>Tải PNG</a> · <a href="images/{f["id"]}.svg" download>Tải SVG</a></p><div class="canvas">{svg}</div></section>')
    page='''<!doctype html><html lang="vi"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>VERDANT • Flow nghiệp vụ</title>
<style>body{margin:0;font:15px system-ui;background:#f4f7f6;color:#183b31}header,main{padding:22px 28px}header{background:#123d32;color:white}h1{margin:0 0 8px;font-size:26px}nav{display:flex;gap:8px;flex-wrap:wrap;padding:16px 28px;background:#e3ede7}button{border:1px solid #93b2a4;background:white;padding:10px;border-radius:7px;cursor:pointer}button.active{background:#145b42;color:white}section{background:white;padding:20px;border-radius:14px}a{color:#145b42}.canvas{overflow:auto;border:1px solid #d8e2dc;border-radius:10px}.canvas svg{display:block;width:100%;height:auto;min-width:850px}p{line-height:1.6}.toolbar{padding-bottom:16px;display:flex;gap:12px;align-items:center}footer{padding:20px 28px;color:#496259}[hidden]{display:none!important}</style>
<header><h1>VERDANT • Bản đồ nghiệp vụ hiện hành</h1><div>5 vai trò chính · 11 service nghiệp vụ · MySQL chung · Đối chiếu mã nguồn ngày '''+html.escape(review_date)+'''</div></header><nav>'''+tabs+'''</nav><main><div class="toolbar"><label>Phóng to <input id="zoom" type="range" min="60" max="200" value="100"></label><span id="scale">100%</span><a href="README.md">Giải thích và bằng chứng</a></div>'''+''.join(sections)+'''</main><footer>Nét đứt là nhánh có điều kiện. Nhấn một ô trong SVG để mở mã nguồn tương ứng. Sơ đồ không chứng nhận ISO/GLEC, settlement ngân hàng hoặc độ chính xác CO₂e thực địa.</footer><script>
const buttons=[...document.querySelectorAll('[data-flow]')];buttons[0].classList.add('active');buttons.forEach(b=>b.onclick=()=>{document.querySelectorAll('section').forEach(s=>s.hidden=s.id!==b.dataset.flow);buttons.forEach(x=>x.classList.toggle('active',x===b));});document.querySelector('#zoom').oninput=e=>{document.querySelectorAll('.canvas svg').forEach(s=>s.style.width=e.target.value+'%');document.querySelector('#scale').textContent=e.target.value+'%';};
</script></html>'''
    (ROOT/'docs/flows/index.html').write_text(page)

def main():
    args=argparse.ArgumentParser();args.add_argument('--check',action='store_true');a=args.parse_args()
    data=json.loads(DATA.read_text());validate(data)
    if a.check:
        m=json.loads((ROOT/'docs/flows/render-manifest.json').read_text())
        assert m['sourceSha256']==hashlib.sha256(DATA.read_bytes()).hexdigest(),'JSON changed; regenerate diagrams'
        for name,sha in m['files'].items():assert hashlib.sha256((ROOT/name).read_bytes()).hexdigest()==sha,name
        print(f'Validated {len(data["flows"])} flows, sources, edges and image hashes')
    else:
        render(data);endpoint_inventory();viewer(data)
        print(f'Rendered {len(data["flows"])} diagrams as SVG/PNG with editable DOT sources and offline viewer')
if __name__=='__main__':main()
