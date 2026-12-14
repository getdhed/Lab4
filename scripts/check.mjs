import assert from 'node:assert/strict';
import { mkdir, writeFile } from 'node:fs/promises';

const base = 'http://127.0.0.1:8079/TimeService';
const results = [];

async function rest(expression, expected, status = 200) {
    const query = expression === null ? '' : '?expression=' + encodeURIComponent(expression);
    const response = await fetch(base + '/api/calculate' + query);
    assert.equal(response.status, status, expression);
    assert.match(response.headers.get('content-type'), /application\/json/);
    const body = await response.json();
    if (status === 200) {
        assert.equal(body.result, expected, expression);
        assert.equal(body.expression, expression);
    } else {
        assert.equal(typeof body.error, 'string');
        assert.ok(body.error.length > 0);
    }
    results.push({ type: 'REST', expression, status, response: body });
}

function connect(context = '/TimeService') {
    return new Promise((resolve, reject) => {
        const socket = new WebSocket('ws://127.0.0.1:8079' + context + '/websocket/chat');
        const messages = [];
        socket.addEventListener('message', event => messages.push(event.data));
        socket.addEventListener('error', reject, { once: true });
        socket.addEventListener('open', () => resolve({ socket, messages }), { once: true });
    });
}

async function waitFor(client, predicate) {
    const until = Date.now() + 7000;
    while (Date.now() < until) {
        const index = client.messages.findIndex(predicate);
        if (index !== -1) return client.messages.splice(index, 1)[0];
        await new Promise(resolve => setTimeout(resolve, 20));
    }
    throw new Error('WebSocket response timeout: ' + JSON.stringify(client.messages));
}

let first;
let second;
let example;
try {
    for (const [expression, expected] of [
        ['2+4*7', 30], ['20/5*2', 8], ['10-3-2', 5], ['-2+4*-3', -14],
        ['0.1+0.2', 0.3], ['7/2', 3.5], [' 2 + 4 * 7 ', 30], ['1--2', 3], ['0', 0]
    ]) await rest(expression, expected);
    for (const expression of [null, '', '2+', '2**3', '(2+4)*7', 'abc', '2 4', '1/0',
        '0/0', '1.2.3', '1,5+2', '9'.repeat(501)]) await rest(expression, null, 400);

    const time = await (await fetch(base + '/api/time')).json();
    assert.match(time.time, /^\d{2}:\d{2}:\d{2}$/);
    results.push({ type: 'REST time', response: time });
    for (const path of ['/', '/websocket/chat.xhtml']) {
        const page = await fetch(base + path);
        assert.equal(page.status, 200);
        assert.match(await page.text(), /Лабораторн/);
    }

    first = await connect();
    second = await connect();
    for (const [command, expected] of [
        ['2+4*7', text => JSON.parse(text).result === 30],
        ['calc 7/2', text => JSON.parse(text).result === 3.5],
        ['1/0', text => typeof JSON.parse(text).error === 'string'],
        ['time', text => /^Current time: \d{2}:\d{2}:\d{2}$/.test(text)],
        ['dol', text => text === '2.86'], ['eu', text => text === '3.26'],
        ['rate', text => text === '0.0'], ['Привет', text => /^Guest\d+: Привет$/.test(text)]
    ]) {
        first.messages.length = 0;
        second.messages.length = 0;
        first.socket.send(command);
        const predicate = text => { try { return expected(text); } catch { return false; } };
        const reply = await waitFor(first, predicate);
        assert.equal(await waitFor(second, text => text === reply), reply);
        results.push({ type: 'WebSocket broadcast to two clients', command, response: reply });
    }
    second.socket.close();
    assert.match(await waitFor(first, text => /has disconnected/.test(text)), /Guest/);
    first.socket.send('2*9');
    await waitFor(first, text => { try { return JSON.parse(text).result === 18; } catch { return false; } });

    const examplePage = await fetch('http://127.0.0.1:8079/examples/websocket/chat.xhtml');
    assert.equal(examplePage.status, 200);
    assert.match(await examplePage.text(), /Лабораторн/);
    example = await connect('/examples');
    example.socket.send('2+4*7');
    const exampleReply = await waitFor(example, text => {
        try { return JSON.parse(text).result === 30; } catch { return false; }
    });
    results.push({ type: 'WebSocket examples path from assignment', response: exampleReply });

    await mkdir('test-results', { recursive: true });
    await writeFile('test-results/integration.json', JSON.stringify({
        checkedAt: new Date().toISOString(), server: base, passed: true, results
    }, null, 2));
    console.log('PASS: REST calculations and errors, time, both pages, WebSocket and two-client broadcast.');
    console.log('Results: test-results/integration.json');
} finally {
    first?.socket.close();
    second?.socket.close();
    example?.socket.close();
}
