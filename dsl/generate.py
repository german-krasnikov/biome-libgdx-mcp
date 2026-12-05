"""Generate or check the libGDX bindings using the pinned compiler project."""

import argparse
import json
import os
import subprocess
import sys
from pathlib import Path
from pprint import pformat

DSL = Path(__file__).resolve().parent
ROOT = DSL.parent
SOURCE = DSL / "settings-tools.biome"
CORE = ROOT.parent / "biome-game-engine-core-mcp/dsl"
TOOLCHAIN = Path(os.environ.get("BIOME_DSL_ROOT", ROOT.parent / "biome-dsl"))
CLI = TOOLCHAIN / "implementations/typescript/packages/biome/src/bin.mjs"
NODE = os.environ.get("BIOME_NODE", "node")
PYTHON = ROOT / "server/src/libgdx_mcp/tools"
RESOURCES = ROOT / "runtime/src/main/resources/dev/biome/gdx"
sys.path.insert(0, str(ROOT.parent / "biome-game-engine-core-mcp/dsl"))
from product_codegen import content_lock, emit, read_tool_catalog, retired_public_names, run_project

NO_DEFAULT = object()
HEADER = "Generated from the Biome TOOL catalogs. Do not edit."
TS_TYPES = {"str": "string", "int": "int", "float": "float", "bool": "bool", "Any": "any", "list": "list", "dict": "dict"}
PY_TYPES = {"str": "StrictStr", "int": "StrictInt", "float": "StrictFloat", "bool": "StrictBool", "Any": "JsonValue", "list": "list[JsonValue]", "dict": "dict[str, JsonValue]"}


def project_specs(tools: list[dict], interfaces: dict) -> dict:
    specs = {}
    for tool in tools:
        name = tool["name"]
        if not tool["forward"] or tool["cmd"] not in (None, name) or tool["level"] != "ALWAYS":
            raise ValueError(f"{name} must forward under its public name and be always available")
        if name in specs:
            raise ValueError(f"Duplicate public tool {name}")
        args = {}
        for arg in tool["args"]:
            if arg["internal_name"] is not None:
                raise ValueError(f"{name} must preserve argument names")
            spec = {"type": TS_TYPES[arg["type"]], "required": arg["required"]}
            if not arg["required"]:
                spec["default"] = arg["default"]
            args[arg["name"]] = spec
        iface = interfaces.get(name)
        if bool(iface) != bool(tool["func"]):
            raise ValueError(f"{name}: IFACE and FUNC must be declared together")
        specs[name] = {"category": tool["category"], "effect": tool["effect"], "tags": tool["tags"], "summary": tool["summary"],
                       "args": args, "contract": f"{iface}.{tool['func']}" if iface else None}
    return specs


def read_data(path: Path) -> list:
    return json.loads(subprocess.check_output([NODE, str(CLI.resolve()), "read", str(path), "--format", "json"]))


def verify_expectations(specs: dict, files: list[Path]) -> None:
    records = [row for file in files for row in read_data(file)]
    expected = {}
    for record in records:
        case = record["value"]
        name = case["id"]
        if record["tag"] != "TOOL" or name in expected:
            raise ValueError(f"Invalid or duplicate TOOL expectation: {name}")
        expected[name] = case
    for name in sorted(specs.keys() | expected.keys()):
        actual = specs.get(name)
        example = None if actual is None else {
            "id": name, "effect": actual["effect"],
            "args": [
                {"name": arg, **{key: value for key, value in spec.items() if key != "required"}}
                for arg, spec in actual["args"].items()
            ],
        }
        if example != expected.get(name):
            raise ValueError(f"Catalog expectation for {name}: expected {expected.get(name)!r}, got {example!r}")


def generate_server(tools: list[dict]) -> str:
    lines = [
        f"# {HEADER}", "from typing import Annotated", "",
        "from fastmcp.tools import ToolResult",
        "from mcp_types import ToolAnnotations",
        "from pydantic import Field, JsonValue, StrictBool, StrictFloat, StrictInt, StrictStr", "",
        "from .runtime import call_editor", "",
    ]
    previous = None
    domains = []
    for tool in tools:
        if tool["domain"] != previous:
            previous = tool["domain"]
            domains.append(previous)
            lines.extend(["", f"def register_{previous}(mcp, bridge) -> None:"])
        name = tool["name"]
        effect = tool["effect"]
        args = []
        for arg in tool["args"]:
            bounds = ", ge=-2147483648, le=2147483647" if arg["type"] == "int" else ""
            annotation = f'Annotated[{PY_TYPES[arg["type"]]}, Field(description={arg["description"]!r}{bounds})]'
            default = "" if arg["required"] else f' = {arg["default"]!r}'
            args.append(f'{arg["name"]}: {annotation}{default}')
        values = ", ".join(f'{arg["name"]!r}: {arg["name"]}' for arg in tool["args"])
        lines.extend([
            "    @mcp.tool(",
            f'        description={tool["summary"]!r},',
            "        annotations=ToolAnnotations(",
            f'            readOnlyHint={effect == "RO"},',
            f'            destructiveHint={effect != "RO"},',
            f'            idempotentHint={effect == "RW_IDEM"},',
            "            openWorldHint=False,",
            "        ),",
            "    )",
            f"    async def {name}({('*, ' if args else '') + ', '.join(args)}) -> ToolResult:",
            f"        return await call_editor(bridge, {name!r}, {{{values}}})",
            "",
        ])
    lines.append("DOMAIN_REGISTRARS = {")
    for domain in domains:
        lines.append(f"    {domain!r}: register_{domain},")
    lines.extend(["}", ""])
    return "\n".join(lines)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", nargs="?", choices=("check",))
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--native", action="store_true", help=argparse.SUPPRESS)
    options = parser.parse_args()
    check = options.check or options.mode == "check"
    if not options.native:
        return run_project(
            DSL, check=check, source=SOURCE, default_source=SOURCE,
            router=RESOURCES, default_router=RESOURCES, native_args=[],
        )
    catalogs = sorted(DSL.glob("*-tools.biome"))
    fixtures = sorted(DSL.glob("*-expectations.core-data"))
    tools = []
    for source in catalogs:
        domain = source.stem.removesuffix("-tools")
        tools.extend({**tool, "domain": domain} for tool in read_tool_catalog(source, NO_DEFAULT))
    interfaces = json.loads(subprocess.check_output([
        NODE, str(DSL / "read-interface-bindings.mjs"), str(CLI.resolve()), str(CORE), *map(str, catalogs),
    ]))
    specs = project_specs(tools, interfaces)
    verify_expectations(specs, fixtures)
    outputs = {
        PYTHON / "_generated_catalog.py": f"# {HEADER}\n\nTOOL_SPECS = {pformat(specs, sort_dicts=False)}\n",
        PYTHON / "_generated_server.py": generate_server(tools),
        RESOURCES / "retired-tool-names.json": json.dumps(retired_public_names("libgdx"), indent=2) + "\n",
        RESOURCES / "tool-specs.json": json.dumps(specs, indent=2) + "\n",
        RESOURCES / "access-allow.json": subprocess.check_output(
            [NODE, str(DSL / "emit-access.mjs"), str(CLI.resolve())], text=True,
        ),
    }
    docs = ["# libGDX MCP tool catalog", "",
            "Generated from the Biome TOOL definitions. The CLI lists the same tools with `libgdx-mcp list`.",
            "", "| Tool and arguments | Category | Effect | Purpose | Core contract |",
            "| --- | --- | --- | --- | --- |"]
    for name, spec in sorted(specs.items(), key=lambda item: (item[1]["category"], item[0])):
        parameters = []
        for arg, fields in spec["args"].items():
            default = f" = {json.dumps(fields['default'])}" if "default" in fields else ""
            parameters.append(f"{arg}: {fields['type']}{default}")
        signature = f"{name}({', '.join(parameters)})"
        purpose = spec["summary"].replace("|", "&#124;")
        docs.append(f"| `{signature}` | {spec['category']} | {spec['effect']} | {purpose} | {spec['contract'] or '—'} |")
    outputs[ROOT / "docs/tools.md"] = "\n".join(docs) + "\n"
    if not emit(outputs, check=check):
        return 1
    sources = [DSL / "biome.project", DSL / "project.lock", DSL / "access.logic", DSL / "access.contract",
               *catalogs, *fixtures, DSL / "read-interface-bindings.mjs", DSL / "emit-access.mjs", Path(__file__).resolve()]
    lock = content_lock(ROOT, sources, [*outputs, *sorted((DSL / "generated").glob("access.*"))])
    return int(not emit({DSL / "content-lock.json": lock}, check=check))


if __name__ == "__main__":
    sys.exit(main())
