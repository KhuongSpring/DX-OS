// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { modelTitles, type ModelMeta } from "../admin/types";

// The record types the agent of this person reads, by model, and whether it prepares work on them. The lines of a record are left out: they follow it.
export function readableByAgent(models: ModelMeta[]): { model: string; title: string; types: { label: string; prepares: boolean }[] }[] {
  const titleOf = modelTitles(models);
  return models
    .map((model) => ({
      model: model.name,
      title: titleOf(model.name),
      types: model.entities.filter((entity) => entity.canRead && (entity.agents === "read" || entity.agents === "prepare") && !entity.ownerVia).map((entity) => ({ label: entity.label, prepares: entity.agents === "prepare" && (entity.canWrite || entity.canHandle) })),
    }))
    .filter((model) => model.types.length > 0);
}

// Keycloak refuses to sign an agent in over plain http, except on the machine it runs on.
export function needsHttps(url: string): boolean {
  const { protocol, hostname } = new URL(url);
  return protocol === "http:" && !["localhost", "127.0.0.1", "[::1]"].includes(hostname);
}
