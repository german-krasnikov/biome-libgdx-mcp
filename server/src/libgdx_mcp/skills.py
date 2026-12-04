"""Installed libGDX Scene2D batch guide."""

from importlib.resources import files

from biome_mcp.mcp.skills import BatchSkill

BATCH_SKILL = BatchSkill(
    "libgdx-batch",
    "Inspect and edit a libGDX Scene2D scene using execute_batch.",
    files(__package__).joinpath("batch-guide.md").read_text(encoding="utf-8"),
)
