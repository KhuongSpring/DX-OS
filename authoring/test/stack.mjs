// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// An identity service and a core that only record what reaches them, with the service in front of them.
import { createServer as httpServer } from 'node:http';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { decodeJwt, generateKeyPair, exportJWK, SignJWT } from 'jose';
import { identityVerifier } from '../dist/auth/identity.js';
import { TokenExchange } from '../dist/auth/exchange.js';
import { CoreClient } from '../dist/core/client.js';
import { createServer } from '../dist/server.js';

export const issuer = 'https://identity.invalid/realms/dxos';
export const guide = fileURLToPath(new URL('../../docs/02_build/MODEL.md', import.meta.url));

export async function listen(t, handler) {
  const server = httpServer(async (request, response) => {
    const chunks = [];
    for await (const chunk of request) chunks.push(chunk);
    const [status, body] = handler(request, Buffer.concat(chunks).toString('utf8'));
    const answer = await body;
    response.writeHead(status, { 'Content-Type': 'application/json' });
    response.end(JSON.stringify(answer));
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  t.after(() => new Promise(resolve => { server.closeAllConnections(); server.close(resolve); }));
  return new URL(`http://127.0.0.1:${server.address().port}`);
}

export async function stack(t, { exchanged = {}, refuse, core, chat, callsPerMinute = 100 } = {}) {
  const { privateKey, publicKey } = await generateKeyPair('RS256');
  const jwk = { ...await exportJWK(publicKey), kid: 'key', alg: 'RS256' };
  const sign = ({ subject = 'person', audience = ['dxos-authoring', 'dxos-agent-records'], client = 'dxos-agent', roles = ['ADMIN'],
    from = issuer, expiry = '2m', scope = 'openid dxos-agent-records dxos-agent-prepare' } = {}) => new SignJWT({ azp: client, scope, realm_access: { roles } })
    .setProtectedHeader({ alg: 'RS256', kid: 'key' }).setSubject(subject).setIssuer(from).setAudience(audience)
    .setIssuedAt().setExpirationTime(expiry).sign(privateKey);
  const exchanges = [], calls = [];
  const identity = await listen(t, (request, body) => {
    if (request.method === 'GET') return [200, { keys: [jwk] }];
    exchanges.push({ host: request.headers.host, form: Object.fromEntries(new URLSearchParams(body)) });
    if (refuse) return refuse;
    return [200, sign({ audience: 'dxos-api', client: exchanges.at(-1).form.client_id,
      subject: decodeJwt(exchanges.at(-1).form.subject_token).sub, ...exchanged })
      .then(access_token => ({ access_token }))];
  });
  const coreUrl = await listen(t, (request, body) => {
    calls.push({ method: request.method, url: request.url, headers: request.headers, body });
    return core?.(request, body) ?? [200, { success: true, data: [] }];
  });
  const directory = mkdtempSync(join(tmpdir(), 'authoring-'));
  t.after(() => rmSync(directory, { recursive: true, force: true }));
  const secretFile = join(directory, 'client.secret');
  writeFileSync(secretFile, 'synthetic-secret\n');
  const jwksUrl = new URL('/certs', identity);
  const verify = identityVerifier({ issuer, jwksUrl, audience: 'dxos-authoring', consoleClient: 'dxos-web',
    agentClient: 'dxos-agent' });
  const exchange = new TokenExchange({ issuer, jwksUrl, clientId: 'dxos-authoring', coreAudience: 'dxos-api',
    tokenUrl: new URL('/token', identity), secretFile });
  const client = new CoreClient(coreUrl, exchange);
  const recordsExchange = new TokenExchange({ issuer, jwksUrl, clientId: 'dxos-agent-records', coreAudience: 'dxos-api',
    tokenUrl: new URL('/token', identity), secretFile });
  const records = { exchange: recordsExchange, core: new CoreClient(coreUrl, recordsExchange) };
  const app = await createServer({ verify, exchange, core: client, records, callsPerMinute, issuer, guideFile: guide, chat,
    publicUrl: new URL('https://dxos.invalid'), agent: { clientId: 'dxos-agent', callbackPort: 18792 } });
  t.after(() => app.close());
  const as = async options => client.as(await verify(`Bearer ${await sign(options)}`));
  const me = async options => app.inject({ url: '/authoring-api/v1/me',
    headers: { authorization: `Bearer ${await sign(options)}` } });
  const agent = async options => records.core.as(await verify(`Bearer ${await sign(options)}`, true));
  return { app, sign, verify, exchanges, calls, secretFile, as, agent, me };
}
