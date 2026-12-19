"""Sync approved common inputs to standalone document trees or check their digests."""
import argparse
import csv
import hashlib
from pathlib import Path

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--write',action='store_true',help='Regenerate local copies')
parser.add_argument('--report-only',action='store_true')
args = parser.parse_args()
guide = root.parent / 'quantization-guide'
report = root.parent / 'report'
rows = csv.DictReader((root/'glossary/terms.csv').read_text(encoding='utf8').splitlines())
table = ['# Thuật ngữ chung','', 'Sinh từ terms.csv. Chỉ sửa dữ liệu nguồn đã duyệt.', '', '| Thuật ngữ | Viết tắt | Giải thích |','|---|---|---|']
for row in rows:
    if row['review_status']=='approved':
        table.append('| '+' | '.join(row[k].replace('|',r'\|') for k in ['english_term','abbreviation','definition'])+' |')
files = {root/'DICTIONARY.md':('\n'.join(table)+'\n').encode(),report/'style/handbook.tex':(root/'style/handbook.tex').read_bytes()}
if not args.report_only:
    if not (guide/'main.tex').is_file():
        raise SystemExit('Initialize docs/quantization-guide first')
    manifest = ['# BKMeeting shared v1']
    for f in ['style/handbook.tex','glossary/terms.csv','glossary/symbols.csv','references/references.bib']:
        data = (root/f).read_bytes().replace(b'\r\n', b'\n')
        files[guide/f] = data
        manifest.append(hashlib.sha256(data).hexdigest()+'  '+f)
    files[guide/'shared.sha256']=('\n'.join(manifest)+'\n').encode()
for path,content in files.items():
    if args.write:
        path.parent.mkdir(exist_ok=True)
        path.write_bytes(content)
    if not path.is_file() or path.read_bytes().replace(b'\r\n',b'\n')!=content.replace(b'\r\n',b'\n'):
        raise SystemExit(f'Out of sync: {path.name}')
print('Shared inputs OK')
