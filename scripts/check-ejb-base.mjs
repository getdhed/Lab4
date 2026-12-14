import assert from 'node:assert/strict';
import {mkdir, writeFile} from 'node:fs/promises';
const base = 'http://127.0.0.1:8079/TimeService';
const page = await fetch(base + '/ejb.html');
assert.equal(page.status, 200);
assert.match(await page.text(), /Вызвать EJB/);
const statusResponse = await fetch(base + '/api/ejb/status');
assert.equal(statusResponse.status, 200);
const status = await statusResponse.json();
assert.equal(status.enabled, false);
assert.equal(status.interface, 'com.example.ejb.CalculatorRemote');
for (const [body, expected] of [[{expression:'2+4*7'},503], [{},400], [{expression:123},400]]) {
    const response = await fetch(base + '/api/ejb/calculate', {
        method: 'POST', headers: {'Content-Type':'application/json'}, body:JSON.stringify(body)
    });
    assert.equal(response.status, expected);
    assert.equal(typeof (await response.json()).error, 'string');
}
await mkdir('test-results', {recursive:true});
await writeFile('test-results/ejb-base.json', JSON.stringify({passed:true, scope:'Page, configuration, disabled client and validation only; no real remote server invoked.', status},null,2));
console.log('PASS: EJB page, disabled configuration, HTTP 503 and input validation. Remote invocation not tested.');
