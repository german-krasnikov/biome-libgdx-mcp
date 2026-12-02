"""Run the libGDX stdio server or inspect its project connection."""

import argparse
import asyncio
import json

from .bridge import LibGdxBridge
from .server import main as serve
from .tools._generated_catalog import TOOL_SPECS


async def _doctor() -> int:
    bridge = LibGdxBridge()
    try:
        status = await bridge.probe_status()
        print(json.dumps(status, indent=2))
        return 0 if status["state"] == "Up" else 1
    finally:
        await bridge.disconnect()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", nargs="?", choices=("serve", "doctor", "list"), default="serve")
    command = parser.parse_args().command
    if command == "serve":
        serve()
    elif command == "doctor":
        return asyncio.run(_doctor())
    else:
        print("\n".join(TOOL_SPECS))
    return 0
