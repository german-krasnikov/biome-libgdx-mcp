// Generated from dsl/access.logic
// source-sha256=4a74f7a4fc21bf36dce4a6c534747dd93d6e109ed71ed1547a9d747f0b2c1976
// Edit the source, then run biome generate.

export interface AllowToolInput { readonly accessEffect: "RO" | "RW" | "RW_IDEM" | "DEL"; readonly accessOverride: "inherit" | "allow" | "deny"; readonly accessPreset: "Full" | "Minimal" | "NoVisuals"; readonly accessRecovery: boolean; readonly accessSecurity: "Standard" | "Strict" | "AllowAll"; readonly accessVisual: boolean; }
export type AllowToolValue = boolean;
export function allowTool(input: { accessEffect(): "RO" | "RW" | "RW_IDEM" | "DEL"; accessOverride(): "inherit" | "allow" | "deny"; accessPreset(): "Full" | "Minimal" | "NoVisuals"; accessRecovery(): boolean; accessSecurity(): "Standard" | "Strict" | "AllowAll"; accessVisual(): boolean; }): AllowToolValue;
export interface Policy { allowTool(input: AllowToolInput): AllowToolValue; }
export declare const policy: Policy;
