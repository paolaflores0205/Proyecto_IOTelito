const base = process.argv[2];
(async () => {
    const page = await fetch(base + '/taxistas/registro');
    const html = await page.text();
    const token = html.match(/name="_csrf"[^>]*value="([^"]+)"/)[1];
    const cookie = page.headers.getSetCookie().map(x => x.split(';')[0]).join('; ');
    for (const sendHeader of [false, true]) {
        const data = new FormData();
        data.set('_csrf', token);
        data.set('nombres', '');
        const headers = {Cookie: cookie};
        if (sendHeader) headers['X-CSRF-TOKEN'] = token;
        const result = await fetch(base + '/taxistas/registro', {method:'POST', headers, body:data});
        console.log('Empty multipart, CSRF ' + (sendHeader ? 'header' : 'body') + ': ' + result.status);
    }
    const renewed = await fetch(base + '/taxistas/registro/csrf', {headers: {Cookie:'JSESSIONID=expired-session-test'}});
    const fresh = await renewed.json();
    const freshCookie = renewed.headers.getSetCookie().map(x => x.split(';')[0]).join('; ');
    const data = new FormData();
    data.set(fresh.parameterName, fresh.token);
    const result = await fetch(base + '/taxistas/registro', {
        method:'POST', headers:{Cookie:freshCookie}, body:data
    });
    if(result.status !== 200) throw new Error('Renewed session failed: '+result.status);
    console.log('Expired session renewed, empty form returned validation: 200');
})();
