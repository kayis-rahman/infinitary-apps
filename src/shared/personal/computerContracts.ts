/**
 * Physical-system observations, not task limits or available scheduling capacity.
 * A panel sees installed memory, the one memory-used figure, Mac pressure, known disks and graphics use.
 * It does not see the raw counts, so it cannot compute its own RAM used.
 * Unknown never means zero usage. A missing figure is unknown, never zero.
 * Ages come from the home's receiver, not a computer's wall clock.
 * Live readings stay in memory and are not history.
 */
export type PanelComputerResourceReading =
  | {
      status: "fresh";
      ageMs: number;
      /** Bytes of installed memory counted as used. Absent means unknown, never zero. */
      memoryUsedBytes?: number;
      /** The localized startup disk name and working-copy disk names with their byte counts. A missing list or disk means unknown, never zero. */
      disks?: { name: string; freeBytes: number; totalBytes: number }[];
      observation: {
        status: "sampled";
        epoch: string;
        sequence: number;
        sampleMs: number;
        cpu: { logicalCpus: number; idleFraction: number };
        memory: {
          totalBytes: number;
          /** Absent when this reading did not carry a Mac pressure level. */
          memoryPressure?: "normal" | "warning" | "critical";
        };
        /**
         * The share of the graphics chip in use, 0 to 1, which a Mac with an
         * Apple chip reads. Absent means unknown, never zero.
         */
        graphics?: { busyFraction: number };
      };
    }
  | {
      status: "unknown";
      reason:
        | "missing"
        | "stale"
        | "out-of-reach"
        | "unsupported"
        | "unavailable"
        | "invalid"
        | "timeout";
    };

/** One run in a computer's heavy-run line: what it asked for, never what it uses. */
export type PanelHeavyRun = {
  taskId: string;
  state: "waiting" | "running";
  /** How many runs that line starts before this one; the runs are not listed in that order. */
  ahead: number;
  processors: number;
  memoryBytes: number;
  /** An open task's container holding room. A running one runs no command of its own. */
  container?: true;
};

/** computers.resources: the home (null) and each paired work computer. */
export type PanelComputerResources = {
  computers: {
    computerId: string | null;
    label: string;
    reading: PanelComputerResourceReading;
    /**
     * Its heavy-run line. Absent means the line was never heard from, never that it is empty.
     * "unknown" keeps the runs last heard, which may have ended since.
     */
    heavyRuns?: { status: "fresh" | "unknown"; runs: PanelHeavyRun[] };
  }[];
};
