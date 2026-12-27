// Times index.html in Chrome without a graphics card: node run.js <scene>...
const { chromium } = require('playwright'), http = require('http'), fs = require('fs'), path = require('path');
const types = { '.js': 'text/javascript', '.json': 'application/json', '.html': 'text/html' };
const server = http.createServer((q, s) => fs.readFile(path.join(__dirname, path.normalize(q.url.split('?')[0])), (e, d) => { s.writeHead(e ? 404 : 200, { 'content-type': types[path.extname(q.url.split('?')[0])] || 'text/plain' }); s.end(d) })).listen(0, '127.0.0.1');
(async () => {
  const browser = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  for (const scene of process.argv.slice(2)) {
    const page = await browser.newPage({ viewport: { width: 1600, height: 900 } }); page.on('pageerror', e => console.log(e.message));
    await page.goto(`http://127.0.0.1:${server.address().port}/index.html?scene=${scene}`); await page.waitForFunction('window.ready');
    await page.evaluate('draw()'); let t = Date.now(); for (let i = 0; i < 20; i++) await page.evaluate('draw()');
    const each = (Date.now() - t) / 20; t = Date.now(); await page.screenshot({ path: path.join(__dirname, scene + '.png') }); console.log(scene, each, 'ms a frame, picture taken in', Date.now() - t, 'ms');
  }
  await browser.close(); server.close();
})();
