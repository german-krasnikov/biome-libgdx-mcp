"""Integration checks against the desktop fixture's live Scene2D Stage."""

import asyncio
import math
import uuid

from libgdx_mcp.bridge import EditorCommandError


async def expect_error(call, command, expected, **arguments):
    try:
        result = await call(command, **arguments)
    except (RuntimeError, EditorCommandError) as error:
        assert expected in str(error), error
    else:
        assert expected in str(result.get("error", {})), result


async def exercise(call):
    original = await call("get_scene_tree", depth=2)
    root = original["root"]
    assert root["path"] == "/"
    assert (await call("get_scene_tree", depth=0))["root"]["children"] == []
    marker = await call("describe_node", path="/world/marker")
    assert marker["class_name"] == "com.badlogic.gdx.scenes.scene2d.ui.Image"
    compact = await call("get_scene_tree", format="text", root_id="/world", max_nodes=2)
    assert compact["count"] == 2 and compact["truncated"]
    assert compact["text"].splitlines() == ['"world" (Group)', '  "title" (Label)', "… (truncated)"]
    focused = await call("get_scene_tree", format="text", root_id=marker["id"], include_ids=True)
    assert focused["count"] == 1 and not focused["truncated"]
    assert focused["text"] == f'"marker" (Image) [{marker["id"]}]'
    summary = await call("get_scene_tree", format="summary", root_id="/world", depth=0)
    assert summary["count"] == 1 and summary["child_count"] == 3 and summary["truncated"]
    assert "text" not in summary
    subtree = await call("get_scene_tree", root_id="/world", max_nodes=1)
    assert subtree["truncated"] and subtree["root"]["children"] == []
    await expect_error(call, "get_scene_tree", "max_nodes", max_nodes=0)
    await expect_error(call, "get_scene_tree", "format", format="invalid")
    assert (await call("get_node_properties", path=marker["id"]))["properties"]["size"] == [128, 128]
    assert (await call("get_node_ancestors", path=marker["id"]))["nodes"][0]["path"] == "/world"
    assert "/world/marker" in {node["path"] for node in (await call("get_node_children", path="/world"))["nodes"]}
    assert (await call("find_nodes", pattern="mar?*"))["nodes"] == [await call("get_node_path", path=marker["id"])]
    assert marker["id"] in {node["id"] for node in (await call("find_nodes_by_type", class_name="Image"))["nodes"]}
    assert (await call("call_method", path=marker["id"], method="isDescendantOf", target_path="/world"))["value"]
    await expect_error(call, "call_method", "allowlisted", path=marker["id"], method="clear")
    assert "keyboard" in await call("get_stage_focus")
    assert (await call("get_scene_statistics"))["actors"] >= 4
    reference_report = await call("validate_references")
    assert reference_report["checked"] >= 1
    assert reference_report["errors"] == sum(row["status"] == "MISSING" for row in reference_report["references"])
    verification = await call("verify_after_change")
    assert verification["compilation"]["state"] in {"idle", "succeeded"}
    assert verification["ok"] == (reference_report["errors"] == 0)
    assert "warnings" in await call("scan_scene")
    assert (await call("describe_class", class_name="Group"))["can_have_children"]
    label_class = await call("describe_class", class_name="Label")
    assert "text" in label_class["properties"] and not label_class["creatable"]
    title = await call("describe_node", path="/world/title")
    await call("set_node_property", path=title["id"], prop="text", value="Stage label edited through MCP")
    assert (await call("get_node_property", path=title["id"], prop="text"))["value"] == "Stage label edited through MCP"
    await call("undo")
    assert (await call("get_node_property", path=title["id"], prop="text"))["value"] == title["properties"]["text"]
    await call("set_node_visible", path=marker["id"], visible=False)
    assert (await call("get_node_property", path=marker["id"], prop="visible"))["value"] is False
    await call("undo")
    assert (await call("get_node_property", path=marker["id"], prop="visible"))["value"] is True

    suffix = uuid.uuid4().hex[:12]
    name = f"test-group-{suffix}"
    parent_path = f"/{name}"
    scene_file = f"assets/{name}.scene2d.json"
    baseline = await call("capture_scene_snapshot")
    await expect_error(
        call, "create_node", "requires a managed Group", node_type="Group", name=name, parent_path="/world",
    )
    group = await call("create_node", node_type="Group", name=name)
    first = await call("create_node", node_type="Actor", name="actor/one#?", parent_path=group["id"])
    second = await call("duplicate_node", path=first["id"])
    assert first["id"] != second["id"]
    assert second["path"] == f"{parent_path}/actor%2Fone%23%3F#2"
    assert (await call("resolve_node_path", path=second["path"]))["id"] == second["id"]
    assert (await call("get_node_path", path=first["id"]))["path"].endswith("#1")
    assert len((await call("get_node_descendants", path=group["id"], depth=1))["nodes"]) == 2
    first_page = await call("get_node_children", path=group["id"], page_size=1)
    assert first_page["nodes"][0]["id"] == first["id"]
    next_page = await call("get_node_children", path=group["id"], page_size=1, cursor=first_page["next_cursor"])
    assert next_page["nodes"][0]["id"] == second["id"] and not next_page["truncated"]

    await call("rename_node", path=second["id"], new_name="second")
    await call("set_node_z_index", path=second["id"], index=0)
    await expect_error(
        call, "get_node_children", "stale_cursor", path=group["id"], page_size=1,
        cursor=first_page["next_cursor"],
    )
    assert (await call("call_method", path=second["id"], method="getZIndex"))["value"] == 0
    await call("set_transform", path=group["id"], transform={"position": [600, 300], "scale": [2, 2]})
    await call("set_transform", path=first["id"], transform={"position": [15, 20], "rotation": 90})
    await call("set_node_property", path=first["id"], prop="size", value=[12, 14])
    assert (await call("get_node_property", path=first["id"], prop="size"))["value"] == [12, 14]
    assert (await call("get_local_transform", path=first["id"]))["rotation"] == 90
    spatial = await call("get_spatial_context", path=first["id"])
    assert spatial["stage_origin"] == [630, 340]
    assert math.isclose(abs(spatial["stage_x_axis"][1]), 2, abs_tol=0.001)
    projected = (await call("transform_point_to_world", path=first["id"], point=[3, 5]))["point"]
    local = (await call("transform_point_to_local", path=first["id"], point=projected))["point"]
    assert all(math.isclose(a, b, abs_tol=0.001) for a, b in zip(local, [3, 5]))
    assert (await call("hit_test", point=projected))["actor"]["id"] == first["id"]
    await call("set_node_visible", path=first["id"], visible=False)
    assert (await call("hit_test", point=projected))["actor"]["id"] != first["id"]
    await call("set_node_visible", path=first["id"], visible=True)

    temporary = await call("create_node", node_type="Group", name="temporary", parent_path=group["id"])
    await call("reparent_node", path=second["id"], new_parent=temporary["id"])
    assert (await call("describe_node", path=second["id"]))["parent_id"] == temporary["id"]
    assert (await call("undo"))["changed"]
    assert (await call("describe_node", path=second["id"]))["parent_id"] == group["id"]
    assert (await call("redo"))["changed"]
    assert (await call("describe_node", path=second["id"]))["parent_id"] == temporary["id"]
    await call("select_node", path=first["id"])
    assert (await call("get_selection"))["selection"] == [first["id"]]
    await call("clear_selection")
    assert (await call("get_selection"))["selection"] == []

    before = (await call("get_scene_fingerprint"))["sha256"]
    await expect_error(
        call, "execute_batch", "prior edits were reversed",
        commands=[
            {"cmd": "rename_node", "args": {"path": first["id"], "new_name": "temporary name"}},
            {"cmd": "set_node_property", "args": {"path": first["id"], "prop": "size", "value": [-1, 0]}},
        ],
    )
    assert (await call("get_scene_fingerprint"))["sha256"] == before
    commands = [
        {"cmd": "set_transform", "args": {"path": second["id"], "transform": {"position": [4, 5]}}},
        {"cmd": "get_local_transform", "args": {"path": second["id"]}},
        {"cmd": "set_node_visible", "args": {"path": second["id"], "visible": False}},
    ]
    completed = await call("execute_batch", commands=commands)
    assert completed["count"] == 3 and completed["results"][1]["position"] == [4, 5]
    await call("undo")
    assert (await call("get_scene_fingerprint"))["sha256"] == before
    await call("redo")
    assert (await call("get_node_property", path=second["id"], prop="visible"))["value"] is False
    await call("reset_node_transform", path=second["id"])
    assert (await call("get_local_transform", path=second["id"]))["position"] == [0, 0]
    assert first["id"] in (await call("diff_scene_snapshot", snapshot=baseline))["added"]

    await call("exit_play_mode")
    await call("add_actor_action", path=second["id"], action="move_to", value=[11, 12], duration=0.05)
    assert (await call("get_actor_actions", path=second["id"]))["actions"] == ["MoveToAction"]
    await call("enter_play_mode")
    try:
        async with asyncio.timeout(5):
            while (await call("get_actor_actions", path=second["id"]))["actions"]:
                await asyncio.sleep(0.03)
        assert (await call("get_local_transform", path=second["id"]))["position"] == [11, 12]
    finally:
        await call("exit_play_mode")
    await call("add_actor_action", path=second["id"], action="fade_to", value=0, duration=2.0)
    assert (await call("clear_actor_actions", path=second["id"]))["actions"] == []

    contract = {
        "group": {"path": group["id"], "expectation": {"exists": True, "name": name}},
        "missing": {"path": f"/missing-{suffix}", "expectation": {"exists": False}},
    }
    builtin = await call("run_tests", filter="actor_paths")
    assert builtin["total"] == 1 and builtin["passed"]
    assert builtin["tests"][0]["name"] == "actor_paths"
    assert (await call("verify_scene_contract", contract=contract))["passed"]
    run = await call("run_tests", contract=contract, filter="group", mode="runtime")
    assert run["total"] == 1 and run["passed"]
    assert (await call("get_test_run", run_id=run["run_id"])) == run
    assert run["run_id"] in {entry["run_id"] for entry in (await call("list_scene_test_runs"))["runs"]}

    assert (await call("get_scene_info"))["dirty"]
    await expect_error(call, "save_scene", "must not include", path="../outside.scene2d.json")
    assert (await call("save_scene", path=scene_file))["dirty"] is False
    scene_contents = (await call("read_file", path=scene_file))["content"]
    external_edit = scene_contents + "\n"
    await call("write_file", path=scene_file, content=external_edit)
    await expect_error(call, "save_scene", "active scene file changed on disk")
    assert (await call("read_file", path=scene_file))["content"] == external_edit

    other_scene = f"assets/other-{suffix}.scene2d.json"
    other_contents = '{"format":"biome.scene2d","version":1,"actors":[]}'
    await call("write_file", path=other_scene, content=other_contents)
    await expect_error(call, "save_scene", "requires an unused scene document path", path=other_scene)
    assert (await call("read_file", path=other_scene))["content"] == other_contents
    await call("write_file", path=scene_file, content=scene_contents)
    assert (await call("save_scene"))["dirty"] is False
    await expect_error(
        call, "execute_batch", "Unsupported batch command",
        commands=[{"cmd": "delete_node", "args": {"path": second["id"]}}],
    )
    await call("set_mcp_tool_enabled", tool_name="rename_node", enabled=False)
    try:
        await expect_error(
            call, "execute_batch", "disable rename_node",
            commands=[{"cmd": "rename_node", "args": {"path": second["id"], "new_name": "forbidden"}}],
        )
    finally:
        await call("set_mcp_tool_enabled", tool_name="rename_node", enabled=True)

    await call("set_mcp_tool_enabled", tool_name="delete_node", enabled=True)
    try:
        await expect_error(call, "delete_node", "require a managed scene actor", path="/world")
        await call("delete_node", path=second["id"])
        assert (await call("verify_node_exists", path=second["id"]))["exists"] is False
        await expect_error(call, "open_scene", "Save managed Stage edits", path=scene_file)
        await call("undo")
        assert (await call("verify_node_exists", path=second["id"]))["exists"]
    finally:
        await call("set_mcp_tool_enabled", tool_name="delete_node", enabled=False)

    assert (await call("open_scene", path=scene_file))["path"] == scene_file
    restored = await call("resolve_node_path", path=parent_path)
    assert restored["id"] != group["id"]
    assert (await call("resolve_node_path", path="/world/marker"))["id"] == marker["id"]
    assert (await call("verify_node_exists", path=f"{parent_path}/temporary/second"))["exists"]
    instance = await call("instance_scene", path=scene_file)
    assert (await call("get_node_children", path=instance["id"]))["nodes"][0]["name"] == name
    await call("undo")
    assert (await call("get_scene_info"))["dirty"] is False
