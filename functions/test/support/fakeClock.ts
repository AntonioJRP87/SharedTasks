import type { Clock } from "../../src/core/clock";

/** A clock the tests move by hand, so expiries and blocks never depend on real time (NFR-4). */
export class FakeClock implements Clock {
  constructor(private current: Date = new Date("2026-12-16T10:00:00Z")) {}

  now(): Date {
    return new Date(this.current.getTime());
  }

  advance(seconds: number): void {
    this.current = new Date(this.current.getTime() + seconds * 1000);
  }
}
