import { logger } from "firebase-functions";

/** The only things that may be logged: no person, no code, no household (NFR-3). */
export interface LogLine {
  kind: string;
  result: string;
  durationMs: number;
}

export type LogSink = (line: LogLine) => void;

/** Builds the log function. It copies only the allowed fields, so anything extra is dropped even if passed by mistake. */
export function createLog(sink: LogSink): (line: LogLine) => void {
  return ({ kind, result, durationMs }) => sink({ kind, result, durationMs });
}

/** The one place of the project that writes to the logger (a test enforces it). */
export const log = createLog((line) => logger.info("pair-operation", line));
