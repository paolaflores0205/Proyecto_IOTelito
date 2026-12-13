const assert = require('node:assert/strict');
const fs = require('node:fs');
const html = fs.readFileSync('src/main/resources/templates/registro-taxista.html', 'utf8');
for (const script of html.matchAll(/<script[^>]*>([\s\S]*?)<\/script>/g)) new Function(script[1]);
const body = html.match(/form.elements.placaVehiculo.addEventListener\("input", function \(evento\) \{([\s\S]*?)\n        \}\);/)[1];
const handler = new Function('evento', body);
for (const [input, expected] of [['abc123', 'ABC-123'], ['ABC-123', 'ABC-123'], ['ABC', 'ABC'], ['ab1123', 'AB1-123']]) {
    const target = {value: input, selectionStart: input.length, setSelectionRange() {}};
    handler({target});
    assert.equal(target.value, expected);
}
console.log('Plate input: typing and paste checks passed');
