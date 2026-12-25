import { test } from "node:test";
import assert from "node:assert/strict";
import { readdirSync, readFileSync, statSync } from "node:fs";
import { join, resolve } from "node:path";
import { createLog } from "../src/core/log";

test("a log line has only the kind of operation, the result and the duration (NFR-3)", () => {
  const lines: object[] = [];
  const log = createLog((line) => lines.push(line));

  log({ kind: "link", result: "DONE", durationMs: 12 });

  assert.deepEqual(lines, [{ kind: "link", result: "DONE", durationMs: 12 }]);
});

test("anything else handed to the log is dropped, so a person or a code cannot slip in (NFR-3)", () => {
  const lines: Record<string, unknown>[] = [];
  const log = createLog((line) => lines.push(line as unknown as Record<string, unknown>));

  log({ kind: "link", result: "NOT_POSSIBLE", durationMs: 3, uid: "ana", code: "ABCD2345" } as never);

  assert.deepEqual(Object.keys(lines[0]).sort(), ["durationMs", "kind", "result"]);
});

function sourceFiles(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name);
    return statSync(path).isDirectory() ? sourceFiles(path) : path.endsWith(".ts") ? [path] : [];
  });
}

test("nothing in functions/src writes to the console or to the logger except core/log.ts (NFR-3)", () => {
  const src = resolve(__dirname, "../../src");
  const offenders = sourceFiles(src)
    .filter((file) => !file.endsWith(join("core", "log.ts")))
    .filter((file) => /\bconsole\s*\.|firebase-functions\/logger|\blogger\s*\./.test(readFileSync(file, "utf8")));
  assert.deepEqual(offenders, []);
});
