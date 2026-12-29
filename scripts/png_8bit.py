"""Пересохраняет PNG с глубиной, которую не читает игра, в обычные 8 бит."""
import struct
import zlib

SIGNATURE = b"\x89PNG\r\n\x1a\n"
CHANNELS = {0: 1, 2: 3, 4: 2, 6: 4}
GREY, INDEXED, GREY_ALPHA = 0, 3, 4


def read_chunks(data):
    position = len(SIGNATURE)
    while position < len(data):
        length, kind = struct.unpack_from(">I4s", data, position)
        yield kind, data[position + 8:position + 8 + length]
        position += length + 12


def write_chunk(kind, body):
    return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))


def paeth(left, up, corner):
    base = left + up - corner
    distances = (abs(base - left), abs(base - up), abs(base - corner))
    return (left, up, corner)[distances.index(min(distances))]


def unfilter(raw, stride, step):
    previous = bytearray(stride)
    for start in range(0, len(raw), stride + 1):
        kind = raw[start]
        row = bytearray(raw[start + 1:start + 1 + stride])
        for i in range(stride if kind else 0):
            left = row[i - step] if i >= step else 0
            up = previous[i]
            corner = previous[i - step] if i >= step else 0
            row[i] = (row[i] + (left, up, (left + up) // 2, paeth(left, up, corner))[kind - 1]) & 255
        yield row
        previous = row


def convert(data):
    """Возвращает новый файл или None, если игра читает и этот."""
    if not data.startswith(SIGNATURE):
        return None
    chunks = list(read_chunks(data))
    width, height, depth, color, _, _, interlace = struct.unpack(">IIBBBBB", chunks[0][1])
    if depth == 8 or color == INDEXED:
        return None
    transparent = next((body for kind, body in chunks if kind == b"tRNS"), None)
    if interlace or (transparent and (color != GREY or depth == 16)):
        raise ValueError("Такой вид PNG не поддержан")
    key = struct.unpack(">H", transparent)[0] if transparent else None

    channels = CHANNELS[color]
    stride = (width * channels * depth + 7) // 8
    raw = zlib.decompress(b"".join(body for kind, body in chunks if kind == b"IDAT"))
    rows = bytearray()
    for row in unfilter(raw, stride, max(1, channels * depth // 8)):
        rows.append(0)
        if depth == 16:
            rows += row[::2]
        else:
            top = (1 << depth) - 1
            for x in range(width):
                shift = 8 - depth - x * depth % 8
                value = row[x * depth // 8] >> shift & top
                rows.append(value * 255 // top)
                if transparent:
                    rows.append(0 if value == key else 255)
    color = GREY_ALPHA if transparent else color
    header = struct.pack(">IIBBBBB", width, height, 8, color, 0, 0, 0)
    return (SIGNATURE + write_chunk(b"IHDR", header) + write_chunk(b"IDAT", zlib.compress(bytes(rows), 9))
            + write_chunk(b"IEND", b""))
