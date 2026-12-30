import createClient from "openapi-fetch";
import { NETWORK_ERROR, toApiError } from "./errors";
import type { paths } from "./schema";

/**
 * Typed API client for the browser. Requests go to this app's own /api/v1 routes, which add the
 * session token on the server, so the token never reaches browser JavaScript.
 */
export const api = createClient<paths>({ baseUrl: "", credentials: "same-origin" });

type Result<T> = { data?: T; error?: unknown; response: Response };

/** Waits for an openapi-fetch call and returns its data, or throws an ApiError. */
export async function unwrap<T>(request: Promise<Result<T>>): Promise<T> {
  let result: Result<T>;
  try {
    result = await request;
  } catch {
    throw NETWORK_ERROR;
  }
  if (!result.response.ok) {
    throw toApiError(result.response.status, result.error);
  }
  return result.data as T;
}

/** A fresh idempotency key for one money-moving attempt. */
export function newIdempotencyKey(): string {
  return crypto.randomUUID();
}
