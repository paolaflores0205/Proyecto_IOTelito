const fs = require('node:fs');
const path = require('node:path');
const {chromium} = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
(async () => {
    const browser = await chromium.launch({channel:'msedge',headless:true});
    const results=[];
    try {
        const folder='target/responsive';
        const filter=process.argv[2];
        const fixtures=fs.readdirSync(folder).filter(f=>f.endsWith('.html') && (!filter || new RegExp(filter).test(f)));
        for (const width of [375,768,1024,1440]) {
            for (const file of [...fixtures,...(filter?[]:['login','registro'])]) {
                const page=await browser.newPage({viewport:{width,height:900}});
                await page.route('**/css/*.css', route => {
                    const name=path.basename(new URL(route.request().url()).pathname);
                    route.fulfill({contentType:'text/css',body:fs.readFileSync('src/main/resources/static/css/'+name,'utf8')});
                });
                await page.route('**/js/admin-menu.js', route => route.fulfill({contentType:'application/javascript',body:fs.readFileSync('src/main/resources/static/js/admin-menu.js','utf8')}));
                if(file.endsWith('.html')) {
                    const html=fs.readFileSync(folder+'/'+file,'utf8').replace('<head>', '<head><base href="https://bkmx72ue4k.execute-api.us-east-1.amazonaws.com/">');
                    await page.setContent(html,{waitUntil:'networkidle',timeout:30000});
                } else {
                    await page.goto('https://bkmx72ue4k.execute-api.us-east-1.amazonaws.com/'+(file==='login'?'':'taxistas/registro'),{waitUntil:'networkidle',timeout:30000});
                }
                const info=await page.evaluate(()=>({width:innerWidth,scroll:document.documentElement.scrollWidth,
                    tables:[...document.querySelectorAll('table')].length}));
                if(file.endsWith('.html') && width <= 900) {
                    const toggle=page.locator('.mobile-menu-toggle');
                    await toggle.click();
                    if(await toggle.getAttribute('aria-expanded') !== 'true') throw Error('Menu did not open');
                    await page.waitForFunction(() => Math.abs(document.querySelector('.sidebar').getBoundingClientRect().x) < .5);
                    if(file.includes('reportes')) await page.screenshot({path:folder+'/menu-open-'+width+'.png'});
                    await page.keyboard.press('Escape');
                    if(await toggle.getAttribute('aria-expanded') !== 'false') throw Error('Menu did not close');
                    await page.waitForFunction(() => getComputedStyle(document.querySelector('.sidebar')).visibility === 'hidden');
                }
                if(file.includes('reportes') && width <= 600) {
                    const dates=await page.locator('.real-bar-column > span').evaluateAll(nodes=>nodes.map(n=>{const r=n.getBoundingClientRect();return {top:r.top,bottom:r.bottom};}));
                    for(let i=1;i<dates.length;i++) if(dates[i].top<dates[i-1].bottom) throw Error('Overlapping chart dates');
                }
                results.push({file,width,...info,overflow:info.scroll>width+1});
                await page.screenshot({path:folder+'/'+file+'-'+width+'.png',fullPage:true});
                await page.close();
            }
        }
        fs.writeFileSync(folder+(filter?'/audit-followup.json':'/audit.json'),JSON.stringify(results,null,2));
        console.log(JSON.stringify({screens:results.length,overflow:results.filter(r=>r.overflow)},null,2));
    } finally {await browser.close();}
})();
