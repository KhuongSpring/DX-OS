// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import test from 'node:test';
import assert from 'node:assert/strict';
import { rmSync } from 'node:fs';
import { Client, StreamableHTTPClientTransport } from '@modelcontextprotocol/client';
import { agentClient, serviceClient } from '../dist/clients.js';
import { authoringTools, runTool } from '../dist/tools/authoring.js';
import { guide, issuer, stack } from './stack.mjs';

test('only an administrator through the web app or the agent client gets in', async t => {
  const { me, app, exchanges } = await stack(t);
  for (const [options, status] of [[{ audience: 'dxos-api' }, 401], [{ from: 'https://other.invalid' }, 401],
    [{ expiry: 0 }, 401], [{ client: 'dxos-cli' }, 403], [{ roles: ['STAFF'] }, 403]])
    assert.equal((await me(options)).statusCode, status, JSON.stringify(options));
  assert.equal((await app.inject({ url: '/authoring-api/v1/me' })).statusCode, 401);
  assert.equal(exchanges.length, 0);
});

test('every call to the core goes with a token exchanged for it, and never with the token of the caller', async t => {
  const { me, exchanges, calls } = await stack(t);
  for (const client of ['dxos-agent', 'dxos-web']) assert.equal((await me({ client })).statusCode, 200);
  assert.equal(exchanges.length, 2);
  const [first] = exchanges;
  assert.equal(first.host, 'identity.invalid');
  assert.equal(first.form.grant_type, 'urn:ietf:params:oauth:grant-type:token-exchange');
  assert.equal(first.form.audience, undefined);
  assert.equal(first.form.client_secret, 'synthetic-secret');
  assert.notEqual(calls[0].headers.authorization, `Bearer ${first.form.subject_token}`);
});

test('a token the core would not limit to authoring is not used', async t => {
  for (const exchanged of [{ client: 'dxos-agent' }, { subject: 'someone-else' }, { audience: 'dxos-authoring' }]) {
    const { me, calls } = await stack(t, { exchanged });
    assert.equal((await me()).statusCode, 502, JSON.stringify(exchanged));
    assert.equal(calls.length, 0);
  }
});

test('without a usable client secret the service stays up and calls nothing', async t => {
  const refused = await stack(t, { refuse: [401, { error: 'unauthorized_client' }] });
  assert.equal((await refused.me()).json().errorCode, 'ERR_NOT_CONFIGURED');
  const missing = await stack(t);
  rmSync(missing.secretFile);
  assert.equal((await missing.me()).statusCode, 503);
  assert.deepEqual((await missing.app.inject({ url: '/authoring-api/v1/features' })).json(), { enabled: true, ready: false,
    agent: { url: 'https://dxos.invalid/mcp', clientId: 'dxos-agent', callbackPort: 18792 } });
  assert.equal((await missing.app.inject({ url: '/health' })).statusCode, 200);
  assert.equal(missing.calls.length + refused.calls.length, 0);
});

test('a session the identity service has ended is refused', async t => {
  const { me, calls } = await stack(t, { refuse: [400, { error: 'invalid_request' }] });
  assert.equal((await me()).statusCode, 401);
  assert.equal(calls.length, 0);
});

test('a saved draft is marked by who saved it, and the arguments cannot say otherwise', async t => {
  const { as, calls } = await stack(t, { core: () => [200, { success: true, data: { id: 7 } }] });
  const tools = authoringTools(guide);
  const saved = await runTool(tools, 'save_draft', await as({ client: 'dxos-agent' }), { content: 'name: x' });
  assert.deepEqual(saved, { id: 7, reviewPath: '/console?draft=7' });
  await runTool(tools, 'save_draft', await as({ client: 'dxos-web' }), { content: 'name: x' });
  assert.deepEqual(calls.map(call => JSON.parse(call.body).source), ['agent', 'console']);
  const core = await as();
  for (const [tool, args] of [['save_draft', { content: 'name: x', source: 'console' }],
    ['read_model', { model: '../users' }], ['read_draft', { id: '1/apply' }], ['read_draft', {}],
    ['update_draft', { id: 1, content: 'name: x' }], ['list_drafts', { status: 'any' }]])
    await assert.rejects(runTool(tools, tool, core, args), { errorCode: 'ERR_ARGUMENTS' }, tool);
  await assert.rejects(runTool(tools, 'apply_draft', core, { id: 1 }), { errorCode: 'ERR_UNKNOWN_TOOL' });
  assert.equal(calls.length, 2);
});

test('the problems of a file come back as the core words them, and another refusal keeps its status', async t => {
  const problems = ['line 3, column 1: unknown key'];
  const { as, calls } = await stack(t, { core: request => request.url.endsWith('/models/plan')
    ? [400, { success: false, errorCode: 'ERR_MODEL_INVALID', message: 'The model file has problems', data: problems }]
    : [409, { success: false, errorCode: 'ERR_CONFLICT', message: 'Changed', data: { reason: 'DRAFT_CHANGED' } }] });
  const tools = authoringTools(guide);
  const core = await as();
  assert.deepEqual(await runTool(tools, 'check_model', core, { content: 'name: x' }), { valid: false, problems });
  assert.equal(calls[0].headers['content-type'], 'application/yaml');
  await assert.rejects(runTool(tools, 'update_draft', core, { id: 4, revision: 1, content: 'name: x' }),
    { status: 409, data: { reason: 'DRAFT_CHANGED' } });
  assert.equal(calls[1].url, '/api/v1/model-drafts/4');
});

test('the tools reach only what the core opens to the authoring client', async t => {
  const { as, calls } = await stack(t, { core: request => [200, { success: true,
    data: request.url.endsWith('/versions') ? [{ model: 'x', version: 2 }]
      : request.url.endsWith('/templates') ? [{ id: 'leave', content: 'file' }]
        : request.url.endsWith('/models') ? [{ model: 'x', version: 2, summary: { entities: [] } }] : { id: 1 } }] });
  const tools = authoringTools(guide);
  const core = await as();
  const args = { read_model: { model: 'x' }, read_template: { id: 'leave' }, read_draft: { id: 1 },
    check_model: { content: 'x' }, show_process: { content: 'x' }, save_draft: { content: 'x' },
    update_draft: { id: 1, revision: 1, content: 'x' }, run_scenario: { id: 1 } };
  for (const tool of tools) await runTool(tools, tool.name, core, args[tool.name] ?? {});
  const allowed = [/^GET \/api\/v1\/models$/, /^GET \/api\/v1\/models\/(schema|families|templates)$/,
    /^GET \/api\/v1\/models\/x\/versions(\/2)?$/, /^POST \/api\/v1\/models\/(plan|diagram)$/,
    /^(GET|POST) \/api\/v1\/model-drafts(\?)?$/, /^(GET|PUT) \/api\/v1\/model-drafts\/1$/,
    /^POST \/api\/v1\/model-drafts\/1\/scenario\/run$/];
  for (const call of calls) {
    const line = `${call.method} ${call.url}`;
    assert.ok(allowed.some(pattern => pattern.test(line)), line);
  }
  assert.equal((await runTool(tools, 'read_draft', core, { id: 1 })).reviewPath, '/console?draft=1');
  const headless = await runTool(authoringTools(guide, false), 'read_draft', core, { id: 1 });
  assert.deepEqual(headless, { id: 1, reviewCommand: 'dxos model draft show 1' });
  assert.deepEqual(await runTool(tools, 'list_templates', core, {}), [{ id: 'leave' }]);
  assert.deepEqual(await runTool(tools, 'list_models', core, {}), [{ model: 'x', version: 2 }]);
});

// The open MCP client against the listening service, in both protocol eras.
for (const mode of ['legacy', 'auto']) test(`an MCP client lists the tools and saves a draft of the agent (${mode})`, async t => {
  const { app, sign, calls } = await stack(t, { core: (request, body) => request.method === 'POST'
    ? [201, { success: true, data: { id: 7, ...JSON.parse(body) } }] : undefined });
  const address = await app.listen({ host: '127.0.0.1', port: 0 });
  const client = new Client({ name: 'test', version: '1' }, { versionNegotiation: { mode } });
  const transport = new StreamableHTTPClientTransport(new URL('/mcp', address),
    { requestInit: { headers: { authorization: `Bearer ${await sign()}` } } });
  await client.connect(transport);
  t.after(() => client.close());
  const { tools } = await client.listTools();
  assert.equal(tools.length, 13);
  assert.ok(tools.every(tool => !/apply|discard/.test(tool.name)));
  assert.deepEqual(tools.find(tool => tool.name === 'save_draft').inputSchema.required, ['content']);
  const saved = await client.callTool({ name: 'save_draft', arguments: { content: 'format: 1' } });
  const draft = JSON.parse(saved.content[0].text);
  assert.equal(draft.source, 'agent');
  assert.equal(draft.reviewUrl, 'https://dxos.invalid/console?draft=7');
  assert.equal(calls.length, 1);
  const refused = await client.callTool({ name: 'save_draft', arguments: { content: 'format: 1', source: 'console' } });
  assert.equal(refused.isError, true);
  assert.equal(calls.length, 1);
});

test('without a valid token the MCP server names where to sign in, and refuses other callers and origins', async t => {
  const { app, sign, exchanges } = await stack(t);
  const post = async (authorization, headers = {}) => app.inject({ method: 'POST', url: '/mcp',
    headers: { ...(authorization ? { authorization } : {}), ...headers },
    payload: { jsonrpc: '2.0', id: 1, method: 'tools/list' } });
  const anonymous = await post();
  assert.equal(anonymous.statusCode, 401);
  const metadata = 'https://dxos.invalid/.well-known/oauth-protected-resource/mcp';
  assert.ok(anonymous.headers['www-authenticate'].includes(`resource_metadata="${metadata}"`));
  assert.ok((await post('Bearer nonsense')).headers['www-authenticate'].includes('invalid_token'));
  assert.equal((await post(`Bearer ${await sign({ roles: ['STAFF'] })}`)).statusCode, 403);
  assert.equal((await post(`Bearer ${await sign()}`, { origin: 'https://other.invalid' })).statusCode, 403);
  assert.equal(exchanges.length, 0);
  const found = (await app.inject({ url: new URL(metadata).pathname })).json();
  assert.equal(found.resource, 'https://dxos.invalid/mcp');
  assert.deepEqual(found.authorization_servers, [issuer]);
  assert.deepEqual(found.scopes_supported, ['openid', 'offline_access']);
});

test('an agent whose session was ended is refused at once, even for what needs no core', async t => {
  const { app, sign, calls } = await stack(t, { refuse: [400, { error: 'invalid_request' }] });
  const response = await app.inject({ method: 'POST', url: '/mcp', headers: { authorization: `Bearer ${await sign()}` },
    payload: { jsonrpc: '2.0', id: 1, method: 'tools/list' } });
  assert.equal(response.statusCode, 401);
  assert.ok(response.headers['www-authenticate'].includes('error="invalid_token", resource_metadata='));
  assert.equal(calls.length, 0);
});

test('the clients of the identity service carry no more than they need', () => {
  const service = serviceClient('dxos-authoring', 'secret');
  const agent = agentClient('dxos-authoring', 18792, 7);
  for (const client of [service, agent]) {
    assert.equal(client.fullScopeAllowed, false);
    assert.equal(client.directAccessGrantsEnabled, false);
  }
  assert.equal(agent.publicClient, true);
  assert.equal(agent.consentRequired, true);
  assert.equal(agent.attributes['client.offline.session.idle.timeout'], '604800');
  assert.deepEqual(agent.redirectUris, [
    'http://localhost:18792/callback', 'http://localhost:18792/callback/*',
    'http://127.0.0.1:18792/callback', 'http://127.0.0.1:18792/callback/*',
  ]);
  assert.deepEqual(agent.protocolMappers.map(item => item.config['included.custom.audience']), ['dxos-authoring']);
});
