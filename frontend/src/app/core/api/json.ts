/** Helpers for JSON bodies whose shape is not known yet. */
export function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

/** The text at [key], or null when there is none: the body of a failed request can be anything. */
export function stringField(body: unknown, key: string): string | null {
  const value = isObject(body) ? body[key] : null;
  return typeof value === 'string' ? value : null;
}
