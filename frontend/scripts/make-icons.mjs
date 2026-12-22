// Generates public/icons/icon-192.png and icon-512.png without any dependencies.
// Draws a simple indigo tile with a white bus glyph.
import { deflateSync } from 'node:zlib';
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = dirname(fileURLToPath(import.meta.url));
const outDir = join(__dirname, '..', 'public', 'icons');
mkdirSync(outDir, { recursive: true });

const CRC_TABLE = (() => {
  const table = new Int32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) {
      c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    }
    table[n] = c;
  }
  return table;
})();

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) {
    c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  }
  return (c ^ 0xffffffff) >>> 0;
}

function chunk(type, data) {
  const length = Buffer.alloc(4);
  length.writeUInt32BE(data.length, 0);
  const typeBuf = Buffer.from(type, 'ascii');
  const crcBuf = Buffer.alloc(4);
  crcBuf.writeUInt32BE(crc32(Buffer.concat([typeBuf, data])), 0);
  return Buffer.concat([length, typeBuf, data, crcBuf]);
}

function encodePng(width, height, rgba) {
  const stride = width * 4;
  const raw = Buffer.alloc((stride + 1) * height);
  for (let y = 0; y < height; y++) {
    raw[y * (stride + 1)] = 0; // filter: none
    rgba.copy(raw, y * (stride + 1) + 1, y * stride, (y + 1) * stride);
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8; // bit depth
  ihdr[9] = 6; // color type RGBA
  ihdr[10] = 0;
  ihdr[11] = 0;
  ihdr[12] = 0;
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr),
    chunk('IDAT', deflateSync(raw, { level: 9 })),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

function fillRect(rgba, width, x0, y0, x1, y1, color) {
  const minX = Math.max(0, Math.floor(x0));
  const minY = Math.max(0, Math.floor(y0));
  const maxX = Math.min(width - 1, Math.ceil(x1));
  const maxY = Math.min(rgba.length / (width * 4) - 1, Math.ceil(y1));
  for (let y = minY; y <= maxY; y++) {
    for (let x = minX; x <= maxX; x++) {
      const i = (y * width + x) * 4;
      rgba[i] = color[0];
      rgba[i + 1] = color[1];
      rgba[i + 2] = color[2];
      rgba[i + 3] = color[3];
    }
  }
}

function makeIcon(size) {
  const rgba = Buffer.alloc(size * size * 4);
  const indigo = [30, 58, 138, 255]; // #1e3a8a
  const blue = [37, 99, 235, 255]; // #2563eb
  const white = [255, 255, 255, 255];

  fillRect(rgba, size, 0, 0, size, size, indigo);
  // accent stripe at the bottom
  fillRect(rgba, size, 0, size * 0.86, size, size, blue);

  // bus body
  const bx0 = size * 0.18;
  const bx1 = size * 0.82;
  const by0 = size * 0.28;
  const by1 = size * 0.7;
  fillRect(rgba, size, bx0, by0, bx1, by1, white);

  // windows
  const winY0 = size * 0.34;
  const winY1 = size * 0.5;
  const gap = size * 0.03;
  const winW = (bx1 - bx0 - gap * 4) / 3;
  for (let w = 0; w < 3; w++) {
    const wx0 = bx0 + gap + w * (winW + gap);
    fillRect(rgba, size, wx0, winY0, wx0 + winW, winY1, blue);
  }

  // door line / bumper
  fillRect(rgba, size, bx0 + gap, size * 0.56, bx1 - gap, size * 0.6, blue);
  // wheels
  const wheelR = size * 0.05;
  const wheelY = by1;
  for (const cx of [bx0 + size * 0.14, bx1 - size * 0.14]) {
    for (let y = -wheelR; y <= wheelR; y++) {
      for (let x = -wheelR; x <= wheelR; x++) {
        if (x * x + y * y <= wheelR * wheelR) {
          const px = Math.round(cx + x);
          const py = Math.round(wheelY + y);
          if (px >= 0 && px < size && py >= 0 && py < size) {
            const i = (py * size + px) * 4;
            rgba[i] = 15;
            rgba[i + 1] = 23;
            rgba[i + 2] = 42;
            rgba[i + 3] = 255;
          }
        }
      }
    }
  }

  return encodePng(size, size, rgba);
}

for (const size of [192, 512]) {
  const file = join(outDir, `icon-${size}.png`);
  writeFileSync(file, makeIcon(size));
  console.log('written', file);
}
