# Generated from dsl/access.logic
# source-sha256=2fd3691cd15ee2b4bb15eedfff6a9600752e8b403f2f635292741d74225b432d
# Edit the source, then run biome generate.

from __future__ import annotations

import math
import typing as _typing
from dataclasses import dataclass


class LogicInputError(ValueError):
    """An input outside the Logic contract (LOGIC_INPUT_CONTRACT)."""


@dataclass(frozen=True, slots=True)
class AllowToolInput:
    access_effect: str
    access_override: str
    access_preset: str
    access_recovery: bool
    access_security: str
    access_visual: bool


def allow_tool(inp: AllowToolInput) -> bool:
    """Checks every input against the contract, then decides."""
    _check("access.effect", inp.access_effect, "enum", values=("RO", "RW", "RW_IDEM",
            "DEL",))
    _check("access.override", inp.access_override, "enum", values=("inherit", "allow",
            "deny",))
    _check("access.preset", inp.access_preset, "enum", values=("Full", "Minimal",
            "NoVisuals",))
    _check("access.recovery", inp.access_recovery, "bool")
    _check("access.security", inp.access_security, "enum", values=("Standard", "Strict",
            "AllowAll",))
    _check("access.visual", inp.access_visual, "bool")
    return _decide_allow_tool(inp)


__all__ = ["LogicInputError", "AllowToolInput", "allow_tool"]


# Unchecked evaluators: reachable only through the checked functions above.
def _check(
    fact_id: str,
    value: object,
    kind: str,
    lo: float | None = None,
    hi: float | None = None,
    integer: bool = False,
    values: tuple[str, ...] = (),
) -> None:
    if kind == "bool":
        ok = isinstance(value, bool)
    elif kind == "number":
        ok = (
            isinstance(value, (int, float))
            and not isinstance(value, bool)
            and math.isfinite(value)
        )
        number = _typing.cast("float", value)
        ok = ok and (lo is None or number >= lo) and (hi is None or number <= hi)
        if integer:
            ok = ok and float(number).is_integer() and abs(number) <= 9007199254740991
    elif kind == "enum":
        ok = isinstance(value, str) and value in values
    else:
        ok = isinstance(value, str)
    if not ok:
        raise LogicInputError(f"LOGIC_INPUT_CONTRACT: {fact_id}={value!r}")


def _decide_allow_tool(s: AllowToolInput) -> bool:
    # rule: recovery (priority 10)
    if s.access_recovery is True:
        return True
    # rule: strictWrites (priority 20)
    if (s.access_security == "Strict") and (s.access_effect != "RO"):
        return False
    # rule: protectedDelete (priority 30)
    if ((s.access_security == "Standard") and (s.access_effect == "DEL") and (
            s.access_override == "inherit")):
        return False
    # rule: overrideAllow (priority 40)
    if s.access_override == "allow":
        return True
    # rule: overrideDeny (priority 50)
    if s.access_override == "deny":
        return False
    # rule: minimalWrites (priority 60)
    if (s.access_preset == "Minimal") and (s.access_effect != "RO"):
        return False
    return not ((s.access_preset != "Full") and (s.access_visual is True))
