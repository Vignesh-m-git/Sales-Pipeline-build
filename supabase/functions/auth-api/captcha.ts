// Draws the captcha picture. Each character is a set of pen strokes that gets
// scaled, tilted, slanted and bent at random, then crossed with stray lines, so
// no two pictures of the same character match.

/** Leaves out characters that are easily confused, such as O and 0, or I, 1 and L. */
const ALPHABET = "ACDEHJKMNPRTUWXY3479";
export const CAPTCHA_LENGTH = 5;

const WIDTH = 480;
const HEIGHT = 160;

/** Pen strokes on a 1 x 1 square, as x,y pairs. */
// deno-fmt-ignore
const STROKES: Record<string, number[][]> = {
  A: [[0, 1, .5, 0, 1, 1], [.2, .64, .8, .64]],
  C: [[.95, .2, .76, .05, .5, 0, .24, .06, .06, .28, 0, .5, .06, .72, .24, .94, .5, 1, .76, .95, .95, .8]],
  D: [[0, 0, 0, 1, .45, 1, .8, .87, 1, .62, 1, .38, .8, .13, .45, 0, 0, 0]],
  E: [[1, 0, 0, 0, 0, 1, 1, 1], [0, .5, .8, .5]],
  H: [[0, 0, 0, 1], [1, 0, 1, 1], [0, .5, 1, .5]],
  J: [[.35, 0, .95, 0], [.8, 0, .8, .7, .7, .92, .45, 1, .18, .93, .05, .72]],
  K: [[0, 0, 0, 1], [.95, 0, 0, .58], [.32, .4, 1, 1]],
  M: [[0, 1, 0, 0, .5, .62, 1, 0, 1, 1]],
  N: [[0, 1, 0, 0, 1, 1, 1, 0]],
  P: [[0, 1, 0, 0, .6, 0, .9, .09, 1, .28, .9, .47, .6, .56, 0, .56]],
  R: [[0, 1, 0, 0, .6, 0, .9, .08, 1, .26, .9, .44, .6, .52, 0, .52], [.5, .52, 1, 1]],
  T: [[0, 0, 1, 0], [.5, 0, .5, 1]],
  U: [[0, 0, 0, .66, .12, .9, .5, 1, .88, .9, 1, .66, 1, 0]],
  W: [[0, 0, .25, 1, .5, .32, .75, 1, 1, 0]],
  X: [[0, 0, 1, 1], [1, 0, 0, 1]],
  Y: [[0, 0, .5, .5, 1, 0], [.5, .5, .5, 1]],
  3: [[.05, .13, .3, 0, .66, 0, .92, .14, .92, .34, .66, .48, .34, .48], [.66, .48, .98, .62, .98, .86, .68, 1, .3, 1, 0, .86]],
  4: [[.42, 0, 0, .66, 1, .66], [.72, .3, .72, 1]],
  7: [[0, 0, 1, 0, .4, 1]],
  9: [[.95, .3, .78, .54, .5, .6, .2, .53, .04, .3, .2, .07, .5, 0, .8, .07, .95, .3, .95, .62, .76, .92, .42, 1, .12, .92]],
};

/** Picks a new answer with the cryptographic random source, so it can't be predicted. */
export function newCaptchaAnswer(): string {
  let answer = "";
  while (answer.length < CAPTCHA_LENGTH) {
    const [byte] = crypto.getRandomValues(new Uint8Array(1));
    // Skip the few top values that would make some characters more likely than others.
    if (byte < 256 - (256 % ALPHABET.length)) answer += ALPHABET[byte % ALPHABET.length];
  }
  return answer;
}

/** Draws `answer` as a greyscale PNG. */
export function drawCaptcha(answer: string): Promise<Uint8Array<ArrayBuffer>> {
  const pixels = new Uint8Array(WIDTH * HEIGHT).fill(255);
  const between = (low: number, high: number) => low + Math.random() * (high - low);

  // A gentle wave bends the whole picture.
  const phaseX = between(0, 6.3), phaseY = between(0, 6.3);
  const bend = (x: number, y: number): [number, number] => [
    x + 7 * Math.sin(y / 26 + phaseX),
    y + 9 * Math.sin(x / 62 + phaseY),
  ];

  /** Draws a soft-edged line from a to b. */
  const line = (ax: number, ay: number, bx: number, by: number, radius: number, ink: number) => {
    const dx = bx - ax, dy = by - ay;
    const lengthSquared = dx * dx + dy * dy || 1;
    const minX = Math.max(0, Math.floor(Math.min(ax, bx) - radius - 1));
    const maxX = Math.min(WIDTH - 1, Math.ceil(Math.max(ax, bx) + radius + 1));
    const minY = Math.max(0, Math.floor(Math.min(ay, by) - radius - 1));
    const maxY = Math.min(HEIGHT - 1, Math.ceil(Math.max(ay, by) + radius + 1));
    for (let y = minY; y <= maxY; y++) {
      for (let x = minX; x <= maxX; x++) {
        const t = Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / lengthSquared));
        const distance = Math.hypot(x - ax - t * dx, y - ay - t * dy);
        const cover = Math.max(0, Math.min(1, radius + 0.5 - distance));
        const shade = 255 - cover * (255 - ink);
        const i = y * WIDTH + x;
        if (shade < pixels[i]) pixels[i] = shade;
      }
    }
  };

  const cell = (WIDTH - 60) / answer.length;
  [...answer].forEach((character, index) => {
    const width = cell * between(0.58, 0.72), height = HEIGHT * between(0.48, 0.6);
    const tilt = between(-0.3, 0.3), slant = between(-0.25, 0.25);
    const centreX = 30 + cell * (index + 0.5) + between(-5, 5);
    const centreY = HEIGHT / 2 + between(-9, 9);
    const radius = between(4.6, 6.2), ink = between(35, 85);
    const place = (u: number, v: number): [number, number] => {
      const y = (v - 0.5) * height, x = (u - 0.5) * width - y * slant;
      return bend(
        centreX + x * Math.cos(tilt) - y * Math.sin(tilt),
        centreY + x * Math.sin(tilt) + y * Math.cos(tilt),
      );
    };
    for (const stroke of STROKES[character]) {
      for (let i = 0; i + 3 < stroke.length; i += 2) {
        const [u1, v1, u2, v2] = stroke.slice(i, i + 4);
        const pieces = Math.max(1, Math.ceil(Math.hypot((u2 - u1) * width, (v2 - v1) * height) / 8));
        let from = place(u1, v1);
        for (let piece = 1; piece <= pieces; piece++) {
          const to = place(u1 + (u2 - u1) * piece / pieces, v1 + (v2 - v1) * piece / pieces);
          line(...from, ...to, radius, ink);
          from = to;
        }
      }
    }
  });

  for (let n = 0; n < 3; n++) {
    const base = between(0.25, 0.75) * HEIGHT, swing = between(12, 34);
    const pace = between(48, 100), phase = between(0, 6.3), radius = between(1.4, 2.3);
    const height = (x: number) => base + swing * Math.sin(x / pace + phase);
    for (let x = 0; x < WIDTH; x += 8) line(x, height(x), x + 8, height(x + 8), radius, 70);
  }
  for (let n = 0; n < 160; n++) {
    const x = between(0, WIDTH), y = between(0, HEIGHT);
    line(x, y, x + between(-2, 2), y + between(-2, 2), between(0.7, 1.5), between(90, 170));
  }

  return encodePng(pixels);
}

async function encodePng(pixels: Uint8Array): Promise<Uint8Array<ArrayBuffer>> {
  // Every row of a PNG starts with a filter byte; 0 means the row is stored as is.
  const rows = new Uint8Array((WIDTH + 1) * HEIGHT);
  for (let y = 0; y < HEIGHT; y++) {
    rows.set(pixels.subarray(y * WIDTH, (y + 1) * WIDTH), y * (WIDTH + 1) + 1);
  }
  const compressed = new Uint8Array(
    await new Response(new Blob([rows]).stream().pipeThrough(new CompressionStream("deflate"))).arrayBuffer(),
  );
  const header = new Uint8Array(13);
  const view = new DataView(header.buffer);
  view.setUint32(0, WIDTH);
  view.setUint32(4, HEIGHT);
  header[8] = 8; // bits per pixel; the remaining zeros mean greyscale, not interlaced

  const parts = [
    new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    pngChunk("IHDR", header),
    pngChunk("IDAT", compressed),
    pngChunk("IEND", new Uint8Array(0)),
  ];
  return new Uint8Array(await new Blob(parts).arrayBuffer());
}

function pngChunk(type: string, data: Uint8Array): Uint8Array<ArrayBuffer> {
  const chunk = new Uint8Array(data.length + 12);
  const view = new DataView(chunk.buffer);
  view.setUint32(0, data.length);
  chunk.set(new TextEncoder().encode(type), 4);
  chunk.set(data, 8);
  view.setUint32(data.length + 8, crc32(chunk.subarray(4, data.length + 8)));
  return chunk;
}

function crc32(bytes: Uint8Array): number {
  let crc = ~0;
  for (const byte of bytes) {
    crc ^= byte;
    for (let bit = 0; bit < 8; bit++) crc = (crc >>> 1) ^ (crc & 1 ? 0xedb88320 : 0);
  }
  return ~crc >>> 0;
}
