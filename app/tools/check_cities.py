"""Verify the generated catalogue, independently of the Android runtime."""
import collections, io, json, sys, zlib
from pathlib import Path

source=Path(sys.argv[1] if len(sys.argv)>1 else 'assets/cities/world.cdb')

def num(f,width):
    raw=f.read(width)
    assert len(raw)==width
    return int.from_bytes(raw,'big')

def string(f):
    return f.read(num(f,2)).decode()

def blocks(f,index):
    for end,size in index:
        compressed=f.read(size)
        assert size<=65536 and len(compressed)==size
        raw=zlib.decompress(compressed)
        assert len(raw)<65536
        stream=io.BytesIO(raw)
        yield stream,end
        assert stream.tell()==len(raw)

with source.open('rb') as f:
    assert f.read(4)==b'CAF1'
    languages=string(f).split(',')
    top=[num(f,4) for _ in range(num(f,2))]
    data=[(num(f,4),num(f,4)) for _ in range(num(f,4))]
    lookup=[(string(f),num(f,4)) for _ in range(num(f,4))]
    ids=set()
    last=0
    coverage=collections.Counter()
    for stream,end in blocks(f,data):
        while stream.tell()<len(stream.getbuffer()):
            id=num(stream,4)
            assert last<id<1<<24
            ids.add(id)
            last=id
            zone,country,*values=string(stream).split('\t')
            assert zone and country and values[0]
            for language,name in zip(languages,values):
                if name:coverage[language]+=1
        assert last==end
    assert len(ids)==130000 and set(top)<=ids
    ranks={}
    previous=('',-1)
    probes={'киев':703448,'kiev':703448,'kyiv':703448,'munchen':2867714,
            'wien':2761369,'спб':498817,'тула':480562,'london':2643743}
    for stream,end in blocks(f,lookup):
        while stream.tell()<len(stream.getbuffer()):
            name=string(stream)
            id=num(stream,3)
            rank=num(stream,3)
            assert id in ids and rank<len(ids)
            assert ranks.setdefault(id,rank)==rank
            assert (name,rank)>previous
            previous=(name,rank)
            if probes.get(name)==id:del probes[name]
        assert previous[0]==end
    assert len(set(ranks.values()))==len(ids) and not f.read(1)
    if 'ru' in languages:assert not probes,probes
    print(json.dumps(dict(records=len(ids),coverage=coverage,size=source.stat().st_size)))
