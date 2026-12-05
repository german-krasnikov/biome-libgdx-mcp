"""Live desktop tests for the services exposed by the libGDX host."""

import base64
import struct
import uuid


async def exercise(call):
    status = await call("get_editor_status")
    assert status["stage_ready"] and status["state"] == "Up"
    assert status["protocol_version"] == 1
    assert status["engine_version"] == "1.14.2"
    assert status["generation"] and len(status["build_id"]) >= 20
    graphics = await call("get_runtime_info")
    assert graphics["backend"] == "Desktop" and graphics["gl_renderer"]
    assert graphics["width"] > 0 and graphics["height"] > 0

    asset = "assets/marker.png"
    assets = await call("list_assets", path="assets", filter_pattern="*.png")
    assert asset in {entry["path"] for entry in assets["assets"]}
    assert (await call("get_asset_info", path=asset))["loadable_texture"]
    loaded = await call("load_asset", path=asset)
    assert loaded["loaded"] and loaded["type"] == "Texture"
    assert (loaded["width"], loaded["height"]) == (32, 32)
    assert (await call("load_asset", path=asset))["references"] == 2
    assert (await call("unload_asset", path=asset))["loaded"]
    assert not (await call("unload_asset", path=asset))["loaded"]

    assert (await call("get_console_logs"))["entries"]
    mark = (await call("mark_console"))["mark_id"]
    assert (await call("get_console_logs_since", mark_id=mark))["message"] == "(no entries since mark)"
    await call("exit_play_mode")
    assert (await call("get_play_state"))["state"] == "stopped"
    assert (await call("enter_play_mode"))["state"] == "playing"
    assert (await call("is_playing"))["is_playing"]
    assert (await call("pause_play_mode"))["state"] == "paused"
    assert not (await call("is_playing"))["is_playing"]
    assert (await call("exit_play_mode"))["state"] == "stopped"
    assert "playing" in {line["message"] for line in (await call("get_console_logs_since", mark_id=mark))["entries"]}

    for capture in ("screenshot", "screenshot_game"):
        result = await call(capture)
        assert result["mime_type"] == "image/png"
        png = base64.b64decode(result["data"], validate=True)
        assert png[:16] == b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR"
        assert struct.unpack_from(">II", png, 16) == (result["width"], result["height"])
        assert len(png) > 500

    listing = await call("list_dir", path="assets")
    assert "scene-notes.txt" in {entry["name"] for entry in listing["entries"]}
    assert "world group" in (await call("read_file", path="assets/scene-notes.txt"))["content"]
    test_path = f"assets/live-host-{uuid.uuid4().hex}.txt"
    assert (await call("write_file", path=test_path, content="live disk roundtrip"))["status"] == "written"
    assert (await call("read_file", path=test_path))["content"] == "live disk roundtrip"
    assert test_path in (await call("search_files", pattern="live-host-*.txt", in_path="assets"))["paths"]

    assert (await call("get_project_setting", key="graphics.width"))["value"] > 0
    assert (await call("get_project_setting", key="graphics.unknown", default="fallback"))["value"] == "fallback"
    await call("set_project_setting", key="window.title", value="Biome | verified libGDX Runtime")
    assert (await call("get_project_setting", key="window.title"))["value"] == "Biome | verified libGDX Runtime"
    await call("set_project_setting", key="window.title", value="Biome | libGDX Runtime")

    state = await call("sync_compilation")
    run_id = state["run_id"]
    assert run_id and not state["compiling"]
    assert (await call("is_compiling"))["run_id"] == run_id
    errors = await call("get_compile_errors")
    assert state["state"] == "succeeded", errors
    assert state["sources"] > 0 and errors["run_id"] == run_id and not errors["errors"]
