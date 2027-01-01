// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { fileURLToPath } from "node:url";
import type { Plugin } from "vite";
import { defineConfig } from "vitest/config";
import react from "@vitejs/plugin-react";

// monaco-yaml imports Monaco files by their path inside the package; Monaco now exposes them
// without the esm/vs prefix, so the old paths are pointed at the files.
const monaco = fileURLToPath(new URL("./node_modules/monaco-editor/esm/vs/", import.meta.url));

// Monaco registers language services for CSS, HTML, JSON and TypeScript, with their workers and the reference data they carry;
// the model editor edits YAML only, so those four registrations are left out of the bundle.
const skippedLanguageServices = "\0monaco-language-service-skipped";
const withoutLanguageServices = {
  name: "monaco-without-language-services",
  enforce: "pre" as const,
  resolveId(source: string, importer?: string) {
    if (importer && /monaco-editor\/esm\/vs\/(index|editor\/editor\.main)\.js$/.test(importer) && /languages\/features\/(css|html|json|typescript)\/register\.js$/.test(source)) {
      return skippedLanguageServices;
    }
    return null;
  },
  load(id: string) {
    return id === skippedLanguageServices ? "export {};" : null;
  },
};

// Monaco carries its own copy of DOMPurify, which an override in package.json does not reach. The build takes the
// installed package, so the version that ships is the one in the lockfile, and it fails when the import is not found.
function withInstalledDompurify(): Plugin {
  let replaced = false;
  return {
    name: "monaco-with-installed-dompurify",
    enforce: "pre",
    apply: "build",
    resolveId(source, importer) {
      if (source === "./dompurify/dompurify.js" && importer?.endsWith("/vs/base/browser/domSanitize.js")) {
        replaced = true;
        return this.resolve("dompurify", importer, { skipSelf: true });
      }
      return null;
    },
    buildEnd(error) {
      if (!error && !replaced) this.error("Monaco's DOMPurify import was not found, so its own copy would ship.");
    },
  };
}

export default defineConfig({
  plugins: [withoutLanguageServices, withInstalledDompurify(), react()],
  resolve: {
    alias: [{ find: /^monaco-editor\/esm\/vs\//, replacement: monaco }],
  },
  server: {
    port: 5173,
  },
  test: {
    include: ["src/**/*.test.ts"],
    setupFiles: ["./src/test/setup.ts"],
    server: { deps: { inline: [/@mui/, /react-admin/, /ra-/] } },
    coverage: {
      include: ["src/**/*.{ts,tsx}"],
      exclude: ["src/**/*.test.ts", "src/test/**", "src/**/*.d.ts"],
      reporter: ["text-summary", "json-summary"],
    },
  },
});
