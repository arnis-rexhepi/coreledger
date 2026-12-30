/** A field-level validation message from the API. */
export type FieldError = { field: string; message: string };

/**
 * An error response from the API (RFC 9457 problem details) in a shape the UI can use:
 * a stable `code` to branch on, a human `detail`, and per-field messages for forms.
 */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: FieldError[];

  constructor(status: number, code: string, message: string, fieldErrors: FieldError[] = []) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }

  /** The message for one form field, if the API rejected it. */
  fieldMessage(field: string): string | undefined {
    return this.fieldErrors.find((error) => error.field === field)?.message;
  }
}

const FALLBACK_MESSAGES: Record<number, string> = {
  401: "Your session has ended. Please sign in again.",
  403: "You don't have access to this.",
  404: "We couldn't find what you were looking for.",
  429: "Too many requests. Please wait a moment and try again.",
};

/** Builds an ApiError from a response status and its (possibly empty or non-JSON) body. */
export function toApiError(status: number, body: unknown): ApiError {
  const problem = (typeof body === "object" && body !== null ? body : {}) as Record<string, unknown>;
  const code = typeof problem.code === "string" ? problem.code : status >= 500 ? "INTERNAL_ERROR" : "UNKNOWN";
  const detail =
    typeof problem.detail === "string" && problem.detail.length > 0
      ? problem.detail
      : (FALLBACK_MESSAGES[status] ?? "Something went wrong on our side. Please try again.");
  const fieldErrors = Array.isArray(problem.errors)
    ? problem.errors.filter(
        (item): item is FieldError =>
          typeof item === "object" && item !== null && "field" in item && "message" in item,
      )
    : [];
  return new ApiError(status, code, detail, fieldErrors);
}

/** Used when the request never got an answer (offline, server down). */
export const NETWORK_ERROR = new ApiError(
  0,
  "NETWORK",
  "We couldn't reach CoreLedger. Check your connection and try again.",
);
