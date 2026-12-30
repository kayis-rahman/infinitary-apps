import { writeFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it, vi } from "vitest";
import { scratchDir } from "../../../tests/helpers/scratchDirs";
import { service } from "../../../tests/helpers/workspaceServices";
import { git, releaseTaskRemote, taskRemoteName } from "./git";
import { bindCloneRemote } from "./taskClone";

/**
 * The captain's goal: "A plain git fetch in a task brings only the main or
 * working branch and the task's own branch". A task's remote fetching every
 * branch downloaded a project's whole history, again for each new task, and a
 * fetch stopped on the way left its partial pack behind.
 */

// Integration budget (docs/test-cohorts.md): real git, some eighty git processes a test.
vi.setConfig({ testTimeout: 15_000 });

vi.mock("../utilityQos", async (importOriginal) =>
  (await import("../../../tests/helpers/unclampedQos")).unclampedQos(importOriginal),
);

const ME = ["-c", "user.name=Crew", "-c", "user.email=crew@example.test"];

async function commit(dir: string, message: string): Promise<string> {
  writeFileSync(join(dir, `${message}.txt`), message);
  await git(dir, ["add", "-A"]);
  await git(dir, [...ME, "commit", "--quiet", "-m", message]);
  return git(dir, ["rev-parse", "HEAD"]);
}

/** A project where it lives, holding `main`, a working branch `release` and two other branches. */
async function host() {
  const root = scratchDir("infinitary-task-fetch-");
  const [address, seed] = [join(root, "host.git"), join(root, "seed")];
  await git(root, ["init", "--quiet", "--bare", "--initial-branch=main", address]);
  await git(root, ["clone", "--quiet", address, seed]);
  await commit(seed, "first");
  await git(seed, ["push", "--quiet", "origin", "HEAD:main"]);
  for (const branch of ["release", "other", "maintenance"])
    await git(seed, ["push", "--quiet", "origin", `HEAD:${branch}`]);
  return { address, seed };
}

/** A project's folder cloned from its host, as a service that keeps it, working into `release`. */
async function project(options: Parameters<typeof service>[0] = {}) {
  const { address, seed } = await host();
  const { workspace, paths } = await service({ workingBranch: () => "release", ...options });
  const repo = join(scratchDir("infinitary-task-fetch-home-"), "project");
  await git(seed, ["clone", "--quiet", address, repo]);
  // Background maintenance after a fetch removes its lock while a task's clone copies the objects.
  await git(repo, ["config", "maintenance.auto", "false"]);
  return { address, seed, repo, workspace, paths };
}

const tracked = async (dir: string, remote: string) =>
  (await git(dir, ["for-each-ref", "--format=%(refname)", `refs/remotes/${remote}/`]))
    .split("\n")
    .filter(Boolean)
    .map((ref) => ref.slice(`refs/remotes/${remote}/`.length))
    .filter((name) => name !== "HEAD");

/** A task remote as the app wrote it before it named branches: every branch. */
async function bindWide(repo: string, branch: string, address: string) {
  const name = taskRemoteName(branch);
  await git(repo, ["remote", "add", name, address]);
  await git(repo, ["config", `branch.${branch}.remote`, name]);
}

describe("a plain git fetch in a task", () => {
  it.each([
    ["a worktree", false],
    ["a clone of its own", true],
  ])(
    "brings the default branch, the working branch and the task's own, in %s",
    async (_, ownClone) => {
      const { address, seed, repo, workspace } = await project({ ownClone: () => ownClone });
      const { cwd, branch } = await workspace.createTaskWorktree(
        "aabbccdd",
        repo,
        undefined,
        { origin: address },
        "inf/mine",
      );
      const remote = taskRemoteName(branch);
      // Before the task pushes, its branch is nowhere to fetch, and the fetch still ends well.
      await git(cwd, ["fetch", "--quiet"], { cloneOwnSettings: true });
      expect(await tracked(cwd, remote)).toEqual(["main", "release"]);

      await git(seed, ["push", "--quiet", "origin", "HEAD:inf/mine"]);
      await git(cwd, ["fetch", "--quiet"], { cloneOwnSettings: true });
      expect(await tracked(cwd, remote)).toEqual(["inf/mine", "main", "release"]);
      expect(await git(cwd, ["rev-parse", "--abbrev-ref", "@{upstream}"])).toBe(
        `${remote}/inf/mine`,
      );
    },
  );

  it("keeps the working branch when the task's clone is bound again", async () => {
    const { address, repo, workspace } = await project({ ownClone: () => true });
    const { cwd, branch } = await workspace.createTaskWorktree("aabbccdd", repo, undefined, {
      origin: address,
    });
    await bindCloneRemote(cwd, { origin: address }, branch);
    await git(cwd, ["fetch", "--quiet"], { cloneOwnSettings: true });
    expect(await tracked(cwd, taskRemoteName(branch))).toEqual(["main", "release"]);
  });

  it("is narrowed for a task started before, at the project's next start, leaving a person's lines", async () => {
    const { address, repo, workspace } = await project();
    await git(repo, ["branch", "inf/earlier"]);
    await bindWide(repo, "inf/earlier", address);
    await git(repo, ["remote", "add", "mine", address]);
    await git(repo, ["remote", "add", "infinitary-own", address]);
    const personal = "+refs/heads/other:refs/remotes/infinitary-own/other";
    await git(repo, ["config", "remote.infinitary-own.fetch", personal]);

    await workspace.createTaskWorktree("aabbccdd", repo, undefined, { origin: address });

    await git(repo, ["fetch", "--quiet", taskRemoteName("inf/earlier")]);
    expect(await tracked(repo, taskRemoteName("inf/earlier"))).toEqual(["main", "release"]);
    expect(await git(repo, ["config", "--get-all", "remote.infinitary-own.fetch"])).toBe(personal);
    for (const name of ["origin", "mine"])
      expect(await git(repo, ["config", "--get-all", `remote.${name}.fetch`])).toBe(
        `+refs/heads/*:refs/remotes/${name}/*`,
      );
  });

  it("leaves no tracking ref of a task's remote once it is released, however it was fetched", async () => {
    const { address, repo, workspace } = await project();
    const { cwd, branch } = await workspace.createTaskWorktree("aabbccdd", repo, undefined, {
      origin: address,
    });
    const remote = taskRemoteName(branch);
    await git(cwd, ["fetch", "--quiet"]);
    await git(cwd, ["fetch", "--quiet", remote, `+refs/heads/other:refs/remotes/${remote}/other`]);
    expect(await tracked(repo, remote)).toEqual(["main", "other", "release"]);

    await releaseTaskRemote(repo, branch);

    expect(await git(repo, ["for-each-ref", `refs/remotes/${remote}/`])).toBe("");
  });
});
