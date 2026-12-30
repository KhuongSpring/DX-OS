// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { chmodSync, chownSync, existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { randomBytes } from 'node:crypto';
import { isAbsolute, join } from 'node:path';
import { AGENT_CLIENT, agentClient, prepareScope, recordsAudience, recordsClient, recordsMappers, recordsScope, serviceClient, webAudience } from './clients.js';

// Prepares, as root and before the service starts, the secrets of its two clients in the identity service, the
// descriptions of what is registered there and the mapper added to the web client. A secret that exists is kept.
const [command, directory] = process.argv.slice(2);
if (command !== 'prepare' || !directory || !isAbsolute(directory) || directory === '/') {
  console.error('usage: node dist/setup.js prepare <absolute directory>');
  process.exit(2);
}
const number = (name: string, fallback: number, highest: number) => {
  const value = Number(process.env[name] || fallback);
  if (!Number.isInteger(value) || value < 1 || value > highest) throw new Error(`${name} must be from 1 to ${highest}`);
  return value;
};
// Callback addresses of further agents, separated by spaces or commas. A wildcard would let any page take the sign-in.
const redirects = (name: string) => (process.env[name] ?? '').split(/[\s,]+/).filter(Boolean).map(value => {
  const url = URL.canParse(value) ? new URL(value) : null;
  const local = url?.protocol === 'http:' && ['localhost', '127.0.0.1'].includes(url.hostname);
  if (!url || !(url.protocol === 'https:' || local) || /[*#"\\]/.test(value) || url.username || url.password)
    throw new Error(`${name} takes https addresses or http addresses of this machine, without wildcard or fragment`);
  return value;
});
const clientId = process.env.AUTHORING_CLIENT_ID || 'dxos-authoring';
const recordsId = process.env.AGENT_RECORDS_CLIENT_ID || 'dxos-agent-records';
if (new Set([clientId, recordsId, AGENT_CLIENT]).size < 3)
  throw new Error(`AUTHORING_CLIENT_ID and AGENT_RECORDS_CLIENT_ID must differ from each other and from ${AGENT_CLIENT}`);
const callbackPort = number('AUTHORING_AGENT_CALLBACK_PORT', 18792, 65535);
const idleDays = number('AUTHORING_AGENT_IDLE_DAYS', 7, 365);
const agentRedirects = redirects('AUTHORING_AGENT_REDIRECT_URIS');

const owner = 1000;
const secrets = join(directory, 'private');
const sso = join(directory, 'sso');
for (const path of [secrets, sso]) mkdirSync(path, { recursive: true });
const secretOf = (name: string) => {
  const path = join(secrets, name);
  if (!existsSync(path)) writeFileSync(path, randomBytes(32).toString('base64url') + '\n', { flag: 'wx', mode: 0o600 });
  return path;
};
const secret = secretOf('client.secret');
const recordsSecret = secretOf('records.secret');
const files: Record<string, unknown> = {
  'service.json': serviceClient(clientId, readFileSync(secret, 'utf8').trim()),
  'agent.json': agentClient(clientId, callbackPort, idleDays, agentRedirects),
  'web-audience.json': webAudience(clientId),
  'records.json': recordsClient(recordsId, readFileSync(recordsSecret, 'utf8').trim()),
  'records-scope.json': recordsScope(),
  'prepare-scope.json': prepareScope(),
  'records-audience.json': recordsAudience(recordsId),
  ...Object.fromEntries(recordsMappers().map(item => [`records-mapper-${item.name}.json`, item])),
};
for (const [name, content] of Object.entries(files))
  writeFileSync(join(sso, name), JSON.stringify(content), { mode: 0o600 });
for (const path of [secrets, sso]) { chownSync(path, owner, owner); chmodSync(path, 0o700); }
for (const path of [secret, recordsSecret, ...Object.keys(files).map(name => join(sso, name))]) {
  chownSync(path, owner, owner);
  chmodSync(path, 0o600);
}
console.log('The client secrets and the client descriptions of model authoring are in place.');
