import { appendFileSync, mkdirSync, readFileSync, statSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { expect, test } from "@playwright/test";
import { fencedAnswer, GOOGLE_DATA_FENCE } from "@shared/outsideData";
import { SAVED_OUTSIDE_DATA_WORDS } from "@shared/savedOutsideData";
import { scratchDir } from "../helpers/scratchDirs";
import { type LaunchedApp, launchApp } from "./launch";
import { settingRow } from "./settings";
import { pressKey, runFromSearch } from "./windowKeys";

// Records what each press of Delete Google content answers and does, on a made-up first mate conversation.

let launched: LaunchedApp | undefined;
test.afterEach(async () => launched?.close());

// biome-ignore lint/correctness/noEmptyPattern: Playwright reads the fixtures from this pattern.
test("Delete Google content pressed twice, then after new words", async ({}, testInfo) => {
  const OUT = join(testInfo.outputDir, "evidence");
  test.setTimeout(3 * 60_000);
  const userDataDir = scratchDir("infinitary-delete-twice-");
  const file = join(userDataDir, "firstmate/sessions/2026-12-24T16-05-00-000Z_01a09ddd.jsonl");
  const line = (id: string, message: object) =>
    `${JSON.stringify({ type: "message", id, timestamp: new Date().toISOString(), message })}\n`;
  const turn = (id: string, words: string) =>
    line(`${id}-a`, {
      role: "assistant",
      content: [
        {
          type: "toolCall",
          id,
          name: "use_integration",
          arguments: { name: "Google", action: "read_message" },
        },
      ],
    }) +
    line(`${id}-r`, {
      role: "toolResult",
      toolCallId: id,
      content: [
        {
          type: "text",
          text: fencedAnswer(words, {
            label: GOOGLE_DATA_FENCE,
            value: "0123456789abcdef",
            at: Date.now() - 1000,
          }),
        },
      ],
    });
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, turn("call-1", "Lena's invoice 2214 is due by January 4."));
  const out = join(OUT, "presses.txt");
  mkdirSync(OUT, { recursive: true });
  writeFileSync(out, "");

  launched = await launchApp({ userDataDir, withMockProvider: true });
  const { app, page } = launched;
  await runFromSearch(app, page, "settings.integrations");
  const row = settingRow(page, "delete-outside-data");
  const press = async (when: string, shot: string) => {
    const was = { text: readFileSync(file, "utf8"), ino: statSync(file).ino };
    for (const name of [SAVED_OUTSIDE_DATA_WORDS.delete, SAVED_OUTSIDE_DATA_WORDS.confirm])
      await pressKey(row.getByRole("button", { name, exact: true }), "Enter");
    // The row offers Delete again only once this press has its answer.
    await expect(
      row.getByRole("button", { name: SAVED_OUTSIDE_DATA_WORDS.delete, exact: true }),
    ).toBeVisible({ timeout: 30_000 });
    const said = (await row.innerText()).match(
      /(Deleted from [^.]*\.|Nothing left to delete\.)/,
    )?.[0];
    const now = { text: readFileSync(file, "utf8"), ino: statSync(file).ino };
    appendFileSync(
      out,
      `${when}\n  the row answered: ${said}\n  the file was written again: ${now.ino === was.ino ? "no" : "yes"}\n  Google's words left: ${now.text.includes("Lena") ? "yes" : "no"}\n`,
    );
    await row.screenshot({ path: join(OUT, shot) });
  };
  await press("First press, with one Google answer saved", "press-1.png");
  await press("Second press, with nothing new", "press-2.png");
  appendFileSync(file, turn("call-2", "Lena moved the shoot to January 9."));
  await press("Third press, after another Google answer was saved", "press-3.png");
});
