import { git, narrowFetches } from "./git";
import type { WorkspaceServiceOptions } from "./workspaceService";

/**
 * Narrows the task remotes of `repo` an earlier start left fetching every
 * branch, and answers the branches the remote of `taskId` fetches for work to
 * go into: the one it starts from and the project's working branch.
 */
export async function narrowTaskFetches(
  repo: string,
  taskId: string,
  from: string | undefined,
  options: Pick<WorkspaceServiceOptions, "workingBranch">,
): Promise<string[]> {
  await narrowFetches(repo, async (branch) => {
    const owner = await git(repo, ["config", "--get", `branch.${branch}.infinitaryTask`]).catch(
      () => "",
    );
    return [options.workingBranch?.(repo, owner || undefined)].flatMap(
      (name) => name?.trim() || [],
    );
  });
  return [from, options.workingBranch?.(repo, taskId)].flatMap((name) => name?.trim() || []);
}
