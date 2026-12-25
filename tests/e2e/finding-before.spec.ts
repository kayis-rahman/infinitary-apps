import { execFileSync } from "node:child_process";
import { expect, type Page, test } from "@playwright/test";
import { openDatabase } from "../../src/core/storage/db";
import type { TaskView } from "../../src/shared/tasks";
import { scratchDir } from "../helpers/scratchDirs";
import { type GitHubStub, seedGitHubSignIn, seedRepo, startGitHubStub } from "./githubStub";
import { type LaunchedApp, launchApp } from "./launch";
import { resizeWindow } from "./layout";
import { REVIEWED_TIER_PROMPT_MARKER, SPAWN_PROMPT_MARKER } from "./mockProvider";
import { regionShot, windowShot } from "./pictures";
import { seedHostedOrigins, seedProject } from "./projectSeed";
import { promptInput } from "./prompt";
import {
  MOCK_REVIEW_ASK_CARD_TITLE,
  MOCK_REVIEWED_CHANGE,
  reviewedTier,
} from "./scenarios/reviewedTier";
import { shownCard, shownEntry } from "./stack";

const BUILDER_TITLE = `meterlab ${REVIEWED_TIER_PROMPT_MARKER}`;

let launched: LaunchedApp;
let github: GitHubStub;
test.beforeEach(async () => {
  const userDataDir = scratchDir("infinitary-review-advice-");
  const { repoDir } = seedRepo(userDataDir);
  github = await startGitHubStub();
  github.servePull({ number: 58, ...MOCK_REVIEWED_CHANGE });
  github.headOf((branch) =>
    execFileSync("git", ["-C", repoDir, "rev-parse", `refs/heads/${branch}`], {
      encoding: "utf8",
    }).trim(),
  );
  seedGitHubSignIn(userDataDir);
  const db = openDatabase(userDataDir);
  seedProject(db, {
    id: "repo-meterlab",
    path: repoDir,
    name: "meterlab",
    setupKind: "clone",
    origin: "https://github.com/o/meterlab.git",
    runsOn: null,
    delivery: "direct-pr",
  });
  seedHostedOrigins(db, userDataDir);
  db.close();
  launched = await launchApp({
    withMockProvider: true,
    scenarios: [reviewedTier],
    userDataDir,
    env: github.env,
  });
});
test.afterEach(async () => {
  await launched?.close();
  await github?.close();
});

const evidence = (name: string): string => test.info().outputPath("evidence", name);

const board = async (page: Page): Promise<TaskView[]> =>
  (await page.evaluate(() => window.infinitary.tasks.board())).tasks;

/** The reviewer's finding card on the stack, with the builder and the review it belongs to. */
async function findingCardUp(): Promise<{ builderId: string; reviewId: string }> {
  const { page, app } = launched;
  await resizeWindow(app, page, { width: 1200, height: 900 });
  const input = promptInput(page);
  await input.click();
  await input.fill(`${SPAWN_PROMPT_MARKER} ${BUILDER_TITLE}`);
  await input.press("Enter");
  await expect(shownCard(page, MOCK_REVIEW_ASK_CARD_TITLE)).toBeVisible({ timeout: 90_000 });
  const tasks = await board(page);
  const builder = tasks.find((task) => task.title === BUILDER_TITLE);
  const review = tasks.find((task) => task.reviewOf === builder?.id);
  if (!builder || !review) throw new Error("no reviewed task on the board");
  return { builderId: builder.id, reviewId: review.id };
}

test("The finding card as it stood", async () => {
  test.setTimeout(240_000);
  await findingCardUp();
  const { page } = launched;
  await regionShot(shownEntry(page), evidence("before-finding-card.png"));
  await windowShot(page, evidence("before-finding-window.png"));
});
