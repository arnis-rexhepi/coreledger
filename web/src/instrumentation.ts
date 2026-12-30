/** Runs once when the server starts, before it handles any request. */
export async function register() {
  if (process.env.NEXT_RUNTIME === "nodejs") {
    const { assertSafeForProduction } = await import("@/lib/server/production-check");
    try {
      assertSafeForProduction();
    } catch (error) {
      // Next.js only logs a failed startup hook and keeps serving, so stop the process ourselves.
      console.error(error instanceof Error ? error.message : error);
      process.exit(1);
    }
  }
}
