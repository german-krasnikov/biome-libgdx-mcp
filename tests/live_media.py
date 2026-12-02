"""Exercise media tools against the rendered ModelInstance, ParticleEffect and Stage."""

import asyncio
import json
import math
import uuid


async def exercise(call):
    marker = "/world/marker"
    title = "/world/title"

    async def prop(path, name):
        return (await call("get_node_property", path=path, prop=name))["value"]

    recipe = f"live-media-{uuid.uuid4().hex}.material.json"
    material = await call("create_material", path=recipe)
    assert material["shader"] == "default"
    assert recipe in (await call("list_material_assets"))["paths"]
    assert (await call("list_model_materials", object_path=marker))["materials"][0]["slot"] == 0
    await call("assign_material", object_path=marker, material_path=recipe)
    await call("set_material_property", path=recipe, prop="diffuseColor", value=[0.1, 0.6, 0.3, 1])
    await call("set_material_property", path=recipe, prop="diffuseTexture", value="marker.png")
    assigned = await call("get_material", object_path=marker)
    assert assigned["path"] == recipe
    properties = {row["name"]: row for row in assigned["properties"]}
    assert math.isclose(properties["diffuseColor"]["value"][1], 0.6, abs_tol=0.001)
    assert properties["diffuseTexture"]["value"]["path"] == "marker.png"
    persisted = await call("read_file", path=f"assets/{recipe}")
    assert json.loads(persisted["content"])["properties"]["diffuseTexture"] == "marker.png"
    assert len((await call("list_material_properties", path=recipe))["properties"]) == 2
    await call("remove_material_property", path=recipe, prop="diffuseTexture")
    assert len((await call("get_material", object_path=marker))["properties"]) == 1

    assert (await call("list_animations", object_path=marker))["animations"] == ["turn", "tilt"]
    clip = await call("get_animation", object_path=marker, name="turn")
    assert clip["duration"] == 2 and clip["node_tracks"] == 1
    await call("set_animation_property", object_path=marker, name="turn", prop="loop_count", value=-1)
    await call("set_animation_property", object_path=marker, name="turn", prop="speed", value=0.5)
    playback = await call("play_animation", object_path=marker, name="turn", speed=3.0)
    assert playback["playback"]["speed"] == 1.5
    await call("set_animation_paused", object_path=marker, paused=True)
    state = await call("seek_animation", object_path=marker, time=0.5)
    assert state["paused"] and state["time"] == 0.5 and state["remaining_loops"] == -1
    await call("set_animation_paused", object_path=marker, paused=False)
    await asyncio.sleep(0.08)
    assert (await call("get_animation_state", object_path=marker))["time"] > 0.5
    blend = await call("crossfade_animation", object_path=marker, name="tilt", duration=0.2)
    assert blend["playback"]["transitioning"]
    assert not (await call("stop_animation", object_path=marker))["playing"]

    x = (await prop(marker, "position"))[0]
    track = await call("add_track", object_path=marker, track_type="real", target="x")
    track_id = track["id"]
    await call("set_keyframe", object_path=marker, track=track_id, time=0.0, value=x)
    await call("set_keyframe", object_path=marker, track=track_id, time=1.0, value=x + 64)
    assert len((await call("get_keyframes", object_path=marker, track=track_id))["keyframes"]) == 2
    assert (await call("list_tracks", object_path=marker))["tracks"][0]["id"] == track_id
    await call("seek_timeline", object_path=marker, time=0.5)
    assert (await prop(marker, "position"))[0] == x + 32
    await call("set_timeline_speed", object_path=marker, speed=2.0)
    await call("set_timeline_loop", object_path=marker, loop=True)
    await call("play_timeline", object_path=marker, from_time=0.2)
    assert (await call("get_timeline_state", object_path=marker))["playing"]
    assert not (await call("stop_timeline", object_path=marker))["playing"]
    await call("remove_keyframe", object_path=marker, track=track_id, time=1.0)
    await call("seek_timeline", object_path=marker, time=0.0)
    assert (await prop(marker, "position"))[0] == x
    await call("remove_track", object_path=marker, track=track_id)

    bound = await call("get_particle_system", object_path=marker)
    assert [row["name"] for row in bound["emitters"]] == ["glow", "sparks"]
    assert len((await call("list_particle_emitters", object_path=marker))["emitters"]) == 2
    await call("set_particle_property", object_path=marker, prop="emission_rate", value=40)
    result = await call("set_particle_emitter_property", object_path=marker, emitter=1, prop="life_ms", value=[350, 500])
    assert result["emitters"][1]["life_ms"] == [350, 500]
    await call("set_particle_position", object_path=marker, x=350.0, y=210.0)
    await call("play_particles", object_path=marker)
    await call("set_particles_paused", object_path=marker, paused=True)
    burst = await call("emit_particles", object_path=marker, emitter=1, count=9)
    assert burst["emitted"] == 9
    capture = await call("screenshot_game")
    assert capture["width"] > 0 and capture["mime_type"] == "image/png"
    result = await call("stop_particles", object_path=marker)
    assert all(row["allow_completion"] for row in result["emitters"])
    assert (await call("clear_particles", object_path=marker))["active_count"] == 0

    assert "pulse" in {row["name"] for row in (await call("list_signals", node_path=marker))["signals"]}
    assert "rotate_title" in (await call("list_signal_callbacks", node_path=title))["callbacks"]
    connection = {"source": marker, "signal": "pulse", "target": title, "method": "rotate_title"}
    baseline = await prop(title, "rotation")
    assert (await call("connect_signal", **connection))["connected"]
    assert not (await call("connect_signal", **connection))["connected"]
    assert len((await call("get_connections", node_path=marker, signal="pulse"))["connections"]) == 1
    await call("emit_signal", node_path=marker, signal="pulse")
    assert await prop(title, "rotation") == baseline + 6
    assert (await call("disconnect_signal", **connection))["disconnected"]
    await call("emit_signal", node_path=marker, signal="pulse")
    assert await prop(title, "rotation") == baseline + 6
    reset = await call("add_track", object_path=marker, track_type="real", target=f"{title}#rotation")
    await call("set_keyframe", object_path=marker, track=reset["id"], time=0.0, value=baseline)
    await call("seek_timeline", object_path=marker, time=0.0)
    assert await prop(title, "rotation") == baseline
    await call("remove_track", object_path=marker, track=reset["id"])
