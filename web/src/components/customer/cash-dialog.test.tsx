import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { CashDialog } from "@/components/customer/cash-dialog";
import type { Account } from "@/lib/api/types";

const post = vi.fn();
let cardEnabled = true;

vi.mock("@/lib/queries", () => ({
  useTopUpOptions: () => ({
    data: { enabled: cardEnabled, testMode: true, minAmount: "1.00", maxAmount: "1000.00" },
  }),
}));

vi.mock("@/lib/api/client", () => ({
  api: { POST: (...args: unknown[]) => post(...args) },
  unwrap: async (promise: Promise<unknown>) => promise,
}));

const account = {
  id: "acc-1",
  name: "Main account",
  currency: "EUR",
  balance: { amount: "100.00", currency: "EUR" },
} as Account;

function openDialog() {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <CashDialog kind="deposit" account={account} trigger={<button>Open</button>} />
    </QueryClientProvider>,
  );
  return userEvent.click(screen.getByRole("button", { name: "Open" }));
}

describe("CashDialog for adding money", () => {
  beforeEach(() => {
    post.mockReset();
    cardEnabled = true;
  });

  it("offers the test card first and explains which card to use", async () => {
    await openDialog();

    expect(screen.getByRole("radio", { name: "Test card" })).toHaveAttribute("aria-checked", "true");
    expect(screen.getByText("4242 4242 4242 4242")).toBeInTheDocument();
    expect(screen.queryByLabelText(/Reference/)).not.toBeInTheDocument();
  });

  it("refuses amounts above the card limit before asking the bank", async () => {
    await openDialog();
    await userEvent.type(screen.getByPlaceholderText("0.00"), "1500");
    await userEvent.click(screen.getByRole("button", { name: /Continue to payment/ }));

    expect(screen.getByText(/A card top-up can be between/)).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it("starts a top-up for the chosen amount", async () => {
    post.mockReturnValue(new Promise(() => {}));
    await openDialog();
    await userEvent.type(screen.getByPlaceholderText("0.00"), "50");
    await userEvent.click(screen.getByRole("button", { name: /Continue to payment/ }));

    expect(post).toHaveBeenCalledWith("/api/v1/top-ups", { body: { accountId: "acc-1", amount: "50.00" } });
  });

  it("only offers simulated cash when card top-ups are off", async () => {
    cardEnabled = false;
    await openDialog();

    expect(screen.queryByRole("radio", { name: "Test card" })).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Add money" })).toBeInTheDocument();
  });
});
