// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { ApiError } from '../errors.js';
import type { Core } from '../core/client.js';

// An object argument holds texts by key, or any JSON value when it says so; keys is the pattern its keys follow.
export type Property = {
  type: 'string' | 'integer' | 'object'; description: string; enum?: string[]; pattern?: string; maxLength?: number;
  minimum?: number; keys?: string; anyValue?: boolean;
};
export type InputSchema = {
  type: 'object'; properties: Record<string, Property>; required: string[]; additionalProperties: false;
};
export type Tool = {
  name: string; description: string; input: InputSchema; readOnly: boolean;
  run(core: Core, args: Record<string, unknown>): Promise<unknown>;
};

export const input = (properties: Record<string, Property> = {}, required: string[] = []): InputSchema =>
  ({ type: 'object', properties, required, additionalProperties: false });

// The schema as clients read it: JSON Schema says how the keys and values of an object look in its own words.
export const jsonSchema = (schema: InputSchema) => ({ ...schema, properties: Object.fromEntries(
  Object.entries(schema.properties).map(([name, { keys, anyValue, ...rule }]) => [name, rule.type === 'object'
    ? { ...rule, propertyNames: { pattern: keys }, additionalProperties: anyValue ? {} : { type: 'string', maxLength: 500 } } : rule])) });

// Refuses arguments that the input schema of a tool does not allow, before anything reaches the core.
export function checkArguments(schema: InputSchema, args: unknown): Record<string, unknown> {
  const refuse = (problem: string): never => { throw new ApiError(400, 'ERR_ARGUMENTS', problem); };
  if (typeof args !== 'object' || args === null || Array.isArray(args)) return refuse('Arguments must be an object');
  const given = args as Record<string, unknown>;
  for (const name of schema.required) if (given[name] === undefined) refuse(`${name} is required`);
  for (const [name, value] of Object.entries(given)) {
    const rule = Object.hasOwn(schema.properties, name) ? schema.properties[name]! : refuse(`${name} is not an argument`);
    if (rule.type === 'integer') {
      if (!Number.isSafeInteger(value) || (value as number) < (rule.minimum ?? 0)) refuse(`${name} must be a whole number from ${rule.minimum ?? 0}`);
    } else if (rule.type === 'object') {
      if (typeof value !== 'object' || value === null || Array.isArray(value)) refuse(`${name} must be an object`);
      for (const [key, item] of Object.entries(value as object)) {
        if (rule.keys && !new RegExp(rule.keys).test(key)) refuse(`${name} has no ${key}`);
        if (!rule.anyValue && (typeof item !== 'string' || item.length > 500)) refuse(`${key} of ${name} must be a text of at most 500 characters`);
      }
    } else {
      if (typeof value !== 'string') refuse(`${name} must be text`);
      const text = value as string;
      if (rule.maxLength !== undefined && text.length > rule.maxLength) refuse(`${name} is too long`);
      if (rule.pattern && !new RegExp(rule.pattern).test(text)) refuse(`${name} is not a valid name`);
      if (rule.enum && !rule.enum.includes(text)) refuse(`${name} must be one of ${rule.enum.join(', ')}`);
    }
  }
  return given;
}

export async function runTool(tools: Tool[], name: string, core: Core, args: unknown): Promise<unknown> {
  const tool = tools.find(item => item.name === name);
  if (!tool) throw new ApiError(404, 'ERR_UNKNOWN_TOOL', 'There is no such tool');
  return tool.run(core, checkArguments(tool.input, args));
}
