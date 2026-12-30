import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { SignInFlow } from "@/components/auth/sign-in-flow";

const assign = vi.fn();

beforeEach(() => {
  vi.stubGlobal("fetch", vi.fn());
  Object.defineProperty(window, "location", { value: { ...window.location, assign }, writable: true });
  assign.mockReset();
});

afterEach(() => vi.unstubAllGlobals());

function respond(status: number, body: unknown) {
  vi.mocked(fetch).mockResolvedValueOnce(Response.json(body, { status }));
}

async function enterPassword(email = "ana@example.com", password = "a-long-password") {
  await userEvent.type(screen.getByLabelText(/email/i), email);
  await userEvent.type(screen.getByLabelText("Password"), password);
}

describe("SignInFlow", () => {
  it("keeps the button disabled until both fields are filled", async () => {
    render(<SignInFlow portal="customer" />);
    const button = screen.getByRole("button", { name: "Sign in" });
    expect(button).toBeDisabled();
    await enterPassword();
    expect(button).toBeEnabled();
  });

  it("signs a customer in and opens the page the server sends back", async () => {
    respond(200, { step: "AUTHENTICATED", home: "/dashboard" });
    render(<SignInFlow portal="customer" />);

    await enterPassword("  ana@example.com ");
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));

    expect(fetch).toHaveBeenCalledWith(
      "/api/session/login",
      expect.objectContaining({
        body: JSON.stringify({ email: "ana@example.com", password: "a-long-password" }),
      }),
    );
    expect(assign).toHaveBeenCalledWith("/dashboard");
  });

  it("asks for a code when two-factor is on, then finishes the sign-in", async () => {
    respond(200, { step: "TWO_FACTOR_REQUIRED", expiresAt: new Date(Date.now() + 300_000).toISOString() });
    render(<SignInFlow portal="customer" next="/accounts/1" />);

    await enterPassword();
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));

    const codeField = await screen.findByLabelText("6-digit code");
    const verify = screen.getByRole("button", { name: "Verify and sign in" });
    await userEvent.type(codeField, "12a345");
    expect(verify).toBeDisabled();
    await userEvent.type(codeField, "6");

    respond(200, { step: "AUTHENTICATED", home: "/dashboard" });
    await userEvent.click(verify);

    expect(fetch).toHaveBeenLastCalledWith(
      "/api/session/two-factor",
      expect.objectContaining({ body: JSON.stringify({ code: "123456" }) }),
    );
    expect(assign).toHaveBeenCalledWith("/accounts/1");
  });

  it("uses the staff endpoint and shows the setup step on a first staff sign-in", async () => {
    respond(200, {
      step: "TWO_FACTOR_SETUP_REQUIRED",
      expiresAt: new Date(Date.now() + 300_000).toISOString(),
      secret: "JBSWY3DPEHPK3PXP",
      otpauthUri: "otpauth://totp/CoreLedger:riley@example.com?secret=JBSWY3DPEHPK3PXP&issuer=CoreLedger",
    });
    render(<SignInFlow portal="staff" />);

    await enterPassword("riley@example.com");
    await userEvent.click(screen.getByRole("button", { name: "Continue" }));

    expect(fetch).toHaveBeenCalledWith("/api/session/staff-login", expect.anything());
    expect(await screen.findByText("Set up two-factor sign-in")).toBeInTheDocument();
    expect(screen.getByRole("img", { name: "QR code for your authenticator app" })).toBeInTheDocument();
    expect(screen.getByText("JBSW Y3DP EHPK 3PXP")).toBeInTheDocument();
  });

  it("goes back to the password step when the code step has expired", async () => {
    respond(200, { step: "TWO_FACTOR_REQUIRED", expiresAt: new Date().toISOString() });
    render(<SignInFlow portal="customer" />);
    await enterPassword();
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));

    await userEvent.type(await screen.findByLabelText("6-digit code"), "123456");
    respond(401, { code: "TWO_FACTOR_CHALLENGE_EXPIRED", detail: "This sign-in has expired." });
    await userEvent.click(screen.getByRole("button", { name: "Verify and sign in" }));

    expect(await screen.findByText("This sign-in has expired.")).toBeInTheDocument();
    expect(screen.getByLabelText("Password")).toHaveValue("");
  });

  it("shows the API's message when the password is wrong", async () => {
    respond(401, { code: "INVALID_CREDENTIALS", detail: "Email or password is incorrect." });
    render(<SignInFlow portal="customer" />);
    await enterPassword();
    await userEvent.click(screen.getByRole("button", { name: "Sign in" }));

    expect(await screen.findByText("Email or password is incorrect.")).toBeInTheDocument();
    expect(assign).not.toHaveBeenCalled();
  });
});
