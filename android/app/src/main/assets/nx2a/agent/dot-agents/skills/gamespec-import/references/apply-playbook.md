# Applying an imported fix

## Read the package without spending a turn on the whole case

A case document is tens of kilobytes and every tool call pays for the whole context again:
search for the relevant entry and read that range, plus the last lines (Timeline, Lifecycle).
`fix.md` and the unpacker's JSON are small; read them in full.

## Version baseline

`fix.md` starts with `# based on: app <version>, porter <version>, fixed <date>` when the
author closed the case properly. Compare `porter <version>` with `$NX2A_REPO/porter/__init__.py`
and the app version with `agent/runtime/manifest.json`. A mismatch is a risk statement, not a
refusal: say what could differ, then verify on this phone. A package with no baseline line
still applies; say that the baseline is unknown.

## Apply order

1. Patch first. `cd $NX2A_REPO && git apply --check "<case>/diff.patch"`; only apply when the
   check passes. This preserves local edits to other lines.
2. Whole files when there is no patch or the check fails. For each path in `fix.md`:
   - keep this phone's current file at `<case>/orig/<path>` before overwriting it; if that
     path already exists with different content, keep this phone's copy at
     `<case>/orig/local/<path>`;
   - copy `<case>/files/<path>` to `$NX2A_REPO/<path>`;
   - note the path for the answer: this file came in whole, not as a patch.
3. Never copy anything from `orig/` into the tree. Those are the author's before-images.

## A local case already exists

The unpacker leaves the local case alone and puts the package in
`$NX2A_HOME/import/unpacked/<title ID>/`. Merge deliberately:
- keep the player's `events.jsonl` and their own case document; do not copy the imported
  `spec.md` over them;
- read the imported entry and, if it applies here, append it to the local case rather than
  replacing it - the local Timeline is the player's own history;
- apply only the files the imported manifest lists, with the same backup rule;
- say clearly in the answer what came from the package and what stayed local.

## Verify and close

- Rebuild: `cd $NX2A_REPO && python3 -m porter.phone_cli rebuild-runtime <the game's data pack>
  --progress json`, or tell the player to use 管理 → 重新构建. A host-stage compile happens
  during the port; installing a new APK has nothing to do with an engine fix.
- Run the game and check the symptom. A failure belongs in the case as `not-fixed` with the
  evidence; success is `fixed` with what showed it.
- Close the case per `gamespec.md`: status, `files/` + `fix.md`, the lesson in
  `local-cases.md` (one line, newest first), Lifecycle, and the `## Case index row` JSON.
- Leave the `nx-case` block to the main session; it is the player-facing state card.
