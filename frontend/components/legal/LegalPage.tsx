import type { ReactNode } from "react";
import { LEGAL_DRAFT, LEGAL_UPDATED } from "@/lib/legal";
export default function LegalPage({ title, children }: { title: string; children: ReactNode }) {
  return (
    <main className="legal">
      <h1>{title}</h1>
      <p className="legal-meta">Last updated {LEGAL_UPDATED}</p>
      {LEGAL_DRAFT ? (
        <p className="legal-draft" role="note">
          This text is a draft and has not yet been reviewed by an attorney. It must be reviewed before launch.
        </p>
      ) : null}
      {children}
    </main>
  );
}
