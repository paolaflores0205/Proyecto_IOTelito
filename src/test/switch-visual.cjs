const fs = require('node:fs');
const assert = require('node:assert/strict');
const {chromium} = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
(async () => {
    const browser = await chromium.launch({channel:'msedge',headless:true});
    try {
        const page = await browser.newPage();
        const css = fs.readFileSync('src/main/resources/static/css/admin.css', 'utf8');
        await page.setContent(`<style>${css}</style><button class="switch"><span class="switch-dot"></span></button><button class="switch off"><span class="switch-dot"></span></button>`);
        const boxes = await page.locator('.switch').evaluateAll(nodes => nodes.map(n => {
            const track = n.getBoundingClientRect(), dot = n.firstElementChild.getBoundingClientRect();
            return {width:track.width, height:track.height, x:dot.x-track.x, y:dot.y-track.y, dot:dot.width};
        }));
        assert.deepEqual(boxes[0], {width:44,height:24,x:22,y:2,dot:20});
        assert.deepEqual(boxes[1], {width:44,height:24,x:2,y:2,dot:20});
        console.log('Switch geometry: ON right, OFF left, both within track');
    } finally { await browser.close(); }
})();
