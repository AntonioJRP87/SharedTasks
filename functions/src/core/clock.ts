/** The system clock. Expiries, blocks and deadlines are measured with it, never with the device's (spec 006). */
export interface Clock {
  now(): Date;
}

export const systemClock: Clock = {
  now: () => new Date(),
};
