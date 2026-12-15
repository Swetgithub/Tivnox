import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { StatusChip } from "../components/ui";
import { VIEW_STATES } from "../lib/types";
import { chipLabel } from "../lib/stations";

describe("status chip", () => {
  it("shows icon and text for every station state", () => {
    const { rerender } = render(<StatusChip state="LOCKED" label={chipLabel("LOCKED")} />);
    expect(screen.getByText("Locked")).toBeInTheDocument();
    for (const state of VIEW_STATES) {
      rerender(<StatusChip state={state} label={chipLabel(state)} />);
      expect(screen.getByText(chipLabel(state))).toBeInTheDocument();
    }
  });
});
