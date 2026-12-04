"""The installed adapter publishes the same guide through MCP and the CLI."""

import asyncio
import json
import os
import re
import shlex
import subprocess
import sys
from pathlib import Path

import pytest
from fastmcp import Client
from fastmcp.client.transports import StdioTransport
from fastmcp.skills.client import SkillsClientExtension

from libgdx_mcp.skills import BATCH_SKILL
from libgdx_mcp.tools._generated_catalog import TOOL_SPECS

from .test_bridge import peer, record

EXECUTABLE = Path(sys.executable).with_name("libgdx-mcp")


@pytest.fixture
async def editor_peer(tmp_path, monkeypatch):
    project = tmp_path.resolve()
    async with peer(project, "guide") as (port, commands):
        record(project, port, "guide")
        monkeypatch.setenv("LIBGDX_MCP_PROJECT_PATH", str(project))
        yield commands


def batch_examples(guide):
    for body in re.findall(r"```json\n(.*?)\n```", guide):
        batch = json.loads(body.replace("ACTOR_ID", "guide-target"))
        for step in batch["commands"]:
            args = step.get("args", {})
            params = TOOL_SPECS[step["cmd"]]["args"]
            required = {name for name, spec in params.items() if spec["required"]}
            assert required <= args.keys() <= params.keys()
        yield batch


@pytest.mark.parametrize("profile", ["compact", "full"])
async def test_installed_skill_is_discoverable(tmp_path, profile, editor_peer):
    env = os.environ.copy()
    env.pop("PYTHONPATH", None)
    transport = StdioTransport(
        str(EXECUTABLE), args=["serve", "--profile", profile], cwd=str(tmp_path), env=env,
    )
    async with Client(transport, extensions=[SkillsClientExtension()]) as client:
        tools = {tool.name for tool in await client.list_tools()}
        if profile == "compact":
            assert tools == {"discover_tools", "tool_help", "read_game_tool", "edit_game_tool"}
        else:
            assert "execute_batch" in tools

        entries = await client.list_skills()
        assert [entry.frontmatter.name for entry in entries] == [BATCH_SKILL.name]
        skill = await client.read_skill(f"skill://{BATCH_SKILL.name}/SKILL.md")
        assert BATCH_SKILL.instructions.strip() in skill.files["SKILL.md"].decode()

        prompts = {prompt.name for prompt in await client.list_prompts()}
        assert "batch_guide" in prompts
        guide = await client.get_prompt("batch_guide")
        assert guide.messages[0].content.text == BATCH_SKILL.instructions

        uri = f"biome://skills/{BATCH_SKILL.name}"
        assert uri in {str(resource.uri) for resource in await client.list_resources()}
        assert (await client.read_resource(uri))[0].text == BATCH_SKILL.instructions

        batches = list(batch_examples(guide.messages[0].content.text))
        assert len(batches) == 2  # Read and edit examples.
        for args in batches:
            if profile == "compact":
                result = await client.call_tool(
                    "edit_game_tool", {"tool": "execute_batch", "args": args, "output": "json"},
                )
                assert json.loads(result.content[0].text) == {"ok": True}
            else:
                result = await client.call_tool("execute_batch", args)
                assert result.structured_content == {"ok": True}
        assert editor_peer[1:] == [("execute_batch", args) for args in batches]


def test_installed_cli_exposes_skill_offline(tmp_path):
    env = os.environ.copy()
    env.pop("PYTHONPATH", None)
    listing = subprocess.check_output(
        [EXECUTABLE, "skills"], cwd=tmp_path, env=env, text=True,
    )
    assert listing.strip() == f"{BATCH_SKILL.name}\t{BATCH_SKILL.description}"
    guide = subprocess.check_output(
        [EXECUTABLE, "skills", BATCH_SKILL.name], cwd=tmp_path, env=env, text=True,
    )
    assert guide == BATCH_SKILL.instructions


async def test_cli_executes_documented_batch(tmp_path, editor_peer):
    env = os.environ.copy()
    env.pop("PYTHONPATH", None)
    (example,) = re.findall(r"```sh\n(.*?)\n```", BATCH_SKILL.instructions)
    command = shlex.split(example)
    assert command[0] == EXECUTABLE.name
    result = await asyncio.to_thread(
        subprocess.check_output, [EXECUTABLE, *command[1:]], cwd=tmp_path, env=env, text=True,
    )
    assert json.loads(result) == {"ok": True}
    read, write = batch_examples(BATCH_SKILL.instructions)
    subcommand, tool, _, *flags = command[1:]
    result = await asyncio.to_thread(
        subprocess.check_output, [EXECUTABLE, subcommand, tool, json.dumps(write), *flags], cwd=tmp_path, env=env, text=True,
    )
    assert json.loads(result) == {"ok": True}
    commands = [(cmd, args) for cmd, args in editor_peer if cmd != "hello"]
    assert commands == [("execute_batch", read), ("execute_batch", write)]
