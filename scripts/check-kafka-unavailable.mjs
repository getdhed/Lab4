import assert from 'node:assert/strict';
import { writeFile, mkdir } from 'node:fs/promises';
const base = 'http://127.0.0.1:8079/TimeService';
const response = await fetch(base + '/api/kafka/messages', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({expression: '2+4*7', producer: 1})
});
assert.equal(response.status, 503);
const error = await response.json();
assert.equal(typeof error.error, 'string');
const normal = await fetch(base + '/api/calculate?expression=2%2B4*7');
assert.equal(normal.status, 200);
assert.equal((await normal.json()).result, 30);
await mkdir('test-results', { recursive: true });
await writeFile('test-results/kafka-unavailable.json', JSON.stringify({
    passed: true, kafkaStatus: 503, calculatorStatus: 200, error
}, null, 2));
console.log('PASS: unavailable Kafka returns 503; normal calculator still works.');
