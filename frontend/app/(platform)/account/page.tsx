"use client";
import { useEffect, useState, type FormEvent, type ReactNode } from "react";
import { useRouter } from "next/navigation";
import {
  ApiError,
  cancelEmailChange,
  changePassword,
  disableTwoFactor,
  enableTwoFactor,
  errorMessage,
  getAccount,
  requestEmailChange,
  startTwoFactor,
  updateProfile,
  type Account,
} from "@/lib/api";
import { Alert, Button, Field, Loading, PageHeader, StatusBadge } from "@/components/ui";

/** Shared submit handling for each settings card: busy state, error and success message. */
function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState<string | null>(null);
  async function run(fn: () => Promise<string | void>) {
    setBusy(true);
    setError(null);
    setDone(null);
    try {
      const msg = await fn();
      if (msg) setDone(msg);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return { busy, error, done, run };
}

function Section({ title, text, children }: { title: string; text?: ReactNode; children: ReactNode }) {
  return (
    <section className="panel account-section" aria-label={title}>
      <div>
        <h2 className="panel-title">{title}</h2>
        {text ? <p className="panel-text">{text}</p> : null}
      </div>
      {children}
    </section>
  );
}

function Profile({ account, onChange }: { account: Account; onChange: (a: Account) => void }) {
  const [name, setName] = useState(account.fullName);
  const [phone, setPhone] = useState(account.phone ?? "");
  const a = useAction();
  return (
    <Section title="Your details" text="How we greet you and where we can call or WhatsApp you.">
      <form
        className="form-stack"
        onSubmit={(e: FormEvent) => {
          e.preventDefault();
          a.run(async () => {
            onChange(await updateProfile(name, phone));
            return "Your details are saved.";
          });
        }}
      >
        <div className="field-row">
          <Field id="acc-name" label="Full name" value={name} maxLength={120} required autoComplete="name" onChange={(e) => setName(e.target.value)} />
          <Field id="acc-phone" label="Cellphone" value={phone} type="tel" inputMode="tel" autoComplete="tel" placeholder="072 123 4567" onChange={(e) => setPhone(e.target.value)} />
        </div>
        {a.error ? <Alert kind="error">{a.error}</Alert> : null}
        {a.done ? <Alert kind="success">{a.done}</Alert> : null}
        <div className="panel-actions">
          <Button type="submit" disabled={a.busy}>{a.busy ? "Saving…" : "Save details"}</Button>
        </div>
      </form>
    </Section>
  );
}

function Email({ account, onChange }: { account: Account; onChange: (a: Account) => void }) {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const a = useAction();
  return (
    <Section
      title="Email address"
      text={<>You sign in with <strong>{account.email}</strong>. We also send receipts and support replies here.</>}
    >
      {account.pendingEmail ? (
        <Alert kind="info">
          We sent a link to <strong>{account.pendingEmail}</strong>. Open it to finish the change. Until then, keep
          using your current email.{" "}
          <button
            type="button"
            className="link-button"
            disabled={a.busy}
            onClick={() => a.run(async () => onChange(await cancelEmailChange()))}
          >
            Cancel the change
          </button>
        </Alert>
      ) : null}
      <form
        className="form-stack"
        onSubmit={(e: FormEvent) => {
          e.preventDefault();
          a.run(async () => {
            const next = await requestEmailChange(email, password);
            onChange(next);
            setEmail("");
            setPassword("");
            return `Check ${next.pendingEmail} for a confirmation link.`;
          });
        }}
      >
        <div className="field-row">
          <Field id="acc-email" label="New email address" type="email" value={email} required autoComplete="email" onChange={(e) => setEmail(e.target.value)} />
          <Field id="acc-email-pw" label="Current password" type="password" value={password} required autoComplete="current-password" onChange={(e) => setPassword(e.target.value)} />
        </div>
        {a.error ? <Alert kind="error">{a.error}</Alert> : null}
        {a.done ? <Alert kind="success">{a.done}</Alert> : null}
        <div className="panel-actions">
          <Button type="submit" disabled={a.busy || !email || !password}>{a.busy ? "Sending…" : "Change email"}</Button>
        </div>
      </form>
    </Section>
  );
}

function Password() {
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [repeat, setRepeat] = useState("");
  const a = useAction();
  const mismatch = repeat.length > 0 && next !== repeat;
  return (
    <Section title="Password" text="Changing it signs you out on every other phone and computer.">
      <form
        className="form-stack"
        onSubmit={(e: FormEvent) => {
          e.preventDefault();
          if (mismatch) return;
          a.run(async () => {
            const msg = await changePassword(current, next);
            setCurrent("");
            setNext("");
            setRepeat("");
            return msg;
          });
        }}
      >
        <Field id="acc-pw-current" label="Current password" type="password" value={current} required autoComplete="current-password" onChange={(e) => setCurrent(e.target.value)} />
        <div className="field-row">
          <Field id="acc-pw-new" label="New password" type="password" value={next} required minLength={10} autoComplete="new-password" help="At least 10 characters." onChange={(e) => setNext(e.target.value)} />
          <Field id="acc-pw-repeat" label="Type it again" type="password" value={repeat} required autoComplete="new-password" error={mismatch ? "The two passwords are not the same." : undefined} onChange={(e) => setRepeat(e.target.value)} />
        </div>
        {a.error ? <Alert kind="error">{a.error}</Alert> : null}
        {a.done ? <Alert kind="success">{a.done}</Alert> : null}
        <div className="panel-actions">
          <Button type="submit" disabled={a.busy || !current || next.length < 10 || next !== repeat}>
            {a.busy ? "Changing…" : "Change password"}
          </Button>
        </div>
      </form>
    </Section>
  );
}

function TwoFactor({ account, onChange }: { account: Account; onChange: (a: Account) => void }) {
  const [password, setPassword] = useState("");
  const [code, setCode] = useState("");
  const [setup, setSetup] = useState<{ secret: string; otpauthUri: string } | null>(null);
  const [turningOff, setTurningOff] = useState(false);
  const a = useAction();

  const status = (
    <StatusBadge tone={account.twoFactorEnabled ? "ok" : "neutral"}>{account.twoFactorEnabled ? "On" : "Off"}</StatusBadge>
  );

  if (account.twoFactorEnabled) {
    return (
      <Section
        title="Two-step sign-in"
        text={<>{status} When you log in, we also ask for the 6-digit code from your authenticator app.</>}
      >
        {account.twoFactorRequired ? (
          <p className="panel-meta">Brightway team accounts always use two-step sign-in.</p>
        ) : turningOff ? (
          <form
            className="form-stack"
            onSubmit={(e: FormEvent) => {
              e.preventDefault();
              a.run(async () => {
                onChange(await disableTwoFactor(password, code));
                setTurningOff(false);
                setPassword("");
                setCode("");
                return "Two-step sign-in is off.";
              });
            }}
          >
            <div className="field-row">
              <Field id="tf-off-pw" label="Current password" type="password" value={password} required autoComplete="current-password" onChange={(e) => setPassword(e.target.value)} />
              <Field id="tf-off-code" label="Code from the app" value={code} required inputMode="numeric" autoComplete="one-time-code" maxLength={6} pattern="\d{6}" onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))} />
            </div>
            {a.error ? <Alert kind="error">{a.error}</Alert> : null}
            <div className="panel-actions">
              <Button type="submit" disabled={a.busy || !password || code.length !== 6}>Turn off</Button>
              <Button type="button" variant="secondary" onClick={() => setTurningOff(false)}>Keep it on</Button>
            </div>
          </form>
        ) : (
          <>
            {a.done ? <Alert kind="success">{a.done}</Alert> : null}
            <div className="panel-actions">
              <Button type="button" variant="secondary" onClick={() => setTurningOff(true)}>Turn off two-step sign-in</Button>
            </div>
          </>
        )}
      </Section>
    );
  }

  return (
    <Section
      title="Two-step sign-in"
      text={<>{status} Recommended. Even if someone learns your password, they also need your phone to get in.</>}
    >
      {a.done ? <Alert kind="success">{a.done}</Alert> : null}
      {!setup ? (
        <form
          className="form-stack"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            a.run(async () => {
              setSetup(await startTwoFactor(password));
              setPassword("");
            });
          }}
        >
          <Field id="tf-pw" label="Current password" type="password" value={password} required autoComplete="current-password" onChange={(e) => setPassword(e.target.value)} />
          {a.error ? <Alert kind="error">{a.error}</Alert> : null}
          <div className="panel-actions">
            <Button type="submit" disabled={a.busy || !password}>{a.busy ? "Starting…" : "Set up two-step sign-in"}</Button>
          </div>
        </form>
      ) : (
        <form
          className="form-stack"
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            a.run(async () => {
              onChange(await enableTwoFactor(code));
              setSetup(null);
              setCode("");
              return "Two-step sign-in is on. Next time you log in, have your phone ready.";
            });
          }}
        >
          <ol className="account-steps">
            <li>Install an authenticator app on your phone, such as Google Authenticator or Microsoft Authenticator.</li>
            <li>
              In the app, add an account and choose <strong>Enter a setup key</strong>. Type this key:
              <code className="account-key">{setup.secret.replace(/(.{4})/g, "$1 ").trim()}</code>
              On this phone? <a href={setup.otpauthUri}>Open it in the app</a> instead.
            </li>
            <li>Type the 6-digit code the app shows.</li>
          </ol>
          <Field id="tf-code" label="6-digit code" value={code} required inputMode="numeric" autoComplete="one-time-code" maxLength={6} pattern="\d{6}" onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))} />
          {a.error ? <Alert kind="error">{a.error}</Alert> : null}
          <div className="panel-actions">
            <Button type="submit" disabled={a.busy || code.length !== 6}>{a.busy ? "Checking…" : "Turn on"}</Button>
            <Button type="button" variant="secondary" onClick={() => setSetup(null)}>Cancel</Button>
          </div>
        </form>
      )}
    </Section>
  );
}

export default function AccountPage() {
  const router = useRouter();
  const [account, setAccount] = useState<Account | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    getAccount()
      .then(setAccount)
      .catch((e: unknown) => {
        if (e instanceof ApiError && e.status === 401) router.push("/login");
        else setError(errorMessage(e));
      });
  }, [router]);

  if (error) {
    return (
      <div className="app-page app-page-narrow">
        <Alert kind="error">{error}</Alert>
      </div>
    );
  }
  if (!account) return <Loading label="Loading your account…" />;

  return (
    <div className="app-page app-page-narrow">
      <PageHeader eyebrow="Account" title="My account" subtitle="Your details, sign-in email, password and security." />
      <div className="account-stack">
        <Profile account={account} onChange={setAccount} />
        <Email account={account} onChange={setAccount} />
        <Password />
        <TwoFactor account={account} onChange={setAccount} />
      </div>
    </div>
  );
}
