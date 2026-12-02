"""Rebuild optional, bundled OFL UI fonts. Normal Java builds need no Python packages.

Install fonttools with `python -m pip install fonttools`, then run this script.
Latin glyphs remain Urbanist, as used by Marlo. Missing Vietnamese/symbol glyphs
use Noto Sans, an OFL fallback, so native Swing has browser-like font coverage.
The derived family is renamed ExamFlow Urbanist; both OFL licenses ship beside it.
"""
from pathlib import Path
import sys
import urllib.request

ROOT=Path(__file__).resolve().parents[1]
CACHE=ROOT/'.build'/'font-source'
OUT=ROOT/'common/src/main/resources/vn/nhom9/quiz/ui/fonts'
CACHE.mkdir(parents=True,exist_ok=True)
OUT.mkdir(parents=True,exist_ok=True)
if (ROOT/'.build/font-tools').exists():
    sys.path.insert(0,str(ROOT/'.build/font-tools'))
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.ttLib.scaleUpem import scale_upem
from fontTools.merge import Merger

URBANIST={
    'Regular':'L0xjDF02iFML4hGCyOCpRdycFsGxSrqDyx4fFg',
    'Medium':'L0xjDF02iFML4hGCyOCpRdycFsGxSrqD-R4fFg',
    'SemiBold':'L0xjDF02iFML4hGCyOCpRdycFsGxSrqDFRkfFg',
    'Bold':'L0xjDF02iFML4hGCyOCpRdycFsGxSrqDLBkfFg',
}

def fetch(name,url):
    path=CACHE/name
    if not path.exists():path.write_bytes(urllib.request.urlopen(url,timeout=30).read())
    return path

vietnamese=('ĐđĂăÂâÊêÔôƠơƯư' + ''.join(chr(c) for c in range(0x1ea0,0x1efa)))
for weight,source in URBANIST.items():
    urban_path=fetch(f'Urbanist-{weight}.ttf',f'https://fonts.gstatic.com/s/urbanist/v18/{source}.ttf')
    noto_path=fetch(f'NotoSans-{weight}.ttf',f'https://raw.githubusercontent.com/notofonts/noto-fonts/main/hinted/ttf/NotoSans/NotoSans-{weight}.ttf')
    urban=TTFont(urban_path)
    noto=TTFont(noto_path)
    original_copyright=urban['name'].getDebugName(0)
    fallback_copyright=noto['name'].getDebugName(0)
    urban_cmap=urban.getBestCmap()
    ranges=[range(0x20,0x250),range(0x300,0x370),range(0x1e00,0x1f00),range(0x2000,0x2800)]
    wanted={c for span in ranges for c in span if c not in urban_cmap and c in noto.getBestCmap()}
    options=subset.Options()
    options.layout_features=[]
    subsetter=subset.Subsetter(options=options)
    subsetter.populate(unicodes=wanted)
    subsetter.subset(noto)
    for tag in ['GDEF','GSUB','GPOS','DSIG']:
        if tag in noto:del noto[tag]
    scale_upem(noto,urban['head'].unitsPerEm)
    for field in ['ascent','descent','lineGap']:
        setattr(noto['hhea'],field,getattr(urban['hhea'],field))
    fallback=CACHE/f'NotoSans-{weight}-fallback.ttf'
    noto.save(fallback)
    merged=Merger().merge([str(urban_path),str(fallback)])
    # Retain the base face's line metrics to preserve the reference's rhythm.
    for field in ['ascent','descent','lineGap']:
        setattr(merged['hhea'],field,getattr(urban['hhea'],field))
    for field in ['sTypoAscender','sTypoDescender','sTypoLineGap','usWinAscent','usWinDescent']:
        setattr(merged['OS/2'],field,getattr(urban['OS/2'],field))
    names={1:'ExamFlow Urbanist',2:weight,3:f'ExamFlowUrbanist-{weight}-1.0',
           4:f'ExamFlow Urbanist {weight}',6:f'ExamFlowUrbanist-{weight}',
           16:'ExamFlow Urbanist',17:weight,
           0:f'{original_copyright} / Noto Sans fallback: {fallback_copyright} Both SIL OFL 1.1.'}
    for record in list(merged['name'].names):
        if record.nameID in names:
            value=names[record.nameID]
            record.string=value.encode(record.getEncoding(),errors='replace')
    for name_id,value in names.items():
        merged['name'].setName(value,name_id,3,1,0x409)
    missing=[c for c in vietnamese if ord(c) not in merged.getBestCmap()]
    if missing:raise RuntimeError(f'{weight}: missing Vietnamese codepoints {list(map(ord,missing))}')
    target=OUT/f'ExamFlowUrbanist-{weight}.ttf'
    merged.save(target)
    print(f'{target.name}: Urbanist + {len(wanted)} fallback glyphs, Vietnamese complete')

for name,url in [
    ('OFL.txt','https://raw.githubusercontent.com/google/fonts/main/ofl/urbanist/OFL.txt'),
    ('NotoSans-OFL.txt','https://raw.githubusercontent.com/notofonts/noto-fonts/main/LICENSE'),
]:
    (OUT/name).write_bytes(urllib.request.urlopen(url,timeout=30).read())
