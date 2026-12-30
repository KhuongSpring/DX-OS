// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0

// The clients of the identity service that this service adds. The client of model authoring and the one agents sign in
// with carry only the ADMIN realm role, which the synchronization maps to them. The client that reads records carries
// the model roles and the units of the person, and no realm role.
const managed = { 'dxos.authoring.managed': 'true' };

const mapper = (name: string, type: string, config: Record<string, string>) =>
  ({ name, protocol: 'openid-connect', protocolMapper: type, consentRequired: false, config });

const audience = (name: string, value: string) => mapper(name, 'oidc-audience-mapper',
  { 'included.custom.audience': value, 'id.token.claim': 'false', 'access.token.claim': 'true' });

const client = (clientId: string, name: string) => ({ clientId, name, protocol: 'openid-connect', enabled: true,
  bearerOnly: false, fullScopeAllowed: false, implicitFlowEnabled: false, directAccessGrantsEnabled: false,
  serviceAccountsEnabled: false });

// The confidential client of the service: it only exchanges a token for one meant for the core.
export const serviceClient = (clientId: string, secret: string) => ({
  ...client(clientId, 'DX-OS model authoring'),
  publicClient: false, standardFlowEnabled: false, secret,
  attributes: { ...managed, 'standard.token.exchange.enabled': 'true' },
  defaultClientScopes: ['basic', 'acr', 'profile', 'email', 'roles'], optionalClientScopes: [],
  protocolMappers: [audience('dxos-api-audience', 'dxos-api')],
});

// The confidential client that reads records for the agent of a person. Every role is in its scope, so the roles of a
// model applied later need no change here; without the scope "roles" and without a realm role mapped to it, its token
// names no realm role, and so is no administrator.
export const recordsClient = (clientId: string, secret: string) => ({
  ...client(clientId, 'DX-OS records for agents'),
  fullScopeAllowed: true, publicClient: false, standardFlowEnabled: false, secret,
  attributes: { ...managed, 'standard.token.exchange.enabled': 'true' },
  defaultClientScopes: ['basic', 'acr', 'profile'], optionalClientScopes: [],
});

export const recordsMappers = () => [
  audience('dxos-api-audience', 'dxos-api'),
  mapper('groups', 'oidc-group-membership-mapper', { 'full.path': 'false', 'claim.name': 'groups',
    'access.token.claim': 'true', 'id.token.claim': 'false', 'userinfo.token.claim': 'false' }),
  mapper('model-roles', 'oidc-usermodel-client-role-mapper', { 'claim.name': 'resource_access.${client_id}.roles',
    'jsonType.label': 'String', multivalued: 'true', 'access.token.claim': 'true', 'id.token.claim': 'false',
    'userinfo.token.claim': 'false' }),
];

// What a person agrees to before their agent reads records. It is a scope of its own, so an agent that was connected
// without it has to ask them again.
export const RECORDS_SCOPE = 'dxos-agent-records';
export const recordsScope = () => ({ name: RECORDS_SCOPE, protocol: 'openid-connect',
  attributes: { ...managed, 'include.in.token.scope': 'true', 'display.on.consent.screen': 'true',
    'consent.screen.text': 'Read the records you can see, of the types opened to agents. It cannot change or approve them.' } });

// What a person agrees to before their agent prepares work for them, apart from reading for the same reason. The token
// carries its name, which the tools that prepare ask for.
export const PREPARE_SCOPE = 'dxos-agent-prepare';
export const prepareScope = () => ({ name: PREPARE_SCOPE, protocol: 'openid-connect',
  attributes: { ...managed, 'include.in.token.scope': 'true', 'display.on.consent.screen': 'true',
    'consent.screen.text': 'Prepare new records, changes and steps for you. Nothing changes until you submit it yourself.' } });
export const recordsAudience = (records: string) => audience('dxos-agent-records-audience', records);

// The web app calls model authoring too, so its token also names the service. This mapper is added to its client.
export const webAudience = (service: string) => audience('dxos-authoring-audience', service);

// The public client an agent signs in with, through the browser of the person and back to a port of their machine
// (an agent may add an identifier of its own after /callback/), or to one of the further addresses the operator names
// for agents that cannot use that port. The person confirms the connection, because any program of the machine can
// start this sign-in. Its token is meant for this service only, and its session ends after the given days without use.
export const AGENT_CLIENT = 'dxos-agent';
export const agentClient = (service: string, callbackPort: number, idleDays: number, redirectUris: string[] = []) => ({
  ...client(AGENT_CLIENT, 'DX-OS agent'),
  publicClient: true, standardFlowEnabled: true, consentRequired: true,
  redirectUris: [
    ...['localhost', '127.0.0.1'].flatMap(host => [`http://${host}:${callbackPort}/callback`, `http://${host}:${callbackPort}/callback/*`]),
    ...redirectUris,
  ],
  webOrigins: [],
  attributes: { ...managed, 'pkce.code.challenge.method': 'S256',
    'display.on.consent.screen': 'true',
    'consent.screen.text': 'For administrators: read the models and save drafts of them. It cannot apply a draft.',
    'client.offline.session.idle.timeout': String(idleDays * 86400) },
  defaultClientScopes: ['basic', 'acr', 'profile', 'email', 'roles', 'offline_access', RECORDS_SCOPE, PREPARE_SCOPE], optionalClientScopes: [],
  protocolMappers: [audience('dxos-authoring-audience', service)],
});
