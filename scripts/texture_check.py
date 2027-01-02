"""Bounded PNG scanline decoding without a native imaging dependency."""
import struct
import zlib

from resource_rules import require

MAX_TEXTURE = 2048
ADAM7 = [(0,0,8,8),(4,0,8,8),(0,4,4,8),(2,0,4,4),(0,2,2,4),(1,0,2,2),(0,1,1,2)]
DEPTHS = {0:(1,2,4,8,16), 2:(8,16), 3:(1,2,4,8), 4:(8,16), 6:(8,16)}


def check_png(data, name):
    require(data.startswith(b'\x89PNG\r\n\x1a\n'), name)
    pos = 8
    palette = ended = closed = False
    compressed = bytearray()
    while pos < len(data):
        require(pos+12 <= len(data), name)
        length, tag = struct.unpack_from('>I4s', data, pos)
        end = pos+8+length
        require(end+4 <= len(data) and zlib.crc32(data[pos+4:end]) ==
                int.from_bytes(data[end:end+4],'big'), name)
        chunk = data[pos+8:end]
        if pos == 8:
            require(tag == b'IHDR' and length == 13, name)
            w,h,depth,color,codec,filtering,interlace = struct.unpack('>IIBBBBB',chunk)
            require(0 < w <= MAX_TEXTURE and 0 < h <= MAX_TEXTURE, name+': dimensions')
            require(depth in DEPTHS.get(color,()) and codec==filtering==0 and interlace<=1, name)
        elif tag == b'PLTE':
            require(not palette and not compressed and color not in (0,4)
                    and 0 < length <= 768 and length%3==0 and (color!=3 or length//3<=2**depth), name)
            palette = True
        elif tag == b'IDAT':
            require(not closed and (palette or color!=3), name)
            compressed.extend(chunk)
        elif tag == b'IEND':
            require(not length and end+4==len(data), name)
            ended = True
        else:
            require(tag.isalpha() and tag[0] & 32, name)
            closed = bool(compressed)
        pos = end+4
    require(ended and compressed, name)
    bits = depth * {0:1,2:3,3:1,4:2,6:4}[color]
    rows = []
    for x,y,dx,dy in ADAM7 if interlace else [(0,0,1,1)]:
        width = len(range(x,w,dx))
        if width:
            rows.extend([1+(bits*width+7)//8]*len(range(y,h,dy)))
    decoder = zlib.decompressobj()
    expected = sum(rows)
    try:
        pixels = decoder.decompress(compressed,expected+1)
    except zlib.error as exc:
        raise ValueError(name) from exc
    require(decoder.eof and not decoder.unused_data and len(pixels)==expected, name)
    offset = 0
    for size in rows:
        require(pixels[offset]<=4, name)
        offset += size
