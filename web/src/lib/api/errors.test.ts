import { toApiError } from "@/lib/api/errors";

describe("toApiError", () => {
  it("reads the API's problem details", () => {
    const error = toApiError(422, {
      code: "VALIDATION_FAILED",
      detail: "Some fields are invalid.",
      errors: [{ field: "amount", message: "must be positive" }, "junk"],
    });
    expect(error).toMatchObject({
      status: 422,
      code: "VALIDATION_FAILED",
      message: "Some fields are invalid.",
    });
    expect(error.fieldMessage("amount")).toBe("must be positive");
    expect(error.fieldMessage("email")).toBeUndefined();
  });

  it("gives a friendly message when the body is empty or not JSON", () => {
    expect(toApiError(401, null).message).toMatch(/sign in again/);
    expect(toApiError(502, "<html>Bad gateway</html>")).toMatchObject({ code: "INTERNAL_ERROR" });
  });
});
