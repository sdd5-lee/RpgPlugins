"""필요한 만큼만 있는 NBT 읽기와 쓰기."""
import struct
import numpy as np

END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTES, STR, LIST, COMP, INTS, LONGS = range(13)


class Tag:
    """종류를 정해 둔 값. 파이썬 값만으로 종류를 알 수 없을 때 쓴다."""
    __slots__ = ("kind", "value")

    def __init__(self, kind, value):
        self.kind, self.value = kind, value


def byte(v): return Tag(BYTE, v)
def short(v): return Tag(SHORT, v)
def long(v): return Tag(LONG, v)
def floating(v): return Tag(FLOAT, v)


def _kind(v):
    if isinstance(v, Tag): return v.kind
    if isinstance(v, bool): return BYTE
    if isinstance(v, int): return INT
    if isinstance(v, float): return DOUBLE
    if isinstance(v, str): return STR
    if isinstance(v, dict): return COMP
    if isinstance(v, (list, tuple)): return LIST
    if isinstance(v, np.ndarray):
        return {1: BYTES, 4: INTS, 8: LONGS}[v.dtype.itemsize]
    raise TypeError(type(v))


def _text(out, s):
    b = s.encode("utf-8")
    out.append(struct.pack(">H", len(b)))
    out.append(b)


def _payload(out, kind, v):
    if isinstance(v, Tag): v = v.value
    if kind == BYTE: out.append(struct.pack(">b", int(v)))
    elif kind == SHORT: out.append(struct.pack(">h", v))
    elif kind == INT: out.append(struct.pack(">i", v))
    elif kind == LONG: out.append(struct.pack(">q", v))
    elif kind == FLOAT: out.append(struct.pack(">f", v))
    elif kind == DOUBLE: out.append(struct.pack(">d", v))
    elif kind == STR: _text(out, v)
    elif kind == COMP:
        for k, x in v.items():
            t = _kind(x)
            out.append(bytes([t]))
            _text(out, k)
            _payload(out, t, x)
        out.append(b"\0")
    elif kind == LIST:
        t = _kind(v[0]) if len(v) else END
        out.append(struct.pack(">bi", t, len(v)))
        for x in v: _payload(out, t, x)
    else:
        a = np.ascontiguousarray(v)
        out.append(struct.pack(">i", a.size))
        out.append(a.astype(a.dtype.newbyteorder(">")).tobytes())


def dump(value):
    out = [b"\x0a\0\0"]
    _payload(out, COMP, value)
    return b"".join(out)


def load(data):
    pos = 0

    def take(fmt):
        nonlocal pos
        v = struct.unpack_from(fmt, data, pos)[0]
        pos += struct.calcsize(fmt)
        return v

    def text():
        nonlocal pos
        n = take(">H")
        s = data[pos:pos + n].decode("utf-8", "replace")
        pos += n
        return s

    def read(kind):
        nonlocal pos
        if kind in (BYTE, SHORT, INT, LONG, FLOAT, DOUBLE):
            return take(">" + " bhiqfd"[kind])
        if kind == STR: return text()
        if kind == LIST:
            t, n = take(">b"), take(">i")
            return [read(t) for _ in range(n)]
        if kind == COMP:
            d = {}
            while True:
                t = take(">b")
                if t == END: return d
                k = text()
                d[k] = read(t)
        size = {BYTES: 1, INTS: 4, LONGS: 8}[kind]
        n = take(">i")
        a = np.frombuffer(data, dtype=f">i{size}", count=n, offset=pos)
        pos += n * size
        return a

    kind = take(">b")
    text()
    return read(kind)
