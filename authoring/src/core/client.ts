// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { ApiError } from '../errors.js';
import type { Caller } from '../auth/identity.js';
import type { TokenExchange } from '../auth/exchange.js';

export type Body = { yaml: string } | { json: unknown };

// The core as one caller sees it: every call goes with a token exchanged for that call.
export type Core = {
  caller: Caller;
  call<T>(method: 'GET' | 'POST' | 'PUT' | 'DELETE', path: string, body?: Body): Promise<T>;
};

const LIMIT = 4 * 1048576;

export async function readAnswer(response: Response): Promise<string> {
  const reader = response.body?.getReader();
  if (!reader) return '';
  const parts: Uint8Array[] = []; let bytes = 0;
  for (;;) {
    const next = await reader.read();
    if (next.done) break;
    bytes += next.value.byteLength;
    if (bytes > LIMIT) { await reader.cancel(); throw new Error('Answer too large'); }
    parts.push(next.value);
  }
  return Buffer.concat(parts).toString('utf8');
}

export class CoreClient {
  constructor(private readonly baseUrl: URL, private readonly exchange: TokenExchange) {}

  as(caller: Caller): Core {
    return { caller, call: <T>(method: 'GET' | 'POST' | 'PUT' | 'DELETE', path: string, body?: Body) =>
      this.call<T>(caller, method, path, body) };
  }

  private async call<T>(caller: Caller, method: string, path: string, body?: Body): Promise<T> {
    const headers: Record<string, string> = { Authorization: `Bearer ${await this.exchange.coreToken(caller)}` };
    let content: string | undefined;
    if (body && 'yaml' in body) { headers['Content-Type'] = 'application/yaml'; content = body.yaml; }
    else if (body) { headers['Content-Type'] = 'application/json'; content = JSON.stringify(body.json); }
    const url = new URL(`${this.baseUrl.pathname.replace(/\/$/, '')}/api/v1${path}`, this.baseUrl.origin);
    let response: Response;
    try {
      response = await fetch(url, { method, headers, redirect: 'error', signal: AbortSignal.timeout(30000),
        ...(content === undefined ? {} : { body: content }) });
    } catch {
      throw new ApiError(503, 'ERR_CORE_UNAVAILABLE', method === 'GET' ? 'The core is unavailable'
        : 'The core did not answer; read what is saved before trying again');
    }
    let answer: { success?: boolean; data?: unknown; errorCode?: unknown; message?: unknown };
    try { answer = JSON.parse(await readAnswer(response)) as typeof answer; }
    catch { throw new ApiError(502, 'ERR_CORE_RESPONSE', 'The core returned an invalid answer'); }
    if (response.ok && answer.success === true) return answer.data as T;
    // A refusal of the request is passed on as the core worded it; anything else is not.
    if (response.status >= 400 && response.status < 500) {
      throw new ApiError(response.status,
        typeof answer.errorCode === 'string' ? answer.errorCode : 'ERR_CORE_RESPONSE',
        typeof answer.message === 'string' ? answer.message : 'The core refused this request', answer.data);
    }
    throw new ApiError(502, 'ERR_CORE_RESPONSE', 'The core could not complete the request');
  }
}
