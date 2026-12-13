const fs = require('node:fs');
const assert = require('node:assert/strict');
const {chromium} = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
(async () => {
    const browser = await chromium.launch({channel:'msedge', headless:true});
    try {
        for (const width of [1440, 1024]) {
            const page = await browser.newPage({viewport:{width,height:1000}});
            await page.route('**/*', route => route.abort());
            await page.setContent(fs.readFileSync('target/reportes-preview.html','utf8'), {waitUntil:'domcontentloaded'});
            await page.addStyleTag({content:fs.readFileSync('src/main/resources/static/css/admin.css','utf8')});
            assert.equal(await page.locator('.real-bar-column').count(),14);
            assert.equal(await page.locator('body').evaluate(el => el.scrollWidth > innerWidth),false);
            await page.screenshot({path:`target/reportes-${width}.png`,fullPage:true});
            await page.close();
        }
        console.log('Report layouts rendered without horizontal overflow');
    } finally { await browser.close(); }
})();
