# libGDX MCP tool catalog

Generated from the Biome TOOL definitions. The CLI lists the same tools with `libgdx-mcp list`.

| Tool and arguments | Category | Effect | Purpose | Core contract |
| --- | --- | --- | --- | --- |
| `crossfade_animation(object_path: string, name: string, duration: float, speed: float = 1.0)` | ANIMATION | RW | Blend from the current clip to another native model animation. | — |
| `get_animation(object_path: string, name: string)` | ANIMATION | RO | Inspect a native model animation and current controller state. | animation_system.get_animation |
| `get_animation_state(object_path: string)` | ANIMATION | RO | Read the live model AnimationController state. | — |
| `list_animations(object_path: string)` | ANIMATION | RO | List native animations attached to a live ModelInstance. | animation_system.list_animations |
| `play_animation(object_path: string, name: string, speed: float = 1.0)` | ANIMATION | RW | Play a native model animation using the bound AnimationController. | animation_system.play_animation |
| `seek_animation(object_path: string, time: float)` | ANIMATION | RW_IDEM | Sample the current native model animation at a precise time. | — |
| `set_animation_paused(object_path: string, paused: bool)` | ANIMATION | RW_IDEM | Pause or resume the current model animation. | — |
| `set_animation_property(object_path: string, name: string, prop: string, value: any)` | ANIMATION | RW_IDEM | Set clip speed or loop_count on a live model binding. | animation_system.set_animation_property |
| `stop_animation(object_path: string)` | ANIMATION | RW_IDEM | Stop a bound model animation and recalculate the base pose. | animation_system.stop_animation |
| `get_asset_info(path: string)` | ASSETS | RO | Inspect a project asset and its current libGDX texture metadata. | asset_manager.get_asset_info |
| `list_assets(path: string = "assets", filter_pattern: string = "")` | ASSETS | RO | List the project's asset files and report their libGDX loading state. | asset_manager.list_assets |
| `list_dir(path: string = ".")` | ASSETS | RO | List direct children of a visible project directory. | filesystem.list_dir |
| `load_asset(path: string)` | ASSETS | RW | Load a project PNG or JPEG as a libGDX Texture and acquire one reference. | — |
| `read_file(path: string)` | ASSETS | RO | Read a project-relative UTF-8 text file up to 128 KiB. | filesystem.read_file |
| `search_files(pattern: string, in_path: string = ".")` | ASSETS | RO | Search visible project files by filename glob. | filesystem.search_files |
| `unload_asset(path: string)` | ASSETS | RW | Release one bridge-held libGDX Texture reference. | — |
| `write_file(path: string, content: string)` | ASSETS | RW_IDEM | Write a project asset text file atomically. | filesystem.write_file |
| `execute_batch(commands: list)` | BATCH | RW | Run Stage queries and Actor property edits as one transaction. | batch_system.execute_batch |
| `get_compile_errors()` | COMPILE | RO | Read errors reported by the last javac diagnostics pass. | compile_system.get_errors |
| `is_compiling()` | COMPILE | RO | Read whether the Java diagnostics pass is currently compiling. | compile_system.is_compiling |
| `sync_compilation(timeout: float = 60.0)` | COMPILE | RW | Wait for a compile-only javac diagnostics pass over src/main/java. | compile_system.sync |
| `apply_mcp_tool_preset(preset: string)` | EDITOR | RW_IDEM | Apply a project MCP tool preset and reset individual tool overrides. | editor_settings.apply_preset |
| `clear_selection()` | EDITOR | RW_IDEM | Clear the bridge's Actor selection. | — |
| `describe_class(class_name: string)` | EDITOR | RO | Describe an allowlisted Scene2D class and its properties. | editor_ops.describe_class |
| `describe_tool(tool_name: string)` | EDITOR | RO | Inspect the DSL contract for a tool by its public name. | — |
| `get_capabilities()` | EDITOR | RO | List available tools and their engine-core contract bindings. | — |
| `get_console_logs(count: int = 50, level: string = "all")` | EDITOR | RO | Read recent entries from the libGDX application logger. | console_log.get_logs |
| `get_console_logs_since(mark_id: string)` | EDITOR | RO | Read libGDX application log entries newer than a mark. | console_log.get_since |
| `get_editor_status()` | EDITOR | RO | Check the live libGDX bridge, project and Stage readiness. | — |
| `get_mcp_catalog_categories()` | EDITOR | RO | List libGDX MCP tools grouped by category. | editor_settings.get_catalog_categories |
| `get_mcp_port()` | EDITOR | RO | Read the configured and active project MCP bridge ports. | editor_settings.get_port |
| `get_mcp_security_level()` | EDITOR | RO | Read the project MCP tool access level. | editor_settings.get_security_level |
| `get_mcp_tool_names()` | EDITOR | RO | List libGDX MCP tool names. | editor_settings.get_tool_names |
| `get_project_setting(key: string, default: any = null)` | EDITOR | RO | Read a supported libGDX application setting. | project_settings.get_setting |
| `get_runtime_info()` | EDITOR | RO | Inspect the active libGDX graphics backend, dimensions, renderer and preview state. | — |
| `get_selection()` | EDITOR | RO | Read the bridge's current Actor selection. | editor_ops.get_selection |
| `is_mcp_tool_enabled(tool_name: string)` | EDITOR | RO | Read effective access for a libGDX MCP tool. | editor_settings.is_tool_enabled |
| `mark_console()` | EDITOR | RO | Capture the current position in the libGDX application log. | console_log.mark |
| `redo()` | EDITOR | RW | Reapply the most recently undone Stage edit. | — |
| `select_node(path: string)` | EDITOR | RW_IDEM | Select a live actor by ID or exact stage path. | editor_ops.select_node |
| `set_mcp_port(port: int)` | EDITOR | RW_IDEM | Persist the port for the next libGDX bridge restart. | editor_settings.set_port |
| `set_mcp_security_level(level: string)` | EDITOR | RW_IDEM | Set the project MCP tool access level. | editor_settings.set_security_level |
| `set_mcp_tool_enabled(tool_name: string, enabled: bool)` | EDITOR | RW_IDEM | Set a project MCP tool enable override. | editor_settings.set_tool_enabled |
| `set_project_setting(key: string, value: any)` | EDITOR | RW_IDEM | Persist and apply a supported libGDX application setting. | project_settings.set_setting |
| `undo()` | EDITOR | RW | Reverse the most recent managed Stage edit. | editor_ops.undo |
| `assign_material(object_path: string, material_path: string, slot: int = 0)` | MATERIALS | RW_IDEM | Apply a recipe to a live ModelInstance material slot. | material_system.assign_material |
| `create_material(path: string, shader: string = "default")` | MATERIALS | RW | Create a project material recipe for the libGDX DefaultShader. | material_system.create_material |
| `get_material(path: string = "", object_path: string = "", slot: int = 0)` | MATERIALS | RO | Read a material recipe or inspect a live ModelInstance material slot. | material_system.get_material |
| `list_material_assets()` | MATERIALS | RO | List project material recipes under the assets root. | — |
| `list_material_properties(path: string)` | MATERIALS | RO | List attributes configured in a material recipe. | material_system.list_material_properties |
| `list_model_materials(object_path: string)` | MATERIALS | RO | Inspect all native material slots on a bound model. | — |
| `remove_material_property(path: string, prop: string)` | MATERIALS | DEL | Remove an attribute from the recipe and refresh assigned slots. | — |
| `set_material_property(path: string, prop: string, value: any)` | MATERIALS | RW_IDEM | Set a libGDX material attribute in a recipe and refresh assigned model slots. | material_system.set_material_property |
| `enter_play_mode()` | PLAY | RW_IDEM | Start or resume the simulation in the bound libGDX application. | play_mode.enter |
| `exit_play_mode()` | PLAY | RW_IDEM | Stop the bound libGDX application's simulation. | play_mode.exit |
| `get_play_state()` | PLAY | RO | Read current simulation state. | play_mode.get_state |
| `is_playing()` | PLAY | RO | Check whether the bound application is simulating. | play_mode.is_playing |
| `pause_play_mode()` | PLAY | RW_IDEM | Pause the bound libGDX application's running simulation. | — |
| `get_node_properties(path: string)` | PROPERTIES | RO | Read allowlisted native Actor properties. | property_system.get_properties |
| `get_node_property(path: string, prop: string)` | PROPERTIES | RO | Read a single allowlisted Actor property. | — |
| `set_node_property(path: string, prop: string, value: any)` | PROPERTIES | RW_IDEM | Set one allowlisted property through its Scene2D setter. | property_system.set_property |
| `add_actor_action(path: string, action: string, value: any, duration: float)` | SCENE | RW | Attach a native Scene2D action that advances through Stage.act. | — |
| `call_method(path: string, method: string, target_path: string = "")` | SCENE | RO | Invoke an allowlisted Scene2D query on an Actor. | node_ops.call_method |
| `capture_scene_snapshot()` | SCENE | RO | Capture hierarchy and Actor properties for later comparison. | — |
| `clear_actor_actions(path: string)` | SCENE | RW_IDEM | Remove all attached actions from a managed actor. | — |
| `create_node(node_type: string, name: string, parent_path: string = "/")` | SCENE | RW | Add a managed Actor or Group to the live Stage. | scene_graph.create_node |
| `create_world_primitive(name: string, primitive: string, size: any = null, parent_id: string = "")` | SCENE | RW | Create a managed native libGDX primitive. | — |
| `delete_node(path: string)` | SCENE | DEL | Detach a managed actor from its parent Group. | scene_graph.delete_node |
| `describe_node(path: string)` | SCENE | RO | Inspect an actor's hierarchy, properties and Stage attachment. | node_ops.describe |
| `diff_scene_snapshot(snapshot: dict)` | SCENE | RO | Compare a captured snapshot with the live Stage. | — |
| `duplicate_node(path: string, new_name: string = "")` | SCENE | RW | Copy a plain Actor or Group subtree into managed Stage content. | node_ops.duplicate |
| `find_nodes(pattern: string)` | SCENE | RO | Find Stage actors whose names match a glob. | scene_graph.find_nodes |
| `find_nodes_by_type(class_name: string)` | SCENE | RO | Find actors with an exact runtime class name. | — |
| `get_actor_actions(path: string)` | SCENE | RO | List actions currently attached to the actor. | — |
| `get_node_ancestors(path: string)` | SCENE | RO | List ancestor Groups starting with the immediate parent. | — |
| `get_node_children(path: string, page_size: int = -1, cursor: string = "")` | SCENE | RO | List the direct children of an actor in draw order. | — |
| `get_node_descendants(path: string, depth: int = -1)` | SCENE | RO | List descendants in hierarchy order. | — |
| `get_node_path(path: string)` | SCENE | RO | Read the exact stage path for an actor ID. | — |
| `get_scene_fingerprint()` | SCENE | RO | Hash the current stage snapshot. | — |
| `get_scene_info()` | SCENE | RO | Read the active managed scene document path and dirty state. | — |
| `get_scene_statistics()` | SCENE | RO | Count actors, groups, depth and runtime actor classes. | — |
| `get_scene_tree(depth: int = -1, format: string = "json", root_id: string = "", max_nodes: int = -1, include_ids: bool = false)` | SCENE | RO | Read the live Stage root and Actor hierarchy. | scene_graph.get_tree |
| `get_stage_focus()` | SCENE | RO | Read native Stage keyboard and scroll focus. | — |
| `get_world_bounds(id: string)` | SCENE | RO | Calculate the axis-aligned world bounds of the object subtree. | — |
| `get_world_material(id: string)` | SCENE | RO | Inspect native ModelInstance material slots. | — |
| `get_world_scene_info()` | SCENE | RO | Read the managed scene path and unsaved change state. | — |
| `get_world_transform(id: string, space: string = "local")` | SCENE | RO | Inspect a local or world 3D transform with its column-major matrix. | — |
| `get_world_tree(format: string = "json", depth: int = -1, max_nodes: int = 250, root_id: string = "", include_ids: bool = false, children_only: bool = false, cursor: string = "")` | SCENE | RO | List the live libGDX 3D hierarchy with parent IDs. | — |
| `hit_test(point: list, touchable: bool = true)` | SCENE | RO | Hit-test a point through Stage.hit. | — |
| `inspect_world_object(id: string)` | SCENE | RO | Inspect a native ModelInstance and its world hierarchy metadata. | — |
| `instance_scene(path: string, parent_path: string = "/")` | SCENE | RW | Instantiate a managed Scene2D document as a Group inside the Stage. | scene_graph.instance_scene |
| `list_world_cameras()` | SCENE | RO | List registered native perspective cameras. | — |
| `list_world_lights()` | SCENE | RO | Inspect registered directional, point and spot lights. | — |
| `open_scene(path: string)` | SCENE | RW | Replace managed Stage content with a project Scene2D document. | scene_graph.open_scene |
| `open_world_scene(path: string)` | SCENE | RW | Open a managed 3D scene while retaining registered host objects. | — |
| `pick_world_object(x: float, y: float, camera_id: string = "")` | SCENE | RO | Pick the closest world bounding box with a ray from top-left-origin screen pixels. | — |
| `project_world_point(point: list, camera_id: string = "")` | SCENE | RO | Project a 3D point to top-left-origin pixels and depth in a registered camera viewport. | — |
| `remove_world_object(id: string)` | SCENE | DEL | Remove a managed 3D object and its descendants. | — |
| `rename_node(path: string, new_name: string)` | SCENE | RW_IDEM | Set an actor's name. | node_ops.rename |
| `rename_world_object(id: string, name: string)` | SCENE | RW_IDEM | Rename a live 3D object by stable ID. | — |
| `reparent_node(path: string, new_parent: string)` | SCENE | RW | Move a managed actor, retaining its local transform. | node_ops.reparent |
| `reparent_world_object(id: string, parent_id: string = "", preserve_world: bool = true)` | SCENE | RW_IDEM | Move a 3D object to another parent while optionally preserving its world matrix. | — |
| `resolve_node_path(path: string)` | SCENE | RO | Resolve a stage path to an actor ID. | — |
| `save_scene(path: string = "")` | SCENE | RW_IDEM | Persist managed Stage content as a project Scene2D document. | scene_graph.save_scene |
| `save_world_scene(path: string = "")` | SCENE | RW_IDEM | Save managed 3D primitives and their hierarchy to a project document. | — |
| `set_node_visible(path: string, visible: bool)` | SCENE | RW_IDEM | Set an actor's own visibility. | — |
| `set_node_z_index(path: string, index: int)` | SCENE | RW_IDEM | Set an actor's native position in sibling draw order. | — |
| `set_world_camera(id: string, position: any = null, direction: any = null, up: any = null, fov: any = null, near: any = null, far: any = null)` | SCENE | RW_IDEM | Update a registered perspective camera and recalculate its matrices. | — |
| `set_world_light(id: string, position: any = null, direction: any = null, color: any = null, intensity: any = null)` | SCENE | RW_IDEM | Update supported properties of a registered light. | — |
| `set_world_material(id: string, color: list, slot: int = 0)` | SCENE | RW_IDEM | Set the diffuse color of a native ModelInstance material slot. | — |
| `set_world_transform(id: string, space: string = "local", position: any = null, rotation: any = null, scale: any = null)` | SCENE | RW_IDEM | Set a local or world transform using XYZ position, Euler angles in degrees, and scale. | — |
| `validate_world_scene(path: string)` | SCENE | RO | Validate a managed 3D scene document without opening it. | — |
| `connect_signal(source: string, signal: string, target: string, method: string)` | SIGNALS | RW_IDEM | Install a Scene2D listener that invokes a registered application callback. | signal_system.connect_signal |
| `disconnect_signal(source: string, signal: string, target: string, method: string)` | SIGNALS | RW_IDEM | Remove a registered Scene2D signal listener. | signal_system.disconnect_signal |
| `emit_signal(node_path: string, signal: string)` | SIGNALS | RW | Fire a change or declared application signal through Scene2D. | — |
| `get_connections(node_path: string, signal: string)` | SIGNALS | RO | List runtime Scene2D listeners registered through the media domain. | signal_system.get_connections |
| `list_signal_callbacks(node_path: string)` | SIGNALS | RO | List callbacks explicitly registered by the application for an actor. | — |
| `list_signals(node_path: string)` | SIGNALS | RO | List native Scene2D change and click signals plus application-declared signals. | signal_system.list_signals |
| `get_test_run(run_id: string)` | TESTING | RO | Read a retained scene test run. | testing_system.get_test_run |
| `list_scene_test_runs()` | TESTING | RO | List recent scene test runs in execution order. | — |
| `run_tests(contract: any = null, filter: string = "", mode: string = "editor")` | TESTING | RW | Run built-in or named Scene2D assertions and retain the result. | testing_system.run_tests |
| `add_track(object_path: string, track_type: string, target: string)` | TIMELINE | RW | Create a typed runtime track targeting a live Scene2D actor or model. | timeline_system.add_track |
| `get_keyframes(object_path: string, track: string)` | TIMELINE | RO | Read the ordered keyframes on a runtime track. | timeline_system.get_keyframes |
| `get_timeline_state(object_path: string)` | TIMELINE | RO | Read runtime timeline playhead, duration and playback settings. | — |
| `list_tracks(object_path: string)` | TIMELINE | RO | List runtime keyframe tracks on a live actor. | timeline_system.list_tracks |
| `play_timeline(object_path: string, from_time: float = 0.0)` | TIMELINE | RW | Play tracks against their live targets from a specified time. | timeline_system.play_timeline |
| `remove_keyframe(object_path: string, track: string, time: float)` | TIMELINE | DEL | Remove a keyframe at the specified time. | — |
| `remove_track(object_path: string, track: string)` | TIMELINE | DEL | Remove a runtime keyframe track from an actor. | timeline_system.remove_track |
| `seek_timeline(object_path: string, time: float)` | TIMELINE | RW_IDEM | Sample runtime tracks on their live targets at a specified time. | — |
| `set_keyframe(object_path: string, track: string, time: float, value: any)` | TIMELINE | RW_IDEM | Insert or replace a keyframe on a runtime track. | timeline_system.set_keyframe |
| `set_timeline_loop(object_path: string, loop: bool)` | TIMELINE | RW_IDEM | Set whether the runtime playhead loops at the end. | — |
| `set_timeline_speed(object_path: string, speed: float)` | TIMELINE | RW_IDEM | Set a positive runtime timeline playback multiplier. | — |
| `stop_timeline(object_path: string)` | TIMELINE | RW_IDEM | Stop runtime timeline playback at its current time. | timeline_system.stop_timeline |
| `get_local_transform(path: string)` | TRANSFORM | RO | Return local position, rotation in degrees, scale and origin. | — |
| `get_spatial_context(path: string)` | TRANSFORM | RO | Return local transforms and the actual Stage-space basis vectors. | transform_system.get_spatial_context |
| `reset_node_transform(path: string)` | TRANSFORM | RW_IDEM | Reset local position, scale and rotation. | — |
| `set_transform(path: string, transform: dict)` | TRANSFORM | RW_IDEM | Set any supplied local transform fields. | transform_system.set_transform |
| `transform_point_to_local(path: string, point: list)` | TRANSFORM | RO | Convert a Stage point to actor-local coordinates. | — |
| `transform_point_to_world(path: string, point: list)` | TRANSFORM | RO | Convert an actor-local point to Stage coordinates. | — |
| `scan_scene()` | VERIFY | RO | Scan actors for hierarchy, geometry and reference issues. | verify_system.scan_scene |
| `validate_references()` | VERIFY | RO | Count missing project asset references registered by the host. | verify_system.validate_references |
| `verify_after_change()` | VERIFY | RO | Check registered asset references and the latest host compilation status. | verify_system.verify_after_change |
| `verify_node_exists(path: string)` | VERIFY | RO | Check whether an actor ID or stage path resolves. | — |
| `verify_scene_contract(contract: dict)` | VERIFY | RO | Evaluate named Actor property assertions against the live Stage. | — |
| `clear_particles(object_path: string)` | VFX | RW_IDEM | Stop the effect immediately and clear all active native particles. | — |
| `emit_particles(object_path: string, count: int, emitter: int = 0)` | VFX | RW | Emit a burst from one native emitter in a running ParticleEffect. | — |
| `get_particle_system(object_path: string)` | VFX | RO | Inspect a bound libGDX ParticleEffect and its emitters. | vfx_system.get_particle_system |
| `list_particle_emitters(object_path: string)` | VFX | RO | List native emitters and inspect their configured ranges and playback counts. | — |
| `play_particles(object_path: string)` | VFX | RW | Restart the live ParticleEffect and update it during game frames. | vfx_system.play_particles |
| `set_particle_emitter_property(object_path: string, prop: string, value: any, emitter: int = 0)` | VFX | RW_IDEM | Edit one native emitter property by emitter index. | — |
| `set_particle_position(object_path: string, x: float, y: float)` | VFX | RW_IDEM | Set a bound effect position in application drawing coordinates. | — |
| `set_particle_property(object_path: string, prop: string, value: any)` | VFX | RW_IDEM | Edit a native property on the first bound particle emitter. | vfx_system.set_particle_property |
| `set_particles_paused(object_path: string, paused: bool)` | VFX | RW_IDEM | Pause or resume native particle simulation updates. | — |
| `stop_particles(object_path: string)` | VFX | RW_IDEM | Allow the native emitters to complete while existing particles fade. | vfx_system.stop_particles |
| `screenshot(camera: string = "scene")` | VIEWPORT | RO | Capture the painted Stage framebuffer as a base64-encoded PNG. | viewport_capture.screenshot |
| `screenshot_game(camera: string = "game")` | VIEWPORT | RO | Capture the current game view of the same libGDX framebuffer. | viewport_capture.screenshot_game |
