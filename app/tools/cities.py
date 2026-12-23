"""Build the offline city index. Python 3.9+, no packages or network calls.
Usage: python3 tools/cities.py work/geo assets/cities [en ru de ...]
Input: download.geonames.org/export/dump/{cities1000.zip,alternateNamesV2.zip,
admin1CodesASCII.txt}. Optional wikidata.tsv: geonameId, Q-id, Russian label.
The bundled wikidata-ru.tsv contains the nonempty supplementary labels (CC0).
Use lowercase GeoNames language codes. English (or source name) is the fallback.
city-names.tsv can override labels for either cities or their administrative areas.
"""
import collections, json, re, struct, sys, unicodedata, zipfile, zlib
from pathlib import Path

src, out = map(Path,sys.argv[1:3])
langs = sys.argv[3:] or ['en','ru']
assert langs[0]=='en' and len(langs)==len(set(langs))
assert all(re.fullmatch('[a-z]{2,3}',lang) for lang in langs)
out.mkdir(parents=True,exist_ok=True)
def rows(file):
    with zipfile.ZipFile(src/(file+'.zip')).open(file+'.txt') as stream:
        for line in stream:
            yield line.decode().rstrip('\r\n').split('\t')
def key(s):
    return ''.join(c for c in unicodedata.normalize('NFD',s.lower()) if c.isalnum())
def text(s):
    return ' '.join(s.split())
def u16(n):return struct.pack('>H',n)
def u32(n):return struct.pack('>I',n)
def utf(s):
    b=s.encode()
    return u16(len(b))+b
def clean_ru(s):
    return bool(re.search('[А-Яа-яЁё]',s)) and not re.search('[A-Za-zІіЇїЄєЎў]',s)

# Exclude urban neighbourhoods, abandoned, destroyed and historic settlements.
towns=[r for r in rows('cities1000') if r[7] not in ('PPLX','PPLH','PPLQ','PPLW','PPLS','PPLF')]
towns=[r for r in towns if 'duplicate of' not in r[1].lower() and '(historical)' not in r[1].lower()]
# Duplicate records for Kiselyovsk, Solnechnogorsk and Naryan-Mar.
towns=[r for r in towns if r[0] not in {'12750521','13631665','13645359'}]
towns.sort(key=lambda r:(r[7] not in ('PPLC','PPLA','PPLG'),-int(r[14]),int(r[0])))
towns=towns[:130000]
assert len(towns)==len({r[0] for r in towns})==130000
areas={a[0]:a for a in (s.split('\t') for s in (src/'admin1CodesASCII.txt').read_text().splitlines())}
needed={r[0] for r in towns}|{r[3] for r in areas.values()}
labels=collections.defaultdict(dict)
aliases=collections.defaultdict(set)
qids={}
for row in rows('alternateNamesV2'):
    _,id,lang,name,pref,short,slang,old,_,end=row
    if id not in needed:continue
    if lang=='wkdt':
        qids[id]=name
        continue
    if lang not in langs:continue
    name=text(name)
    if not name or len(name)>96 or '://' in name:continue
    if lang=='ru' and not clean_ru(name):continue
    aliases[id].add(name)
    if old or end or (slang and not pref):continue
    score=(bool(pref),not bool(slang),not bool(short))
    if lang not in labels[id] or score>labels[id][lang][0]:
        labels[id][lang]=(score,name)
def label(id,lang,default=''):
    return labels[id].get(lang,(None,default))[1]
ru_geo={r[0] for r in towns if label(r[0],'ru')}
wd={}
wdfile=src/'wikidata.tsv'
if not wdfile.exists():wdfile=Path(__file__).with_name('wikidata-ru.tsv')
if 'ru' in langs and wdfile.exists():
    for s in wdfile.read_text().splitlines():
        id,qid,name=s.split('\t')
        name=re.sub(r' \([^()]+\)$','',name)
        if id in ru_geo or qids.get(id)!=qid or not clean_ru(name):continue
        wd[id]=text(name)

# Optional reviewed names and search-only aliases, independent of the on-device locale.
extra={'2867714':['München','Muenchen'],'2761369':['Wien'],'498817':['СПб','Питер'],
       '703448':['Kiev','Kyiv'],'524901':['МСК','Moskva'],'5128581':['NYC','New York']}
overrides={'703448':{'ru':'Киев','en':'Kyiv'},'498817':{'ru':'Санкт-Петербург','en':'Saint Petersburg'},
           '5128581':{'ru':'Нью-Йорк','en':'New York'},'524901':{'ru':'Москва','en':'Moscow'}}
# Local corrections are keyed by stable ID, never by time zone or English spelling.
corrections=Path(__file__).with_name('city-names.tsv')
for line in corrections.read_text().splitlines():
    if not line or line.startswith('#'):continue
    id,lang,value=line.split('\t')
    overrides.setdefault(id,{})[lang]=value
records=[]; search=[]; coverage=collections.Counter()
for r in towns:
    id=r[0]
    names=[overrides.get(id,{}).get(l,label(id,l,r[1] if l=='en' else wd.get(id,'') if l=='ru' else '')) for l in langs]
    area=areas.get(r[8]+'.'+r[10])
    regions=[overrides.get(area[3],{}).get(l,label(area[3],l,area[1] if l=='en' else ''))
             if area else '' for l in langs]
    if 'ru' in langs:
        i=langs.index('ru')
        regions[i]=regions[i].replace(' Область',' область').replace(' Край',' край')
    for l,n in zip(langs,names):
        if n:coverage[l]+=1
    fields=[r[17],r[8]]+names+regions
    assert r[17] and names[0]
    records.append((int(id),'\t'.join(fields).rstrip('\t')))
    nameset=set(names+[r[1],r[2]]+extra.get(id,[]))|aliases[id]
    for k in {key(a) for a in nameset}:
        if k:search.append((k,int(id)))
# Population ordering for prefix matches. Stable integer ids survive new snapshots.
rank={int(r[0]):i for i,r in enumerate(sorted(towns,key=lambda r:-int(r[14])))}
records.sort()
search.sort(key=lambda e:(e[0],rank[e[1]]))
# Independent deflate streams allow seeking inside the signed APK.
def pack(data,size,limit,entry):
    # Keep the same working buffer on Android as language columns grow.
    index=[]; chunks=[]
    def emit(rows):
        raw=b''.join(map(entry,rows))
        if len(raw)>65000:
            if len(rows)==1:raise ValueError("City record exceeds block limit")
            mid=len(rows)//2
            emit(rows[:mid]); emit(rows[mid:])
            return
        block=zlib.compress(raw,9)
        index.append(limit(rows[-1][0])+u32(len(block)))
        chunks.append(block)
    for i in range(0,len(data),size):
        emit(data[i:i+size])
    return u32(len(index))+b''.join(index),b''.join(chunks)
def three(i):return i.to_bytes(3,'big')
recordindex,body=pack(records,128,u32,lambda a:u32(a[0])+utf(a[1]))
lookupindex,lookup=pack(search,512,utf,lambda a:utf(a[0])+three(a[1])+three(rank[a[1]]))
top=sorted(rank,key=rank.get)[:50]
header=b'CAF1'+utf(','.join(langs))+u16(len(top))+b''.join(map(u32,top))+recordindex+lookupindex
blob=header+body+lookup
(out/'world.cdb').write_bytes(blob)
wd_added=sum(r[0] in wd and 'ru' not in overrides.get(r[0],{}) for r in towns)
report=dict(count=len(records),names=dict(coverage),geonames_ru=len(ru_geo),wikidata_ru=wd_added,aliases=len(search),index=len(header)+len(lookup),bytes=len(blob))
print(json.dumps(report,indent=2))
(src/'report.json').write_text(json.dumps(report,indent=2))
with (src/'check.tsv').open('w') as f:
    for id,t in records:print(id,t,sep='\t',file=f)
