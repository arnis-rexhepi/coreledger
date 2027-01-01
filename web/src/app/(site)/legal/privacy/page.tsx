import type { Metadata } from "next";
import { PageIntro, Prose } from "@/components/site/page-intro";

export const metadata: Metadata = { title: "Privacy" };

/** What data the demo keeps, and why. Written for a demonstration system, not a real bank. */
export default function PrivacyPage() {
  return (
    <div className="mx-auto max-w-3xl px-6 py-16 lg:py-24">
      <PageIntro title="Privacy" />
      <div className="mt-10">
        <Prose>
          <p>
            CoreLedger is a demonstration of banking software. It holds no real money, and you should not
            enter real personal or financial details. This page explains what it stores and why.
          </p>
          <h2>What we store</h2>
          <ul>
            <li>
              <strong>Your account:</strong> the name, email address and password you sign up with. The
              password is stored only as a salted hash.
            </li>
            <li>
              <strong>Simulated money:</strong> accounts, balances, payments and statements you create.
            </li>
            <li>
              <strong>Security records:</strong> sign-ins and other actions, with the browser and IP address
              they came from, kept in the audit log so that suspicious activity can be found.
            </li>
          </ul>
          <h2>Cookies</h2>
          <p>
            We use only the cookies the site needs to work: your session (kept away from page scripts), a
            short-lived cookie during a two-factor sign-in, and your colour theme. There are no advertising or
            tracking cookies and no third-party analytics.
          </p>
          <h2>Who sees it</h2>
          <p>
            Bank staff can see customer profiles and payments, as they would at a real bank. The shared demo
            operator account, which any visitor can use, sees people who signed up themselves only in masked
            form and never their IP addresses. Nothing is sold or shared with anyone else.
          </p>
          <h2>How long we keep it</h2>
          <p>
            The public demo data is reset regularly. Accounts you create may be removed at any time. Ask us to
            delete your account sooner and we will.
          </p>
        </Prose>
      </div>
    </div>
  );
}
