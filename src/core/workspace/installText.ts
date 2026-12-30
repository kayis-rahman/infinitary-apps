import { type Said, said } from "@shared/i18n/said";
import { cutText } from "@shared/textCut";
import { NODE_MODULES_LEADS_OUT } from "./linkOut";
import type { DependencyInstall } from "./workspaceService";

/**
 * The timeline line for a dependency install: a commission's (WI-7), or a moved task's where it
 * runs now, as a fact the record words in the reader's language.
 */
export function installSaid(install: Exclude<DependencyInstall, { outcome: "skipped" }>): Said {
  const seconds = `${Math.max(1, Math.round(install.ms / 1000))}s`;
  switch (install.outcome) {
    case "offline":
      return said("recordNoteCrewDependenciesInstalled", { seconds });
    case "online":
      return said("recordNoteCrewDependenciesFetched", { seconds });
    case "failed":
      if (install.error === NODE_MODULES_LEADS_OUT)
        return said("recordNoteCrewDependenciesLeadOut");
      return said("recordNoteCrewDependenciesFailed", { error: install.error });
  }
}

/** The last meaningful line of a failed install, for a timeline-sized reason. */
export function installError(caught: unknown): string {
  const failure = caught as { stderr?: string; message?: string; killed?: boolean };
  // i18n-exempt: a failure reason in the tool's own words, in the place pnpm's own error lines fill
  if (failure.killed) return "timed out";
  const lines = `${failure.stderr ?? ""}\n${failure.message ?? ""}`
    .split("\n")
    .map((line) => line.trim())
    .filter(Boolean);
  // i18n-exempt: a failure reason in the tool's own words, in the place pnpm's own error lines fill
  const reason = lines.find((line) => /ERR_|error/i.test(line)) ?? lines.at(-1) ?? "unknown error";
  return reason.length > 200 ? `${cutText(reason, 200)}...` : reason;
}
