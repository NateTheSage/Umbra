// Renders Umbra's PNGs from the SVGs make.py writes, with the Chromium Playwright has.
//
//     python3 branding/make.py && node branding/render.js
//
// Writes the legacy launcher icons (pre-Android 8), the store icon and feature graphic
// (fastlane), the GitHub social preview, and a contact sheet to check the icon under
// different launcher masks and as a themed icon.
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');

const root = path.resolve(__dirname, '..');
const read = (p) => fs.readFileSync(path.join(root, p), 'utf8');
// Inlined: a page set with setContent can't load file:// fonts.
const fontUrl = (p) => 'data:font/ttf;base64,' + fs.readFileSync(path.join(root, p)).toString('base64');

const mark = read('branding/umbra-mark.svg');
const legacy = read('branding/umbra-icon-legacy.svg');
const full = read('branding/umbra-icon.svg');
const mono = read('branding/umbra-monochrome.svg');

const fonts = `
@font-face { font-family: Wordmark; src: url(${fontUrl('app/src/main/res/font/stealth_medium.ttf')}); }
@font-face { font-family: Lato; font-weight: 600; src: url(${fontUrl('app/src/main/res/font/lato_semibold.ttf')}); }
@font-face { font-family: Lato; font-weight: 300; src: url(${fontUrl('app/src/main/res/font/lato_light.ttf')}); }
* { margin: 0; padding: 0; box-sizing: border-box; }
html, body { background: transparent; }
svg { display: block; width: 100%; height: 100%; }
`;

const page = (body, css = '') => `<!doctype html><html><head><meta charset="utf-8"><style>${fonts}${css}</style></head><body>${body}</body></html>`;

// The wide images: the mark on the left, the name and what it is on the right.
function banner({ width, height, markSize, title, tagline, chips, footer }) {
  const css = `
  body { width: ${width}px; height: ${height}px; overflow: hidden;
    background:
      radial-gradient(circle at ${markSize * 0.62}px 50%, rgba(158,102,224,.28), rgba(255,92,154,.06) ${markSize * 0.55}px, transparent ${markSize * 0.95}px),
      #0E0E12;
    color: #EBEBFF; font-family: Lato; }
  .wrap { display: flex; align-items: center; height: 100%; padding: 0 ${width * 0.06}px 0 ${width * 0.035}px; gap: ${width * 0.035}px; }
  .mark { width: ${markSize}px; height: ${markSize}px; flex: none; }
  .title { font-family: Wordmark; font-size: ${title}px; letter-spacing: .14em; line-height: 1; }
  .rule { height: ${Math.max(3, title * 0.045)}px; width: ${title * 1.6}px; margin: ${title * 0.2}px 0 ${title * 0.24}px;
    background: linear-gradient(90deg, #9E66E0, #FF5C9A); border-radius: 99px; }
  .tagline { font-weight: 600; font-size: ${tagline}px; line-height: 1.2; }
  .chips { display: flex; flex-wrap: nowrap; gap: ${tagline * 0.24}px; margin-top: ${tagline * 0.62}px; }
  .chip { font-weight: 600; font-size: ${tagline * 0.5}px; padding: ${tagline * 0.14}px ${tagline * 0.34}px; white-space: nowrap;
    border-radius: 99px; background: rgba(235,235,255,.07); border: 1px solid rgba(235,235,255,.16); color: #D6D6F0; }
  .footer { font-weight: 300; font-size: ${tagline * 0.52}px; color: #A7A7C2; margin-top: ${tagline * 0.75}px; }
  `;
  const chipHtml = chips.map((c) => `<span class="chip">${c}</span>`).join('');
  return page(`<div class="wrap"><div class="mark">${mark}</div><div>
    <div class="title">UMBRA</div><div class="rule"></div>
    <div class="tagline">Reddit, without the account.</div>
    <div class="chips">${chipHtml}</div>
    ${footer ? `<div class="footer">${footer}</div>` : ''}
  </div></div>`, css);
}

function icon(size, shape) {
  const radius = shape === 'round' ? '50%' : shape === 'rounded' ? '18%' : '0';
  return page(`<div style="width:${size}px;height:${size}px;border-radius:${radius};overflow:hidden">${legacy}</div>`,
    `body { width:${size}px; height:${size}px; }`);
}

function sheet() {
  // Adaptive icons: launchers show the 108-unit canvas through a 72-unit mask.
  const masked = (radius, label) => `<figure><div class="m" style="border-radius:${radius}">${full}</div><figcaption>${label}</figcaption></figure>`;
  const themed = (bg, fg, label) => `<figure><div class="m" style="border-radius:50%;background:${bg}"><div class="mono" style="color:${fg}">${mono.replace(/#000/g, 'currentColor')}</div></div><figcaption>${label}</figcaption></figure>`;
  const small = [48, 36, 24].map((s) => `<figure><div style="width:${s}px;height:${s}px;border-radius:50%;overflow:hidden">${legacy}</div><figcaption>${s}px</figcaption></figure>`).join('');
  const css = `
  body { width: 1200px; padding: 32px; background: #2b2b33; color: #ddd; font: 15px Lato; }
  h2 { font-weight: 600; margin: 8px 0 14px; }
  .row { display: flex; gap: 28px; align-items: flex-end; margin-bottom: 26px; flex-wrap: wrap; }
  figure { text-align: center; } figcaption { margin-top: 8px; }
  .m { width: 192px; height: 192px; overflow: hidden; position: relative; }
  .m > svg { position: absolute; width: 150%; height: 150%; left: -25%; top: -25%; }
  .mono { position: absolute; width: 150%; height: 150%; left: -25%; top: -25%; }
  .light { background: #ECE8F4; padding: 18px; border-radius: 16px; }
  `;
  return page(`
    <h2>Launcher masks</h2>
    <div class="row">${masked('50%', 'circle')}${masked('30%', 'squircle-ish')}${masked('14%', 'rounded square')}${masked('50% 50% 50% 14%', 'teardrop')}</div>
    <h2>Themed icon (Android 13+) and small sizes</h2>
    <div class="row">${themed('#3B2F55', '#E7DEFF', 'themed, dark')}<div class="light">${themed('#E6DEFF', '#2D1F4E', 'themed, light')}</div>${small}</div>`, css);
}

(async () => {
  const browser = await chromium.launch();
  const shot = async (html, file, w, h, scale = 1) => {
    const p = await browser.newPage({ viewport: { width: w, height: h }, deviceScaleFactor: scale });
    await p.setContent(html, { waitUntil: 'load' });
    await p.evaluate(() => document.fonts.ready);
    fs.mkdirSync(path.dirname(path.join(root, file)), { recursive: true });
    await p.screenshot({ path: path.join(root, file), omitBackground: true, fullPage: true });
    await p.close();
  };

  const densities = { mdpi: 48, hdpi: 72, xhdpi: 96, xxhdpi: 144, xxxhdpi: 192 };
  for (const [d, px] of Object.entries(densities)) {
    await shot(icon(px, 'rounded'), `app/src/main/res/mipmap-${d}/ic_launcher.png`, px, px);
    await shot(icon(px, 'round'), `app/src/main/res/mipmap-${d}/ic_launcher_round.png`, px, px);
  }
  await shot(icon(512, 'square'), 'fastlane/metadata/android/en-US/images/icon.png', 512, 512);

  const chips = ['No login', 'Redlib fallback', 'Tor &amp; proxies', 'Material 3'];
  await shot(banner({ width: 1280, height: 640, markSize: 430, title: 116, tagline: 44, chips,
    footer: 'The successor to Stealth &middot; open source, GPLv3 &middot; Android 7+' }),
    'branding/social-preview.png', 1280, 640);
  await shot(banner({ width: 1024, height: 500, markSize: 340, title: 92, tagline: 35, chips, footer: '' }),
    'fastlane/metadata/android/en-US/images/featureGraphic.png', 1024, 500);

  await shot(sheet(), 'branding/preview-sheet.png', 1264, 600);
  await browser.close();
  console.log('rendered');
})();
