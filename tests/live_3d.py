"""Exercise the WorldDomain against rendered LWJGL3 models and its managed documents."""

import base64
import math
import struct
import zlib

from libgdx_mcp.bridge import EditorCommandError


def framebuffer(capture):
    """Read the lossless RGBA scanlines emitted by libGDX's fixed Paeth PNG filter."""
    assert capture["mime_type"] == "image/png"
    png = base64.b64decode(capture["data"], validate=True)
    assert png[:16] == b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR"
    width, height, depth, color, compression, filtering, interlace = struct.unpack_from(">IIBBBBB", png, 16)
    assert (width, height) == (capture["width"], capture["height"])
    assert (depth, color, compression, filtering, interlace) == (8, 6, 0, 0, 0)
    chunks = []
    offset = 8
    while offset < len(png):
        size, kind = struct.unpack_from(">I4s", png, offset)
        if kind == b"IDAT":
            chunks.append(png[offset + 8:offset + 8 + size])
        offset += size + 12
    data = zlib.decompress(b"".join(chunks))
    stride = width * 4 + 1
    assert len(data) == stride * height and set(data[::stride]) == {4}
    return tuple(data[start + 1:start + stride] for start in range(0, len(data), stride))


def assert_changed(before, after):
    assert len(before) == len(after)
    assert sum(a != b for a, b in zip(before, after, strict=True)) > 8, "Expected changed framebuffer scanlines"


def assert_near(actual, expected):
    assert len(actual) == len(expected)
    assert all(math.isclose(a, b, abs_tol=.001) for a, b in zip(actual, expected, strict=True)), actual


async def rejected(call, tool, message, **args):
    try:
        await call(tool, **args)
    except (EditorCommandError, RuntimeError) as error:
        assert message in str(error), error
        return
    raise AssertionError(f"{tool} accepted an invalid world edit")


async def exercise(call, directory):
    async def frame():
        return framebuffer(await call("screenshot_game"))

    async def object_rows():
        result = await call("get_world_tree")
        return {item["id"]: item for item in result["objects"]}

    host_ids = {"floor", "tower", "rotor", "beacon", "boulder", "pylon"}
    initial = await object_rows()
    assert initial.keys() == host_ids
    assert initial["rotor"]["parent_id"] == initial["beacon"]["parent_id"] == "tower"
    assert not any(row["managed"] for row in initial.values())
    compact = await call("get_world_tree", format="text", root_id="tower", max_nodes=2)
    assert '"Tower"' in compact["text"] and '"Rotor"' in compact["text"]
    assert "objects omitted" in compact["text"] and '"Boulder"' not in compact["text"] and "[tower]" not in compact["text"]
    identified = await call("get_world_tree", format="text", root_id="tower", depth=0, include_ids=True)
    assert '"Tower" [tower]' in identified["text"]
    summary = await call("get_world_tree", format="summary", root_id="tower", depth=0)
    assert summary["count"] == 3 and summary["eligible_count"] == 1 and summary["truncated"]
    rotor = await call("inspect_world_object", id="rotor")
    assert_near(rotor["local_transform"]["position"], [0, 1.76, 0])
    assert_near(rotor["world_transform"]["position"], [0, 2.96, 0])

    bounds = await call("get_world_bounds", id="tower")
    assert bounds["min"][1] <= .001 and bounds["max"][1] > 4
    projected = await call("project_world_point", point=[-3.1, .775, -.45], camera_id="main")
    assert projected["visible"]
    x, y, depth = projected["screen"]
    assert 0 < depth < 1
    assert (await call("pick_world_object", x=x, y=y, camera_id="main"))["id"] == "boulder"

    before = await frame()
    assert before == await frame(), "The idle scene should render deterministically"

    original = (await call("get_world_material", id="boulder"))["materials"][0]["color"]
    magenta = [1, .03, .68, 1]
    result = await call("set_world_material", id="boulder", color=magenta)
    assert_near(result["materials"][0]["color"], magenta)
    changed = await frame()
    assert_changed(before, changed)
    await call("set_world_material", id="boulder", color=original)
    assert before == await frame()

    cameras = {row["id"]: row for row in (await call("list_world_cameras"))["cameras"]}
    assert set(cameras) == {"main", "detail-camera"} and cameras["main"]["active"]
    main = cameras["main"]
    assert (await call("set_world_camera", id="main", fov=61))["fov"] == 61
    assert_changed(before, await frame())
    detail = await call("project_world_point", point=[-3.1, .775, -.45], camera_id="detail-camera")
    assert detail["camera_id"] == "detail-camera" and detail["screen"] != projected["screen"]
    await call("set_world_camera", id="main", fov=main["fov"])
    assert before == await frame()

    lights = {row["id"]: row for row in (await call("list_world_lights"))["lights"]}
    assert set(lights) == {"key-light", "fill-light"}
    assert (await call("set_world_light", id="fill-light", intensity=20))["intensity"] == 20
    assert_changed(before, await frame())
    await call("set_world_light", id="fill-light", intensity=lights["fill-light"]["intensity"])
    assert before == await frame()

    empty_path = "assets/empty.scene3d.json"
    await call("save_world_scene", path=empty_path)
    group = (await call("create_world_primitive", name="Rig", primitive="group"))["id"]
    marker = (await call("create_world_primitive", name="Marker", primitive="box",
                         size=[1.2, 1.3, .7], parent_id=group))["id"]
    await call("rename_world_object", id=marker, name="Test marker")
    await call("set_world_transform", id=group, position=[2, 1, 0], rotation=[0, 35, 0], scale=[1.5, 1, .8])
    await call("set_world_transform", id=marker, position=[0, .6, 0], rotation=[15, 20, 10])
    initial_world = await call("get_world_transform", id=marker, space="world")
    assert_near(initial_world["position"], [2, 1.6, 0])
    await call("set_world_transform", id=marker, space="world", position=[2.5, 1.6, .2])
    moved = await call("get_world_transform", id=marker, space="world")
    assert_near(moved["position"], [2.5, 1.6, .2])
    assert_changed(before, await frame())
    await rejected(call, "reparent_world_object", "hierarchy cycle", id=group, parent_id=marker)
    assert (await object_rows())[marker]["parent_id"] == group
    await call("reparent_world_object", id=marker, preserve_world=True)
    reparented = await call("get_world_transform", id=marker, space="world")
    assert_near(moved["matrix"], reparented["matrix"])
    await call("reparent_world_object", id=marker, parent_id=group, preserve_world=True)
    assert_near(moved["matrix"], (await call("get_world_transform", id=marker, space="world"))["matrix"])

    scene_path = "assets/live.scene3d.json"
    assert (await call("get_world_scene_info"))["dirty"]
    await rejected(call, "open_world_scene", "scene_dirty", path=empty_path)
    await call("save_world_scene", path=scene_path)
    assert (directory / scene_path).is_file()
    assert not (await call("get_world_scene_info"))["dirty"]
    validation = await call("validate_world_scene", path=scene_path)
    assert validation["valid"] and validation["count"] == 2
    invalid_path = "assets/invalid.scene3d.json"
    (directory / invalid_path).write_text('{"objects": [}', encoding="utf-8")
    await rejected(call, "open_world_scene", "UTF-8 JSON scene document", path=invalid_path)
    assert_near(moved["matrix"], (await call("get_world_transform", id=marker, space="world"))["matrix"])
    assert not (await call("get_world_scene_info"))["dirty"]
    await call("open_world_scene", path=empty_path)
    assert (await object_rows()).keys() == host_ids
    assert before == await frame()
    await call("open_world_scene", path=scene_path)
    reopened = await object_rows()
    assert reopened.keys() == host_ids | {group, marker}
    assert reopened[marker]["name"] == "Test marker" and reopened[marker]["parent_id"] == group
    assert_near(moved["matrix"], (await call("get_world_transform", id=marker, space="world"))["matrix"])
    assert_changed(before, await frame())
    await call("remove_world_object", id=group)
    assert before == await frame()

    assert (await call("list_animations", object_path="/rotor"))["animations"] == ["spin"]
    await call("play_animation", object_path="/rotor", name="spin")
    await call("set_animation_paused", object_path="/rotor", paused=True)
    state = await call("seek_animation", object_path="/rotor", time=.25)
    assert state["paused"] and state["time"] == .25
    assert_changed(before, await frame())
    await call("stop_animation", object_path="/rotor")
