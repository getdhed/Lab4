import assert from 'node:assert/strict';
import { mkdir, writeFile } from 'node:fs/promises';

const base = 'http://127.0.0.1:8079/TimeService/api/kafka';
const delay = ms => new Promise(resolve => setTimeout(resolve, ms));
const sent = [];

async function post(body) {
    return fetch(base + '/messages', {
        method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body)
    });
}

let ready;
for (let i = 0; i < 45; i++) {
    const status = await (await fetch(base + '/status')).json();
    if (Object.keys(status.assignments ?? {}).length === 2 &&
        Object.values(status.assignments).every(partitions => partitions.length > 0)) {
        ready = status;
        break;
    }
    await delay(1000);
}
assert.ok(ready, 'Two local consumers must both have partition assignments.');
assert.equal(ready.activeConsumers, 2);

for (const invalid of [{}, { expression: '1/0' }, { expression: '(2+3)' },
    { expression: 25 }, { expression: '2+4', producer: 3 }, { expression: '2+4', producer: 1.5 }]) {
    const response = await post(invalid);
    assert.equal(response.status, 400, JSON.stringify(invalid));
    assert.equal(typeof (await response.json()).error, 'string');
}
for (let i = 0; i < 20; i++) {
    const producer = i % 2 + 1;
    const expression = `${i}+4*7`;
    const response = await post({ expression, producer });
    assert.equal(response.status, 200, await response.clone().text());
    const record = await response.json();
    assert.equal(record.message.result, i + 28);
    assert.ok(record.message.producer.endsWith('-' + producer));
    sent.push(record);
}
let received = [];
for (let i = 0; i < 30; i++) {
    const messages = await (await fetch(base + '/messages')).json();
    received = messages.filter(record => {
        try { return sent.some(item => item.message.id === JSON.parse(record.value).id); }
        catch { return false; }
    });
    if (received.length === sent.length) break;
    await delay(500);
}
assert.equal(received.length, sent.length, 'Every acknowledged record must be received.');
assert.equal(new Set(received.map(record => JSON.parse(record.value).id)).size, sent.length);
assert.equal(new Set(received.map(record => record.consumer)).size, 2, 'Both consumers must receive records.');
assert.equal(new Set(sent.map(record => record.partition)).size, 2, 'Both partitions must receive records.');
for (const record of received) {
    const message = JSON.parse(record.value);
    const acknowledged = sent.find(item => item.message.id === message.id);
    assert.equal(record.partition, acknowledged.partition);
    assert.equal(record.offset, acknowledged.offset);
}
await mkdir('test-results', { recursive: true });
await writeFile('test-results/kafka-integration.json', JSON.stringify({
    checkedAt: new Date().toISOString(), passed: true, ready, sent, received
}, null, 2));
console.log('PASS: two producers, two consumers, two partitions, 20 messages, invalid input.');
