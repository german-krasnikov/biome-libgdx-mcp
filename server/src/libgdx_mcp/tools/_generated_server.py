# Generated from the Biome TOOL catalogs. Do not edit.
from typing import Annotated

from fastmcp.tools import ToolResult
from mcp_types import ToolAnnotations
from pydantic import Field, JsonValue, StrictBool, StrictFloat, StrictInt, StrictStr

from .runtime import call_editor


def register_host(mcp, bridge) -> None:
    @mcp.tool(
        description='Check the live libGDX bridge, project and Stage readiness.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_editor_status() -> ToolResult:
        return await call_editor(bridge, 'get_editor_status', {})

    @mcp.tool(
        description='Inspect the active libGDX graphics backend, dimensions, renderer and preview state.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_runtime_info() -> ToolResult:
        return await call_editor(bridge, 'get_runtime_info', {})

    @mcp.tool(
        description="List the project's asset files and report their libGDX loading state.",
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_assets(*, path: Annotated[StrictStr, Field(description='Asset folder relative to the project root')] = 'assets', filter_pattern: Annotated[StrictStr, Field(description='Optional filename glob')] = '') -> ToolResult:
        return await call_editor(bridge, 'list_assets', {'path': path, 'filter_pattern': filter_pattern})

    @mcp.tool(
        description='Inspect a project asset and its current libGDX texture metadata.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_asset_info(*, path: Annotated[StrictStr, Field(description='Project asset path such as assets/marker.png')]) -> ToolResult:
        return await call_editor(bridge, 'get_asset_info', {'path': path})

    @mcp.tool(
        description='Load a project PNG or JPEG as a libGDX Texture and acquire one reference.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def load_asset(*, path: Annotated[StrictStr, Field(description='Project asset path such as assets/marker.png')]) -> ToolResult:
        return await call_editor(bridge, 'load_asset', {'path': path})

    @mcp.tool(
        description='Release one bridge-held libGDX Texture reference.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def unload_asset(*, path: Annotated[StrictStr, Field(description='Path of a loaded project texture')]) -> ToolResult:
        return await call_editor(bridge, 'unload_asset', {'path': path})

    @mcp.tool(
        description='Read recent entries from the libGDX application logger.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_console_logs(*, count: Annotated[StrictInt, Field(description='Maximum number of entries, from 1 to 256', ge=-2147483648, le=2147483647)] = 50, level: Annotated[StrictStr, Field(description='all, info, error or debug')] = 'all') -> ToolResult:
        return await call_editor(bridge, 'get_console_logs', {'count': count, 'level': level})

    @mcp.tool(
        description='Capture the current position in the libGDX application log.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def mark_console() -> ToolResult:
        return await call_editor(bridge, 'mark_console', {})

    @mcp.tool(
        description='Read libGDX application log entries newer than a mark.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_console_logs_since(*, mark_id: Annotated[StrictStr, Field(description='A mark returned by mark_console')]) -> ToolResult:
        return await call_editor(bridge, 'get_console_logs_since', {'mark_id': mark_id})

    @mcp.tool(
        description='Start or resume the simulation in the bound libGDX application.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def enter_play_mode() -> ToolResult:
        return await call_editor(bridge, 'enter_play_mode', {})

    @mcp.tool(
        description="Stop the bound libGDX application's simulation.",
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def exit_play_mode() -> ToolResult:
        return await call_editor(bridge, 'exit_play_mode', {})

    @mcp.tool(
        description='Read current simulation state.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_play_state() -> ToolResult:
        return await call_editor(bridge, 'get_play_state', {})

    @mcp.tool(
        description='Check whether the bound application is simulating.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def is_playing() -> ToolResult:
        return await call_editor(bridge, 'is_playing', {})

    @mcp.tool(
        description="Pause the bound libGDX application's running simulation.",
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def pause_play_mode() -> ToolResult:
        return await call_editor(bridge, 'pause_play_mode', {})

    @mcp.tool(
        description='Capture the painted Stage framebuffer as a base64-encoded PNG.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def screenshot(*, camera: Annotated[StrictStr, Field(description='Use scene for the active Stage camera')] = 'scene') -> ToolResult:
        return await call_editor(bridge, 'screenshot', {'camera': camera})

    @mcp.tool(
        description='Capture the current game view of the same libGDX framebuffer.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def screenshot_game(*, camera: Annotated[StrictStr, Field(description='Use game for the active game view')] = 'game') -> ToolResult:
        return await call_editor(bridge, 'screenshot_game', {'camera': camera})

    @mcp.tool(
        description='Read a project-relative UTF-8 text file up to 128 KiB.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def read_file(*, path: Annotated[StrictStr, Field(description='Project-relative file path')]) -> ToolResult:
        return await call_editor(bridge, 'read_file', {'path': path})

    @mcp.tool(
        description='Write a project asset text file atomically.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def write_file(*, path: Annotated[StrictStr, Field(description='Project-relative .txt, .json, .md, or .csv path within assets')], content: Annotated[StrictStr, Field(description='UTF-8 text up to 128 KiB')]) -> ToolResult:
        return await call_editor(bridge, 'write_file', {'path': path, 'content': content})

    @mcp.tool(
        description='List direct children of a visible project directory.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_dir(*, path: Annotated[StrictStr, Field(description='Project-relative directory')] = '.') -> ToolResult:
        return await call_editor(bridge, 'list_dir', {'path': path})

    @mcp.tool(
        description='Search visible project files by filename glob.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def search_files(*, pattern: Annotated[StrictStr, Field(description='Filename glob')], in_path: Annotated[StrictStr, Field(description='Project-relative directory to search')] = '.') -> ToolResult:
        return await call_editor(bridge, 'search_files', {'pattern': pattern, 'in_path': in_path})

    @mcp.tool(
        description='Read a supported libGDX application setting.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_project_setting(*, key: Annotated[StrictStr, Field(description='window.title, graphics.continuous_rendering, graphics.width, or graphics.height')], default: Annotated[JsonValue, Field(description='Value returned for an unknown setting')] = None) -> ToolResult:
        return await call_editor(bridge, 'get_project_setting', {'key': key, 'default': default})

    @mcp.tool(
        description='Persist and apply a supported libGDX application setting.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_project_setting(*, key: Annotated[StrictStr, Field(description='window.title or graphics.continuous_rendering')], value: Annotated[JsonValue, Field(description='Text for the window title, or Boolean for continuous rendering')]) -> ToolResult:
        return await call_editor(bridge, 'set_project_setting', {'key': key, 'value': value})

    @mcp.tool(
        description='Read errors reported by the last javac diagnostics pass.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_compile_errors() -> ToolResult:
        return await call_editor(bridge, 'get_compile_errors', {})

    @mcp.tool(
        description='Read whether the Java diagnostics pass is currently compiling.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def is_compiling() -> ToolResult:
        return await call_editor(bridge, 'is_compiling', {})

    @mcp.tool(
        description='Wait for a compile-only javac diagnostics pass over src/main/java.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def sync_compilation(*, timeout: Annotated[StrictFloat, Field(description='Maximum seconds to wait, between 0 and 300')] = 60.0) -> ToolResult:
        return await call_editor(bridge, 'sync_compilation', {'timeout': timeout})


def register_media(mcp, bridge) -> None:
    @mcp.tool(
        description='Create a project material recipe for the libGDX DefaultShader.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def create_material(*, path: Annotated[StrictStr, Field(description='Assets-relative path ending in .material.json')], shader: Annotated[StrictStr, Field(description='The libGDX shader adapter, currently default')] = 'default') -> ToolResult:
        return await call_editor(bridge, 'create_material', {'path': path, 'shader': shader})

    @mcp.tool(
        description='Read a material recipe or inspect a live ModelInstance material slot.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_material(*, path: Annotated[StrictStr, Field(description='Assets-relative material recipe path, or empty for a model slot')] = '', object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path for a bound model')] = '', slot: Annotated[StrictInt, Field(description='Zero-based index in ModelInstance.materials', ge=-2147483648, le=2147483647)] = 0) -> ToolResult:
        return await call_editor(bridge, 'get_material', {'path': path, 'object_path': object_path, 'slot': slot})

    @mcp.tool(
        description='Set a libGDX material attribute in a recipe and refresh assigned model slots.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_material_property(*, path: Annotated[StrictStr, Field(description='Assets-relative material recipe path')], prop: Annotated[StrictStr, Field(description='Attribute such as diffuseColor, shininess, opacity or diffuseTexture')], value: Annotated[JsonValue, Field(description='JSON attribute value, with four normalized components for colors')]) -> ToolResult:
        return await call_editor(bridge, 'set_material_property', {'path': path, 'prop': prop, 'value': value})

    @mcp.tool(
        description='Apply a recipe to a live ModelInstance material slot.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def assign_material(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path for a bound model')], material_path: Annotated[StrictStr, Field(description='Assets-relative material recipe path')], slot: Annotated[StrictInt, Field(description='Zero-based index in ModelInstance.materials', ge=-2147483648, le=2147483647)] = 0) -> ToolResult:
        return await call_editor(bridge, 'assign_material', {'object_path': object_path, 'material_path': material_path, 'slot': slot})

    @mcp.tool(
        description='List attributes configured in a material recipe.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_material_properties(*, path: Annotated[StrictStr, Field(description='Assets-relative material recipe path')]) -> ToolResult:
        return await call_editor(bridge, 'list_material_properties', {'path': path})

    @mcp.tool(
        description='List native animations attached to a live ModelInstance.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_animations(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'list_animations', {'object_path': object_path})

    @mcp.tool(
        description='Inspect a native model animation and current controller state.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_animation(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], name: Annotated[StrictStr, Field(description='Native ModelInstance animation identifier')]) -> ToolResult:
        return await call_editor(bridge, 'get_animation', {'object_path': object_path, 'name': name})

    @mcp.tool(
        description='Play a native model animation using the bound AnimationController.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def play_animation(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], name: Annotated[StrictStr, Field(description='Native ModelInstance animation identifier')], speed: Annotated[StrictFloat, Field(description='Playback speed multiplier')] = 1.0) -> ToolResult:
        return await call_editor(bridge, 'play_animation', {'object_path': object_path, 'name': name, 'speed': speed})

    @mcp.tool(
        description='Stop a bound model animation and recalculate the base pose.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def stop_animation(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'stop_animation', {'object_path': object_path})

    @mcp.tool(
        description='Set clip speed or loop_count on a live model binding.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_animation_property(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], name: Annotated[StrictStr, Field(description='Native ModelInstance animation identifier')], prop: Annotated[StrictStr, Field(description='speed or loop_count, with -1 for continuous playback')], value: Annotated[JsonValue, Field(description='JSON property value')]) -> ToolResult:
        return await call_editor(bridge, 'set_animation_property', {'object_path': object_path, 'name': name, 'prop': prop, 'value': value})

    @mcp.tool(
        description='Inspect a bound libGDX ParticleEffect and its emitters.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_particle_system(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'get_particle_system', {'object_path': object_path})

    @mcp.tool(
        description='Edit a native property on the first bound particle emitter.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_particle_property(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], prop: Annotated[StrictStr, Field(description='continuous, additive, attached, min_count, max_count, duration_ms, emission_rate or life_ms')], value: Annotated[JsonValue, Field(description='Boolean, count, scalar or two-element range according to the property')]) -> ToolResult:
        return await call_editor(bridge, 'set_particle_property', {'object_path': object_path, 'prop': prop, 'value': value})

    @mcp.tool(
        description='Restart the live ParticleEffect and update it during game frames.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def play_particles(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'play_particles', {'object_path': object_path})

    @mcp.tool(
        description='Allow the native emitters to complete while existing particles fade.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def stop_particles(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'stop_particles', {'object_path': object_path})

    @mcp.tool(
        description='List runtime keyframe tracks on a live actor.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_tracks(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'list_tracks', {'object_path': object_path})

    @mcp.tool(
        description='Create a typed runtime track targeting a live Scene2D actor or model.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def add_track(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], track_type: Annotated[StrictStr, Field(description='real, vector2, vector3 or color')], target: Annotated[StrictStr, Field(description='x, y, rotation, alpha, position, scale, color, or model_position, optionally prefixed with actorPath#')]) -> ToolResult:
        return await call_editor(bridge, 'add_track', {'object_path': object_path, 'track_type': track_type, 'target': target})

    @mcp.tool(
        description='Insert or replace a keyframe on a runtime track.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_keyframe(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], track: Annotated[StrictStr, Field(description='Track ID from list_tracks')], time: Annotated[StrictFloat, Field(description='Time in seconds')], value: Annotated[JsonValue, Field(description='Numeric scalar or vector matching the track type')]) -> ToolResult:
        return await call_editor(bridge, 'set_keyframe', {'object_path': object_path, 'track': track, 'time': time, 'value': value})

    @mcp.tool(
        description='Read the ordered keyframes on a runtime track.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_keyframes(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], track: Annotated[StrictStr, Field(description='Track ID from list_tracks')]) -> ToolResult:
        return await call_editor(bridge, 'get_keyframes', {'object_path': object_path, 'track': track})

    @mcp.tool(
        description='Remove a runtime keyframe track from an actor.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def remove_track(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], track: Annotated[StrictStr, Field(description='Track ID from list_tracks')]) -> ToolResult:
        return await call_editor(bridge, 'remove_track', {'object_path': object_path, 'track': track})

    @mcp.tool(
        description='Play tracks against their live targets from a specified time.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def play_timeline(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], from_time: Annotated[StrictFloat, Field(description='Start time in seconds')] = 0.0) -> ToolResult:
        return await call_editor(bridge, 'play_timeline', {'object_path': object_path, 'from_time': from_time})

    @mcp.tool(
        description='Stop runtime timeline playback at its current time.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def stop_timeline(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'stop_timeline', {'object_path': object_path})

    @mcp.tool(
        description='List native Scene2D change and click signals plus application-declared signals.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_signals(*, node_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'list_signals', {'node_path': node_path})

    @mcp.tool(
        description='Install a Scene2D listener that invokes a registered application callback.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def connect_signal(*, source: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], signal: Annotated[StrictStr, Field(description='Event name from list_signals')], target: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], method: Annotated[StrictStr, Field(description='Callback name from list_signal_callbacks')]) -> ToolResult:
        return await call_editor(bridge, 'connect_signal', {'source': source, 'signal': signal, 'target': target, 'method': method})

    @mcp.tool(
        description='Remove a registered Scene2D signal listener.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def disconnect_signal(*, source: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], signal: Annotated[StrictStr, Field(description='Event name from list_signals')], target: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], method: Annotated[StrictStr, Field(description='Registered application callback name')]) -> ToolResult:
        return await call_editor(bridge, 'disconnect_signal', {'source': source, 'signal': signal, 'target': target, 'method': method})

    @mcp.tool(
        description='List runtime Scene2D listeners registered through the media domain.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_connections(*, node_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], signal: Annotated[StrictStr, Field(description='Event name from list_signals')]) -> ToolResult:
        return await call_editor(bridge, 'get_connections', {'node_path': node_path, 'signal': signal})

    @mcp.tool(
        description='Remove an attribute from the recipe and refresh assigned slots.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def remove_material_property(*, path: Annotated[StrictStr, Field(description='Assets-relative material recipe path')], prop: Annotated[StrictStr, Field(description='Configured attribute name')]) -> ToolResult:
        return await call_editor(bridge, 'remove_material_property', {'path': path, 'prop': prop})

    @mcp.tool(
        description='Inspect all native material slots on a bound model.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_model_materials(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'list_model_materials', {'object_path': object_path})

    @mcp.tool(
        description='List project material recipes under the assets root.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_material_assets() -> ToolResult:
        return await call_editor(bridge, 'list_material_assets', {})

    @mcp.tool(
        description='Read the live model AnimationController state.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_animation_state(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'get_animation_state', {'object_path': object_path})

    @mcp.tool(
        description='Pause or resume the current model animation.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_animation_paused(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], paused: Annotated[StrictBool, Field(description='Whether the controller is paused')]) -> ToolResult:
        return await call_editor(bridge, 'set_animation_paused', {'object_path': object_path, 'paused': paused})

    @mcp.tool(
        description='Sample the current native model animation at a precise time.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def seek_animation(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], time: Annotated[StrictFloat, Field(description='Time in seconds')]) -> ToolResult:
        return await call_editor(bridge, 'seek_animation', {'object_path': object_path, 'time': time})

    @mcp.tool(
        description='Blend from the current clip to another native model animation.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def crossfade_animation(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], name: Annotated[StrictStr, Field(description='Native ModelInstance animation identifier')], duration: Annotated[StrictFloat, Field(description='Crossfade duration in seconds')], speed: Annotated[StrictFloat, Field(description='Playback speed multiplier')] = 1.0) -> ToolResult:
        return await call_editor(bridge, 'crossfade_animation', {'object_path': object_path, 'name': name, 'duration': duration, 'speed': speed})

    @mcp.tool(
        description='List native emitters and inspect their configured ranges and playback counts.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_particle_emitters(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'list_particle_emitters', {'object_path': object_path})

    @mcp.tool(
        description='Stop the effect immediately and clear all active native particles.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def clear_particles(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'clear_particles', {'object_path': object_path})

    @mcp.tool(
        description='Pause or resume native particle simulation updates.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_particles_paused(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], paused: Annotated[StrictBool, Field(description='Whether particle simulation is paused')]) -> ToolResult:
        return await call_editor(bridge, 'set_particles_paused', {'object_path': object_path, 'paused': paused})

    @mcp.tool(
        description='Set a bound effect position in application drawing coordinates.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_particle_position(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], x: Annotated[StrictFloat, Field(description='Horizontal position')], y: Annotated[StrictFloat, Field(description='Vertical position')]) -> ToolResult:
        return await call_editor(bridge, 'set_particle_position', {'object_path': object_path, 'x': x, 'y': y})

    @mcp.tool(
        description='Emit a burst from one native emitter in a running ParticleEffect.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def emit_particles(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], count: Annotated[StrictInt, Field(description='Requested burst size, limited by available emitter capacity', ge=-2147483648, le=2147483647)], emitter: Annotated[StrictInt, Field(description='Zero-based index of the native emitter', ge=-2147483648, le=2147483647)] = 0) -> ToolResult:
        return await call_editor(bridge, 'emit_particles', {'object_path': object_path, 'count': count, 'emitter': emitter})

    @mcp.tool(
        description='Edit one native emitter property by emitter index.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_particle_emitter_property(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], prop: Annotated[StrictStr, Field(description='Property name from set_particle_property')], value: Annotated[JsonValue, Field(description='Typed value for the emitter property')], emitter: Annotated[StrictInt, Field(description='Zero-based index of the native emitter', ge=-2147483648, le=2147483647)] = 0) -> ToolResult:
        return await call_editor(bridge, 'set_particle_emitter_property', {'object_path': object_path, 'prop': prop, 'value': value, 'emitter': emitter})

    @mcp.tool(
        description='Remove a keyframe at the specified time.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def remove_keyframe(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], track: Annotated[StrictStr, Field(description='Track ID from list_tracks')], time: Annotated[StrictFloat, Field(description='Time in seconds')]) -> ToolResult:
        return await call_editor(bridge, 'remove_keyframe', {'object_path': object_path, 'track': track, 'time': time})

    @mcp.tool(
        description='Sample runtime tracks on their live targets at a specified time.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def seek_timeline(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], time: Annotated[StrictFloat, Field(description='Time in seconds')]) -> ToolResult:
        return await call_editor(bridge, 'seek_timeline', {'object_path': object_path, 'time': time})

    @mcp.tool(
        description='Read runtime timeline playhead, duration and playback settings.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_timeline_state(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'get_timeline_state', {'object_path': object_path})

    @mcp.tool(
        description='Set whether the runtime playhead loops at the end.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_timeline_loop(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], loop: Annotated[StrictBool, Field(description='Whether the timeline loops')]) -> ToolResult:
        return await call_editor(bridge, 'set_timeline_loop', {'object_path': object_path, 'loop': loop})

    @mcp.tool(
        description='Set a positive runtime timeline playback multiplier.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_timeline_speed(*, object_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], speed: Annotated[StrictFloat, Field(description='Positive playback multiplier')]) -> ToolResult:
        return await call_editor(bridge, 'set_timeline_speed', {'object_path': object_path, 'speed': speed})

    @mcp.tool(
        description='List callbacks explicitly registered by the application for an actor.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_signal_callbacks(*, node_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'list_signal_callbacks', {'node_path': node_path})

    @mcp.tool(
        description='Fire a change or declared application signal through Scene2D.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def emit_signal(*, node_path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], signal: Annotated[StrictStr, Field(description='A dispatchable name from list_signals')]) -> ToolResult:
        return await call_editor(bridge, 'emit_signal', {'node_path': node_path, 'signal': signal})


def register_scene(mcp, bridge) -> None:
    @mcp.tool(
        description='Read the live Stage root and Actor hierarchy.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_scene_tree(*, depth: Annotated[StrictInt, Field(description='Maximum depth from the selected root, or -1 for up to 64 levels', ge=-2147483648, le=2147483647)] = -1, format: Annotated[StrictStr, Field(description='json for structured actors, text for an indented tree, summary for counts and truncation')] = 'json', root_id: Annotated[StrictStr, Field(description='Stable actor ID or Stage path, or empty for the Stage root')] = '', max_nodes: Annotated[StrictInt, Field(description='Maximum rows (1-1000), or -1 for the format default', ge=-2147483648, le=2147483647)] = -1, include_ids: Annotated[StrictBool, Field(description='Include stable actor IDs in the compact text')] = False) -> ToolResult:
        return await call_editor(bridge, 'get_scene_tree', {'depth': depth, 'format': format, 'root_id': root_id, 'max_nodes': max_nodes, 'include_ids': include_ids})

    @mcp.tool(
        description='Find Stage actors whose names match a glob.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def find_nodes(*, pattern: Annotated[StrictStr, Field(description='Actor name glob using * and ?')]) -> ToolResult:
        return await call_editor(bridge, 'find_nodes', {'pattern': pattern})

    @mcp.tool(
        description='Add a managed Actor or Group to the live Stage.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def create_node(*, node_type: Annotated[StrictStr, Field(description='Actor or Group')], name: Annotated[StrictStr, Field(description='Name of the new actor')], parent_path: Annotated[StrictStr, Field(description='Managed Group ID or stage path, with / for the root')] = '/') -> ToolResult:
        return await call_editor(bridge, 'create_node', {'node_type': node_type, 'name': name, 'parent_path': parent_path})

    @mcp.tool(
        description='Detach a managed actor from its parent Group.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def delete_node(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'delete_node', {'path': path})

    @mcp.tool(
        description='Instantiate a managed Scene2D document as a Group inside the Stage.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def instance_scene(*, path: Annotated[StrictStr, Field(description='Project-relative .scene2d.json path')], parent_path: Annotated[StrictStr, Field(description='Managed Group ID or stage path, with / for the root')] = '/') -> ToolResult:
        return await call_editor(bridge, 'instance_scene', {'path': path, 'parent_path': parent_path})

    @mcp.tool(
        description='Replace managed Stage content with a project Scene2D document.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def open_scene(*, path: Annotated[StrictStr, Field(description='Project-relative .scene2d.json path')]) -> ToolResult:
        return await call_editor(bridge, 'open_scene', {'path': path})

    @mcp.tool(
        description='Persist managed Stage content as a project Scene2D document.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def save_scene(*, path: Annotated[StrictStr, Field(description='Project-relative .scene2d.json path, or empty to use the open path')] = '') -> ToolResult:
        return await call_editor(bridge, 'save_scene', {'path': path})

    @mcp.tool(
        description="Set an actor's name.",
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def rename_node(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], new_name: Annotated[StrictStr, Field(description='Desired Actor name')]) -> ToolResult:
        return await call_editor(bridge, 'rename_node', {'path': path, 'new_name': new_name})

    @mcp.tool(
        description='Move a managed actor, retaining its local transform.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def reparent_node(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], new_parent: Annotated[StrictStr, Field(description='Managed Group ID or stage path, with / for the root')]) -> ToolResult:
        return await call_editor(bridge, 'reparent_node', {'path': path, 'new_parent': new_parent})

    @mcp.tool(
        description='Copy a plain Actor or Group subtree into managed Stage content.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def duplicate_node(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], new_name: Annotated[StrictStr, Field(description='New name, or empty to keep the current name')] = '') -> ToolResult:
        return await call_editor(bridge, 'duplicate_node', {'path': path, 'new_name': new_name})

    @mcp.tool(
        description="Inspect an actor's hierarchy, properties and Stage attachment.",
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def describe_node(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'describe_node', {'path': path})

    @mcp.tool(
        description='Invoke an allowlisted Scene2D query on an Actor.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def call_method(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], method: Annotated[StrictStr, Field(description='getZIndex, isVisible, hasParent, or isDescendantOf')], target_path: Annotated[StrictStr, Field(description='Ancestor actor ID or path for isDescendantOf')] = '') -> ToolResult:
        return await call_editor(bridge, 'call_method', {'path': path, 'method': method, 'target_path': target_path})

    @mcp.tool(
        description='Read the exact stage path for an actor ID.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_node_path(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'get_node_path', {'path': path})

    @mcp.tool(
        description='Resolve a stage path to an actor ID.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def resolve_node_path(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'resolve_node_path', {'path': path})

    @mcp.tool(
        description='List ancestor Groups starting with the immediate parent.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_node_ancestors(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'get_node_ancestors', {'path': path})

    @mcp.tool(
        description='List the direct children of an actor in draw order.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_node_children(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], page_size: Annotated[StrictInt, Field(description='Return 1 to 200 children per page, or -1 for the full listing', ge=-2147483648, le=2147483647)] = -1, cursor: Annotated[StrictStr, Field(description='Next cursor from the previous page. Restart without it if child order changes.')] = '') -> ToolResult:
        return await call_editor(bridge, 'get_node_children', {'path': path, 'page_size': page_size, 'cursor': cursor})

    @mcp.tool(
        description='List descendants in hierarchy order.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_node_descendants(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], depth: Annotated[StrictInt, Field(description='Maximum depth from this actor, or -1 for all', ge=-2147483648, le=2147483647)] = -1) -> ToolResult:
        return await call_editor(bridge, 'get_node_descendants', {'path': path, 'depth': depth})

    @mcp.tool(
        description='Find actors with an exact runtime class name.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def find_nodes_by_type(*, class_name: Annotated[StrictStr, Field(description='Simple or qualified Java class name')]) -> ToolResult:
        return await call_editor(bridge, 'find_nodes_by_type', {'class_name': class_name})

    @mcp.tool(
        description='Count actors, groups, depth and runtime actor classes.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_scene_statistics() -> ToolResult:
        return await call_editor(bridge, 'get_scene_statistics', {})

    @mcp.tool(
        description='Hash the current stage snapshot.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_scene_fingerprint() -> ToolResult:
        return await call_editor(bridge, 'get_scene_fingerprint', {})

    @mcp.tool(
        description='Capture hierarchy and Actor properties for later comparison.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def capture_scene_snapshot() -> ToolResult:
        return await call_editor(bridge, 'capture_scene_snapshot', {})

    @mcp.tool(
        description='Compare a captured snapshot with the live Stage.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def diff_scene_snapshot(*, snapshot: Annotated[dict[str, JsonValue], Field(description='Object returned by capture_scene_snapshot')]) -> ToolResult:
        return await call_editor(bridge, 'diff_scene_snapshot', {'snapshot': snapshot})

    @mcp.tool(
        description='Hit-test a point through Stage.hit.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def hit_test(*, point: Annotated[list[JsonValue], Field(description='Two coordinates ordered X and Y')], touchable: Annotated[StrictBool, Field(description='Limit hits to touchable actors')] = True) -> ToolResult:
        return await call_editor(bridge, 'hit_test', {'point': point, 'touchable': touchable})

    @mcp.tool(
        description="Set an actor's native position in sibling draw order.",
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_node_z_index(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], index: Annotated[StrictInt, Field(description='Zero-based sibling index', ge=-2147483648, le=2147483647)]) -> ToolResult:
        return await call_editor(bridge, 'set_node_z_index', {'path': path, 'index': index})

    @mcp.tool(
        description="Set an actor's own visibility.",
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_node_visible(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], visible: Annotated[StrictBool, Field(description='Desired visibility')]) -> ToolResult:
        return await call_editor(bridge, 'set_node_visible', {'path': path, 'visible': visible})

    @mcp.tool(
        description='Read native Stage keyboard and scroll focus.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_stage_focus() -> ToolResult:
        return await call_editor(bridge, 'get_stage_focus', {})

    @mcp.tool(
        description='Read the active managed scene document path and dirty state.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_scene_info() -> ToolResult:
        return await call_editor(bridge, 'get_scene_info', {})

    @mcp.tool(
        description='Read allowlisted native Actor properties.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_node_properties(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'get_node_properties', {'path': path})

    @mcp.tool(
        description='Set one allowlisted property through its Scene2D setter.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_node_property(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], prop: Annotated[StrictStr, Field(description='Allowlisted Actor property')], value: Annotated[JsonValue, Field(description='JSON value for the property')]) -> ToolResult:
        return await call_editor(bridge, 'set_node_property', {'path': path, 'prop': prop, 'value': value})

    @mcp.tool(
        description='Read a single allowlisted Actor property.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_node_property(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], prop: Annotated[StrictStr, Field(description='Allowlisted Actor property')]) -> ToolResult:
        return await call_editor(bridge, 'get_node_property', {'path': path, 'prop': prop})

    @mcp.tool(
        description='Return local position, rotation in degrees, scale and origin.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_local_transform(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'get_local_transform', {'path': path})

    @mcp.tool(
        description='Return local transforms and the actual Stage-space basis vectors.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_spatial_context(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'get_spatial_context', {'path': path})

    @mcp.tool(
        description='Set any supplied local transform fields.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_transform(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], transform: Annotated[dict[str, JsonValue], Field(description='Fields position and scale take XY arrays and rotation takes degrees')]) -> ToolResult:
        return await call_editor(bridge, 'set_transform', {'path': path, 'transform': transform})

    @mcp.tool(
        description='Reset local position, scale and rotation.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def reset_node_transform(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'reset_node_transform', {'path': path})

    @mcp.tool(
        description='Convert a Stage point to actor-local coordinates.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def transform_point_to_local(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], point: Annotated[list[JsonValue], Field(description='Two coordinates ordered X and Y')]) -> ToolResult:
        return await call_editor(bridge, 'transform_point_to_local', {'path': path, 'point': point})

    @mcp.tool(
        description='Convert an actor-local point to Stage coordinates.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def transform_point_to_world(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], point: Annotated[list[JsonValue], Field(description='Two coordinates ordered X and Y')]) -> ToolResult:
        return await call_editor(bridge, 'transform_point_to_world', {'path': path, 'point': point})

    @mcp.tool(
        description='Count missing project asset references registered by the host.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def validate_references() -> ToolResult:
        return await call_editor(bridge, 'validate_references', {})

    @mcp.tool(
        description='Scan actors for hierarchy, geometry and reference issues.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def scan_scene() -> ToolResult:
        return await call_editor(bridge, 'scan_scene', {})

    @mcp.tool(
        description='Check registered asset references and the latest host compilation status.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def verify_after_change() -> ToolResult:
        return await call_editor(bridge, 'verify_after_change', {})

    @mcp.tool(
        description='Check whether an actor ID or stage path resolves.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def verify_node_exists(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'verify_node_exists', {'path': path})

    @mcp.tool(
        description='Evaluate named Actor property assertions against the live Stage.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def verify_scene_contract(*, contract: Annotated[dict[str, JsonValue], Field(description='Map from test name to {path, expectation}, expected fields are Actor properties or exists')]) -> ToolResult:
        return await call_editor(bridge, 'verify_scene_contract', {'contract': contract})

    @mcp.tool(
        description='Run built-in or named Scene2D assertions and retain the result.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def run_tests(*, contract: Annotated[JsonValue, Field(description='Optional map from test name to {path, expectation}. Null runs built-in Stage checks.')] = None, filter: Annotated[StrictStr, Field(description='Include test names containing this text')] = '', mode: Annotated[StrictStr, Field(description='editor or runtime')] = 'editor') -> ToolResult:
        return await call_editor(bridge, 'run_tests', {'contract': contract, 'filter': filter, 'mode': mode})

    @mcp.tool(
        description='Read a retained scene test run.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_test_run(*, run_id: Annotated[StrictStr, Field(description='Return value from run_tests')]) -> ToolResult:
        return await call_editor(bridge, 'get_test_run', {'run_id': run_id})

    @mcp.tool(
        description='List recent scene test runs in execution order.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_scene_test_runs() -> ToolResult:
        return await call_editor(bridge, 'list_scene_test_runs', {})

    @mcp.tool(
        description='Reverse the most recent managed Stage edit.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def undo() -> ToolResult:
        return await call_editor(bridge, 'undo', {})

    @mcp.tool(
        description='Reapply the most recently undone Stage edit.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def redo() -> ToolResult:
        return await call_editor(bridge, 'redo', {})

    @mcp.tool(
        description="Read the bridge's current Actor selection.",
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_selection() -> ToolResult:
        return await call_editor(bridge, 'get_selection', {})

    @mcp.tool(
        description='Select a live actor by ID or exact stage path.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def select_node(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'select_node', {'path': path})

    @mcp.tool(
        description="Clear the bridge's Actor selection.",
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def clear_selection() -> ToolResult:
        return await call_editor(bridge, 'clear_selection', {})

    @mcp.tool(
        description='Describe an allowlisted Scene2D class and its properties.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def describe_class(*, class_name: Annotated[StrictStr, Field(description='Actor, Group, Image or Label')]) -> ToolResult:
        return await call_editor(bridge, 'describe_class', {'class_name': class_name})

    @mcp.tool(
        description='Run Stage queries and Actor property edits as one transaction.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def execute_batch(*, commands: Annotated[list[JsonValue], Field(description='Up to 64 objects with cmd and args. Supports reads, property setters and sibling order changes.')]) -> ToolResult:
        return await call_editor(bridge, 'execute_batch', {'commands': commands})

    @mcp.tool(
        description='Attach a native Scene2D action that advances through Stage.act.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def add_actor_action(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')], action: Annotated[StrictStr, Field(description='move_to, scale_to, rotate_to or fade_to')], value: Annotated[JsonValue, Field(description='XY array for move_to or scale_to, degrees for rotate_to or alpha for fade_to')], duration: Annotated[StrictFloat, Field(description='Action duration in seconds')]) -> ToolResult:
        return await call_editor(bridge, 'add_actor_action', {'path': path, 'action': action, 'value': value, 'duration': duration})

    @mcp.tool(
        description='List actions currently attached to the actor.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_actor_actions(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'get_actor_actions', {'path': path})

    @mcp.tool(
        description='Remove all attached actions from a managed actor.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def clear_actor_actions(*, path: Annotated[StrictStr, Field(description='Actor ID or exact stage path')]) -> ToolResult:
        return await call_editor(bridge, 'clear_actor_actions', {'path': path})


def register_settings(mcp, bridge) -> None:
    @mcp.tool(
        description='Read the configured and active project MCP bridge ports.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_mcp_port() -> ToolResult:
        return await call_editor(bridge, 'get_mcp_port', {})

    @mcp.tool(
        description='Persist the port for the next libGDX bridge restart.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_mcp_port(*, port: Annotated[StrictInt, Field(description='TCP port or 0 for automatic allocation', ge=-2147483648, le=2147483647)]) -> ToolResult:
        return await call_editor(bridge, 'set_mcp_port', {'port': port})

    @mcp.tool(
        description='Read the project MCP tool access level.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_mcp_security_level() -> ToolResult:
        return await call_editor(bridge, 'get_mcp_security_level', {})

    @mcp.tool(
        description='Set the project MCP tool access level.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_mcp_security_level(*, level: Annotated[StrictStr, Field(description='Strict, Standard or AllowAll')]) -> ToolResult:
        return await call_editor(bridge, 'set_mcp_security_level', {'level': level})

    @mcp.tool(
        description='Read effective access for a libGDX MCP tool.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def is_mcp_tool_enabled(*, tool_name: Annotated[StrictStr, Field(description='Name of a libGDX MCP tool')]) -> ToolResult:
        return await call_editor(bridge, 'is_mcp_tool_enabled', {'tool_name': tool_name})

    @mcp.tool(
        description='Set a project MCP tool enable override.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_mcp_tool_enabled(*, tool_name: Annotated[StrictStr, Field(description='Name of a libGDX MCP tool')], enabled: Annotated[StrictBool, Field(description='Whether the tool should be enabled')]) -> ToolResult:
        return await call_editor(bridge, 'set_mcp_tool_enabled', {'tool_name': tool_name, 'enabled': enabled})

    @mcp.tool(
        description='List libGDX MCP tool names.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_mcp_tool_names() -> ToolResult:
        return await call_editor(bridge, 'get_mcp_tool_names', {})

    @mcp.tool(
        description='List libGDX MCP tools grouped by category.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_mcp_catalog_categories() -> ToolResult:
        return await call_editor(bridge, 'get_mcp_catalog_categories', {})

    @mcp.tool(
        description='Apply a project MCP tool preset and reset individual tool overrides.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def apply_mcp_tool_preset(*, preset: Annotated[StrictStr, Field(description='Minimal, Full or NoVisuals')]) -> ToolResult:
        return await call_editor(bridge, 'apply_mcp_tool_preset', {'preset': preset})

    @mcp.tool(
        description='List available tools and their engine-core contract bindings.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_capabilities() -> ToolResult:
        return await call_editor(bridge, 'get_capabilities', {})

    @mcp.tool(
        description='Inspect the DSL contract for a tool by its public name.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def describe_tool(*, tool_name: Annotated[StrictStr, Field(description='Public tool name')]) -> ToolResult:
        return await call_editor(bridge, 'describe_tool', {'tool_name': tool_name})


def register_world(mcp, bridge) -> None:
    @mcp.tool(
        description='List the live libGDX 3D hierarchy with parent IDs.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_world_tree(*, format: Annotated[StrictStr, Field(description='json, compact text or a count summary')] = 'json', depth: Annotated[StrictInt, Field(description='Maximum depth from the selected root, or -1 for all', ge=-2147483648, le=2147483647)] = -1, max_nodes: Annotated[StrictInt, Field(description='Maximum number of returned rows', ge=-2147483648, le=2147483647)] = 250, root_id: Annotated[StrictStr, Field(description='Object ID to start from, or empty for all roots')] = '', include_ids: Annotated[StrictBool, Field(description='Include object IDs on compact text rows')] = False, children_only: Annotated[StrictBool, Field(description='Page direct children of root_id, or world roots when root_id is empty. Requires default depth.')] = False, cursor: Annotated[StrictStr, Field(description='Next children_only cursor. Restart without it if child order changes.')] = '') -> ToolResult:
        return await call_editor(bridge, 'get_world_tree', {'format': format, 'depth': depth, 'max_nodes': max_nodes, 'root_id': root_id, 'include_ids': include_ids, 'children_only': children_only, 'cursor': cursor})

    @mcp.tool(
        description='Inspect a native ModelInstance and its world hierarchy metadata.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def inspect_world_object(*, id: Annotated[StrictStr, Field(description='Stable world ID')]) -> ToolResult:
        return await call_editor(bridge, 'inspect_world_object', {'id': id})

    @mcp.tool(
        description='Create a managed native libGDX primitive.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def create_world_primitive(*, name: Annotated[StrictStr, Field(description='Object name')], primitive: Annotated[StrictStr, Field(description='box, sphere, cylinder, cone or group')], size: Annotated[JsonValue, Field(description='Positive dimensions along X, Y, Z. Null uses unit dimensions.')] = None, parent_id: Annotated[StrictStr, Field(description='Parent object ID or empty for a root object')] = '') -> ToolResult:
        return await call_editor(bridge, 'create_world_primitive', {'name': name, 'primitive': primitive, 'size': size, 'parent_id': parent_id})

    @mcp.tool(
        description='Rename a live 3D object by stable ID.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def rename_world_object(*, id: Annotated[StrictStr, Field(description='Stable world ID')], name: Annotated[StrictStr, Field(description='Object name')]) -> ToolResult:
        return await call_editor(bridge, 'rename_world_object', {'id': id, 'name': name})

    @mcp.tool(
        description='Remove a managed 3D object and its descendants.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def remove_world_object(*, id: Annotated[StrictStr, Field(description='Stable world ID')]) -> ToolResult:
        return await call_editor(bridge, 'remove_world_object', {'id': id})

    @mcp.tool(
        description='Move a 3D object to another parent while optionally preserving its world matrix.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def reparent_world_object(*, id: Annotated[StrictStr, Field(description='Stable world ID')], parent_id: Annotated[StrictStr, Field(description='Parent object ID or empty for a root object')] = '', preserve_world: Annotated[StrictBool, Field(description='Preserve the complete affine world transform')] = True) -> ToolResult:
        return await call_editor(bridge, 'reparent_world_object', {'id': id, 'parent_id': parent_id, 'preserve_world': preserve_world})

    @mcp.tool(
        description='Inspect a local or world 3D transform with its column-major matrix.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_world_transform(*, id: Annotated[StrictStr, Field(description='Stable world ID')], space: Annotated[StrictStr, Field(description='local or world')] = 'local') -> ToolResult:
        return await call_editor(bridge, 'get_world_transform', {'id': id, 'space': space})

    @mcp.tool(
        description='Set a local or world transform using XYZ position, Euler angles in degrees, and scale.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_world_transform(*, id: Annotated[StrictStr, Field(description='Stable world ID')], space: Annotated[StrictStr, Field(description='local or world')] = 'local', position: Annotated[JsonValue, Field(description='Three numeric components in X, Y, Z order')] = None, rotation: Annotated[JsonValue, Field(description='Euler angles applied in X, Y, Z order, in degrees')] = None, scale: Annotated[JsonValue, Field(description='Positive scale along X, Y, Z')] = None) -> ToolResult:
        return await call_editor(bridge, 'set_world_transform', {'id': id, 'space': space, 'position': position, 'rotation': rotation, 'scale': scale})

    @mcp.tool(
        description='Inspect native ModelInstance material slots.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_world_material(*, id: Annotated[StrictStr, Field(description='Stable world ID')]) -> ToolResult:
        return await call_editor(bridge, 'get_world_material', {'id': id})

    @mcp.tool(
        description='Set the diffuse color of a native ModelInstance material slot.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_world_material(*, id: Annotated[StrictStr, Field(description='Stable world ID')], color: Annotated[list[JsonValue], Field(description='Four RGBA channels in [0, 1]')], slot: Annotated[StrictInt, Field(description='Zero-based ModelInstance material slot', ge=-2147483648, le=2147483647)] = 0) -> ToolResult:
        return await call_editor(bridge, 'set_world_material', {'id': id, 'color': color, 'slot': slot})

    @mcp.tool(
        description='List registered native perspective cameras.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_world_cameras() -> ToolResult:
        return await call_editor(bridge, 'list_world_cameras', {})

    @mcp.tool(
        description='Update a registered perspective camera and recalculate its matrices.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_world_camera(*, id: Annotated[StrictStr, Field(description='Stable world ID')], position: Annotated[JsonValue, Field(description='Three numeric components in X, Y, Z order')] = None, direction: Annotated[JsonValue, Field(description='Three numeric components in X, Y, Z order')] = None, up: Annotated[JsonValue, Field(description='Three numeric components in X, Y, Z order')] = None, fov: Annotated[JsonValue, Field(description='Vertical field of view in degrees')] = None, near: Annotated[JsonValue, Field(description='Positive near clip distance')] = None, far: Annotated[JsonValue, Field(description='Far clip distance greater than near')] = None) -> ToolResult:
        return await call_editor(bridge, 'set_world_camera', {'id': id, 'position': position, 'direction': direction, 'up': up, 'fov': fov, 'near': near, 'far': far})

    @mcp.tool(
        description='Inspect registered directional, point and spot lights.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def list_world_lights() -> ToolResult:
        return await call_editor(bridge, 'list_world_lights', {})

    @mcp.tool(
        description='Update supported properties of a registered light.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def set_world_light(*, id: Annotated[StrictStr, Field(description='Stable world ID')], position: Annotated[JsonValue, Field(description='Three numeric components in X, Y, Z order')] = None, direction: Annotated[JsonValue, Field(description='Three numeric components in X, Y, Z order')] = None, color: Annotated[JsonValue, Field(description='Four RGBA channels in [0, 1]')] = None, intensity: Annotated[JsonValue, Field(description='Nonnegative point or spot light intensity')] = None) -> ToolResult:
        return await call_editor(bridge, 'set_world_light', {'id': id, 'position': position, 'direction': direction, 'color': color, 'intensity': intensity})

    @mcp.tool(
        description='Calculate the axis-aligned world bounds of the object subtree.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_world_bounds(*, id: Annotated[StrictStr, Field(description='Stable world ID')]) -> ToolResult:
        return await call_editor(bridge, 'get_world_bounds', {'id': id})

    @mcp.tool(
        description='Project a 3D point to top-left-origin pixels and depth in a registered camera viewport.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def project_world_point(*, point: Annotated[list[JsonValue], Field(description='Three numeric components in X, Y, Z order')], camera_id: Annotated[StrictStr, Field(description='Camera ID or empty for the active render camera')] = '') -> ToolResult:
        return await call_editor(bridge, 'project_world_point', {'point': point, 'camera_id': camera_id})

    @mcp.tool(
        description='Pick the closest world bounding box with a ray from top-left-origin screen pixels.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def pick_world_object(*, x: Annotated[StrictFloat, Field(description='Screen X in pixels')], y: Annotated[StrictFloat, Field(description='Screen Y in pixels')], camera_id: Annotated[StrictStr, Field(description='Camera ID or empty for the active render camera')] = '') -> ToolResult:
        return await call_editor(bridge, 'pick_world_object', {'x': x, 'y': y, 'camera_id': camera_id})

    @mcp.tool(
        description='Read the managed scene path and unsaved change state.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def get_world_scene_info() -> ToolResult:
        return await call_editor(bridge, 'get_world_scene_info', {})

    @mcp.tool(
        description='Validate a managed 3D scene document without opening it.',
        annotations=ToolAnnotations(
            readOnlyHint=True,
            destructiveHint=False,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def validate_world_scene(*, path: Annotated[StrictStr, Field(description='Project-relative .scene3d.json path')]) -> ToolResult:
        return await call_editor(bridge, 'validate_world_scene', {'path': path})

    @mcp.tool(
        description='Save managed 3D primitives and their hierarchy to a project document.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=True,
            openWorldHint=False,
        ),
    )
    async def save_world_scene(*, path: Annotated[StrictStr, Field(description='Project-relative .scene3d.json path or empty for active path')] = '') -> ToolResult:
        return await call_editor(bridge, 'save_world_scene', {'path': path})

    @mcp.tool(
        description='Open a managed 3D scene while retaining registered host objects.',
        annotations=ToolAnnotations(
            readOnlyHint=False,
            destructiveHint=True,
            idempotentHint=False,
            openWorldHint=False,
        ),
    )
    async def open_world_scene(*, path: Annotated[StrictStr, Field(description='Project-relative .scene3d.json path')]) -> ToolResult:
        return await call_editor(bridge, 'open_world_scene', {'path': path})

DOMAIN_REGISTRARS = {
    'host': register_host,
    'media': register_media,
    'scene': register_scene,
    'settings': register_settings,
    'world': register_world,
}
