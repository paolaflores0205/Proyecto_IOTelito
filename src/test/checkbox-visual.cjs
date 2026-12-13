const fs = require('node:fs');
const assert = require('node:assert/strict');
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
(async () => {
    const browser = await chromium.launch({ channel: 'msedge', headless: true });
    try {
        const page = await browser.newPage();
        const css = fs.readFileSync('src/main/resources/static/css/registro-taxista.css', 'utf8');
        await page.setContent(`<style>${css}</style><label class="material-checkbox"><input type="checkbox"><input type="hidden"><span class="checkmark"><span class="material-symbols-rounded">check</span></span></label>`);
        const check = page.locator('input[type=checkbox]');
        await check.evaluate(el => el.checked = true);
        await page.waitForFunction(() => getComputedStyle(document.querySelector('.checkmark')).backgroundColor === 'rgb(0, 194, 168)');
        assert.equal(await page.locator('.checkmark .material-symbols-rounded').evaluate(el => getComputedStyle(el).opacity), '1');
        assert.notEqual(await page.locator('.checkmark').evaluate(el => getComputedStyle(el).backgroundColor), 'rgba(0, 0, 0, 0)');
        console.log('Checkbox checked style visible with Thymeleaf hidden input');
    } finally { await browser.close(); }
})();
