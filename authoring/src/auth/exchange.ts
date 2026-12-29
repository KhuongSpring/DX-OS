// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { readFileSync } from 'node:fs';
import { createRemoteJWKSet, jwtVerify } from 'jose';
import { ApiError } from '../errors.js';
import { postForm } from './post.js';
import type { Caller } from './identity.js';

export type ExchangeConfig = {
  issuer: string; jwksUrl: URL; tokenUrl: URL; clientId: string; secretFile: string; coreAudience: string;
};

const TOKEN_TYPE = 'urn:ietf:params:oauth:token-type:access_token';

// Trades the token of a caller for one that the core accepts (RFC 8693). The result is used for one call and not kept,
// so a session that was ended stops working at the next call. The audience of the result comes from the mappers of the
// service client; Keycloak takes only a client id as the audience parameter.
export class TokenExchange {
  private readonly jwks;
  constructor(private readonly config: ExchangeConfig) {
    this.jwks = createRemoteJWKSet(config.jwksUrl, { timeoutDuration: 5000 });
  }

  // False until the secret of the service client is in place.
  ready(): boolean {
    return this.secret() !== undefined;
  }

  private secret(): string | undefined {
    try { return readFileSync(this.config.secretFile, 'utf8').trim() || undefined; }
    catch { return undefined; }
  }

  async coreToken(caller: Caller): Promise<string> {
    const secret = this.secret();
    if (!secret) throw new ApiError(503, 'ERR_NOT_CONFIGURED', 'The service has no client secret yet');
    const response = await postForm(this.config.tokenUrl, new URL(this.config.issuer), {
      grant_type: 'urn:ietf:params:oauth:grant-type:token-exchange',
      client_id: this.config.clientId, client_secret: secret,
      subject_token: caller.token, subject_token_type: TOKEN_TYPE, requested_token_type: TOKEN_TYPE,
    });
    let data: { access_token?: unknown; error?: unknown };
    try { data = JSON.parse(response.body) as typeof data; }
    catch { throw new ApiError(502, 'ERR_IDENTITY_RESPONSE', 'The identity service returned an invalid answer'); }
    if (response.status !== 200) {
      if (data.error === 'invalid_client' || data.error === 'unauthorized_client')
        throw new ApiError(503, 'ERR_NOT_CONFIGURED', 'The identity service does not accept a client of this service');
      if (response.status >= 500) throw new ApiError(503, 'ERR_IDENTITY_UNAVAILABLE', 'The identity service is unavailable');
      throw new ApiError(401, 'ERR_UNAUTHORIZED', 'The session is invalid or expired');
    }
    if (typeof data.access_token !== 'string')
      throw new ApiError(502, 'ERR_IDENTITY_RESPONSE', 'The identity service returned an invalid answer');
    try {
      const { payload } = await jwtVerify(data.access_token, this.jwks,
        { issuer: this.config.issuer, audience: this.config.coreAudience, algorithms: ['RS256'] });
      // The core limits what this client may call by azp, so a token without it must not be used.
      if (payload.sub !== caller.subject || payload.azp !== this.config.clientId) throw new Error('Unexpected token');
    } catch {
      throw new ApiError(502, 'ERR_IDENTITY_RESPONSE', 'The identity service returned an unexpected token');
    }
    return data.access_token;
  }
}
