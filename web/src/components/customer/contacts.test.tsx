import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { ContactChips } from "@/components/customer/contacts";

vi.mock("@/lib/queries", () => ({
  usePayees: () => ({
    data: [
      {
        id: "1",
        nickname: "Ben from football",
        accountNumber: "CL210585",
        holderName: "Ben C.",
        currency: "EUR",
        canReceive: true,
      },
      {
        id: "2",
        nickname: "Frozen Fiona",
        accountNumber: "CL330000",
        holderName: "Fiona F.",
        currency: "EUR",
        canReceive: false,
      },
      {
        id: "3",
        nickname: "Uncle Sam",
        accountNumber: "CL440000",
        holderName: "Sam U.",
        currency: "USD",
        canReceive: true,
      },
    ],
  }),
  useRecentRecipients: () => ({
    data: [
      {
        accountNumber: "CL550000",
        holderName: "Chloe M.",
        currency: "EUR",
        canReceive: true,
        lastPaidAt: "",
      },
    ],
  }),
}));

describe("ContactChips", () => {
  it("offers only people who can receive money in the sending currency", () => {
    render(<ContactChips currency="EUR" onPick={() => {}} />);

    expect(screen.getByRole("button", { name: "Ben from football" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Chloe M." })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Frozen Fiona" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Uncle Sam" })).not.toBeInTheDocument();
  });

  it("fills in the account number of the person picked", async () => {
    const onPick = vi.fn();
    render(<ContactChips currency="EUR" onPick={onPick} />);

    await userEvent.click(screen.getByRole("button", { name: "Chloe M." }));

    expect(onPick).toHaveBeenCalledWith("CL550000");
  });

  it("shows nothing when there is no one to suggest", () => {
    const { container } = render(<ContactChips currency="GBP" onPick={() => {}} />);
    expect(container).toBeEmptyDOMElement();
  });
});
