import { renderHook } from "@testing-library/react";
import { useIdempotencyKey } from "@/lib/use-idempotency-key";

describe("useIdempotencyKey", () => {
  it("reuses the key when the same payment is retried", () => {
    const { result } = renderHook(() => useIdempotencyKey());
    const first = result.current.keyFor({ to: "CL1", amount: "10.00" });
    expect(result.current.keyFor({ to: "CL1", amount: "10.00" })).toBe(first);
  });

  it("uses a new key when the details change or after a payment succeeds", () => {
    const { result } = renderHook(() => useIdempotencyKey());
    const first = result.current.keyFor({ to: "CL1", amount: "10.00" });
    const changed = result.current.keyFor({ to: "CL1", amount: "11.00" });
    expect(changed).not.toBe(first);

    result.current.reset();
    expect(result.current.keyFor({ to: "CL1", amount: "11.00" })).not.toBe(changed);
  });
});
