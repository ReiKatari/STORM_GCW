// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Runtime.InteropServices;
using StormGcw.Core.Native;

namespace StormGcw.Core.Input;

public readonly record struct GamepadPollResult(
    uint ButtonMask,
    uint TurboMask,
    float LeftThumbX,
    float LeftThumbY,
    float RightThumbX,
    float RightThumbY,
    byte LeftTrigger,
    byte RightTrigger);

/// <summary>
/// NativeAOT-compatible XInput gamepad reader and force-feedback driver mapping Xbox / XInput
/// controllers (P1..P4) to STORM GCW button masks, analog sticks, triggers, hotkeys, and rumble motors.
/// </summary>
public sealed unsafe class XInputGamepadService
{
    private const int Deadzone = 8000;

    private const ushort XINPUT_GAMEPAD_DPAD_UP = 0x0001;
    private const ushort XINPUT_GAMEPAD_DPAD_DOWN = 0x0002;
    private const ushort XINPUT_GAMEPAD_DPAD_LEFT = 0x0004;
    private const ushort XINPUT_GAMEPAD_DPAD_RIGHT = 0x0008;
    private const ushort XINPUT_GAMEPAD_START = 0x0010;
    private const ushort XINPUT_GAMEPAD_BACK = 0x0020;
    private const ushort XINPUT_GAMEPAD_LEFT_THUMB = 0x0040;
    private const ushort XINPUT_GAMEPAD_RIGHT_THUMB = 0x0080;
    private const ushort XINPUT_GAMEPAD_LEFT_SHOULDER = 0x0100;
    private const ushort XINPUT_GAMEPAD_RIGHT_SHOULDER = 0x0200;
    private const ushort XINPUT_GAMEPAD_A = 0x1000;
    private const ushort XINPUT_GAMEPAD_B = 0x2000;
    private const ushort XINPUT_GAMEPAD_X = 0x4000;
    private const ushort XINPUT_GAMEPAD_Y = 0x8000;

    [StructLayout(LayoutKind.Sequential)]
    private struct XINPUT_GAMEPAD
    {
        public ushort wButtons;
        public byte bLeftTrigger;
        public byte bRightTrigger;
        public short sThumbLX;
        public short sThumbLY;
        public short sThumbRX;
        public short sThumbRY;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct XINPUT_STATE
    {
        public uint dwPacketNumber;
        public XINPUT_GAMEPAD Gamepad;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct XINPUT_VIBRATION
    {
        public ushort wLeftMotorSpeed;
        public ushort wRightMotorSpeed;
    }

    private readonly delegate* unmanaged[Stdcall]<uint, XINPUT_STATE*, uint> _xInputGetState;
    private readonly delegate* unmanaged[Stdcall]<uint, XINPUT_VIBRATION*, uint> _xInputSetState;
    private ushort _lastMotor;

    public bool IsSupported => _xInputGetState != null;
    public bool IsConnected { get; private set; }
    public bool IsAnyConnected => IsSlotConnected(0) || IsSlotConnected(1) || IsSlotConnected(2) || IsSlotConnected(3);
    public StormPlatform CurrentPlatform { get; set; } = StormPlatform.None;

    public XInputGamepadService()
    {
        if (!OperatingSystem.IsWindows()) return;

        nint lib = nint.Zero;
        if (!NativeLibrary.TryLoad("xinput1_4.dll", out lib) &&
            !NativeLibrary.TryLoad("xinput9_1_0.dll", out lib) &&
            !NativeLibrary.TryLoad("xinput1_3.dll", out lib))
        {
            return;
        }

        if (NativeLibrary.TryGetExport(lib, "XInputGetState", out nint getProc))
        {
            _xInputGetState = (delegate* unmanaged[Stdcall]<uint, XINPUT_STATE*, uint>)getProc;
        }

        if (NativeLibrary.TryGetExport(lib, "XInputSetState", out nint setProc))
        {
            _xInputSetState = (delegate* unmanaged[Stdcall]<uint, XINPUT_VIBRATION*, uint>)setProc;
        }
    }

    public bool IsSlotConnected(uint userIndex)
    {
        if (_xInputGetState == null || userIndex >= 4) return false;
        XINPUT_STATE state = default;
        return _xInputGetState(userIndex, &state) == 0;
    }

    public GamepadPollResult PollFullState(bool xyAsTurbo) => PollFullState(0, xyAsTurbo);

    public GamepadPollResult PollFullState(uint userIndex, bool xyAsTurbo)
    {
        if (_xInputGetState == null || userIndex >= 4)
        {
            if (userIndex == 0) IsConnected = false;
            return default;
        }

        XINPUT_STATE state = default;
        if (_xInputGetState(userIndex, &state) != 0)
        {
            if (userIndex == 0) IsConnected = false;
            return default;
        }

        if (userIndex == 0) IsConnected = true;
        float lx = Math.Clamp(state.Gamepad.sThumbLX / 32767f, -1f, 1f);
        float ly = Math.Clamp(state.Gamepad.sThumbLY / 32767f, -1f, 1f);
        float rx = Math.Clamp(state.Gamepad.sThumbRX / 32767f, -1f, 1f);
        float ry = Math.Clamp(state.Gamepad.sThumbRY / 32767f, -1f, 1f);

        ushort b = state.Gamepad.wButtons;
        uint mask = 0;

        if ((b & XINPUT_GAMEPAD_A) != 0) mask |= (uint)StormKeyMask.A;
        if ((b & XINPUT_GAMEPAD_B) != 0) mask |= (uint)StormKeyMask.B;
        if ((b & XINPUT_GAMEPAD_X) != 0) mask |= (uint)StormKeyMask.X;
        if ((b & XINPUT_GAMEPAD_Y) != 0) mask |= (uint)StormKeyMask.Y;
        if ((b & XINPUT_GAMEPAD_LEFT_SHOULDER) != 0) mask |= (uint)StormKeyMask.L;
        if ((b & XINPUT_GAMEPAD_RIGHT_SHOULDER) != 0) mask |= (uint)StormKeyMask.R;
        if (state.Gamepad.bLeftTrigger > 80) mask |= (uint)StormKeyMask.L2;
        if (state.Gamepad.bRightTrigger > 80)
        {
            mask |= (CurrentPlatform is StormPlatform.Wii or StormPlatform.WiiBased)
                ? (uint)(StormKeyMask.R2 | StormKeyMask.Z)
                : (uint)StormKeyMask.Z;
        }

        if ((b & XINPUT_GAMEPAD_DPAD_RIGHT) != 0) mask |= (uint)StormKeyMask.Right;
        if ((b & XINPUT_GAMEPAD_DPAD_LEFT) != 0) mask |= (uint)StormKeyMask.Left;
        if ((b & XINPUT_GAMEPAD_DPAD_UP) != 0) mask |= (uint)StormKeyMask.Up;
        if ((b & XINPUT_GAMEPAD_DPAD_DOWN) != 0) mask |= (uint)StormKeyMask.Down;

        if ((b & XINPUT_GAMEPAD_START) != 0)
        {
            mask |= (CurrentPlatform is StormPlatform.Wii or StormPlatform.WiiBased)
                ? (uint)StormKeyMask.Plus
                : (uint)StormKeyMask.Start;
        }
        if ((b & XINPUT_GAMEPAD_BACK) != 0)
        {
            mask |= CurrentPlatform switch
            {
                StormPlatform.Triforce or StormPlatform.WiiBased => (uint)StormKeyMask.Coin,
                StormPlatform.Wii => (uint)StormKeyMask.Minus,
                _ => (uint)StormKeyMask.Z,
            };
        }
        if ((b & XINPUT_GAMEPAD_LEFT_THUMB) != 0)
        {
            mask |= CurrentPlatform == StormPlatform.Triforce
                ? (uint)StormKeyMask.Service
                : (uint)StormKeyMask.Shake;
        }
        if ((b & XINPUT_GAMEPAD_RIGHT_THUMB) != 0)
        {
            mask |= CurrentPlatform == StormPlatform.Triforce
                ? (uint)StormKeyMask.Test
                : (uint)StormKeyMask.Home;
        }

        _ = xyAsTurbo;
        return new GamepadPollResult(mask, 0, lx, ly, rx, ry, state.Gamepad.bLeftTrigger, state.Gamepad.bRightTrigger);
    }

    public string? DetectActiveToken(uint userIndex = 0)
    {
        if (_xInputGetState == null || userIndex >= 4) return null;
        XINPUT_STATE state = default;
        if (_xInputGetState(userIndex, &state) != 0) return null;

        ushort b = state.Gamepad.wButtons;
        if ((b & XINPUT_GAMEPAD_A) != 0) return "A";
        if ((b & XINPUT_GAMEPAD_B) != 0) return "B";
        if ((b & XINPUT_GAMEPAD_X) != 0) return "X";
        if ((b & XINPUT_GAMEPAD_Y) != 0) return "Y";
        if ((b & XINPUT_GAMEPAD_LEFT_SHOULDER) != 0) return "LB";
        if ((b & XINPUT_GAMEPAD_RIGHT_SHOULDER) != 0) return "RB";
        if ((b & XINPUT_GAMEPAD_START) != 0) return "Start";
        if ((b & XINPUT_GAMEPAD_BACK) != 0) return "Back";
        if ((b & XINPUT_GAMEPAD_LEFT_THUMB) != 0) return "LSClick";
        if ((b & XINPUT_GAMEPAD_RIGHT_THUMB) != 0) return "RSClick";
        if ((b & XINPUT_GAMEPAD_DPAD_UP) != 0) return "DPadUp";
        if ((b & XINPUT_GAMEPAD_DPAD_DOWN) != 0) return "DPadDown";
        if ((b & XINPUT_GAMEPAD_DPAD_LEFT) != 0) return "DPadLeft";
        if ((b & XINPUT_GAMEPAD_DPAD_RIGHT) != 0) return "DPadRight";
        if (state.Gamepad.bLeftTrigger > 120) return "LT";
        if (state.Gamepad.bRightTrigger > 120) return "RT";
        float lx = state.Gamepad.sThumbLX / 32767f;
        float ly = state.Gamepad.sThumbLY / 32767f;
        float rx = state.Gamepad.sThumbRX / 32767f;
        float ry = state.Gamepad.sThumbRY / 32767f;
        if (rx < -0.60f) return "RSLeft";
        if (rx > 0.60f) return "RSRight";
        if (ry > 0.60f) return "RSUp";
        if (ry < -0.60f) return "RSDown";
        if (lx < -0.60f) return "LSLeft";
        if (lx > 0.60f) return "LSRight";
        if (ly > 0.60f) return "LSUp";
        if (ly < -0.60f) return "LSDown";
        return null;
    }

    public bool IsTokenPressed(uint userIndex, string token)
    {
        if (string.IsNullOrWhiteSpace(token) || string.Equals(token, "None", StringComparison.OrdinalIgnoreCase)) return false;
        if (_xInputGetState == null || userIndex >= 4) return false;
        XINPUT_STATE state = default;
        if (_xInputGetState(userIndex, &state) != 0) return false;

        ushort b = state.Gamepad.wButtons;
        float lx = state.Gamepad.sThumbLX / 32767f;
        float ly = state.Gamepad.sThumbLY / 32767f;
        float rx = state.Gamepad.sThumbRX / 32767f;
        float ry = state.Gamepad.sThumbRY / 32767f;
        return token switch
        {
            "A" => (b & XINPUT_GAMEPAD_A) != 0,
            "B" => (b & XINPUT_GAMEPAD_B) != 0,
            "X" => (b & XINPUT_GAMEPAD_X) != 0,
            "Y" => (b & XINPUT_GAMEPAD_Y) != 0,
            "LB" => (b & XINPUT_GAMEPAD_LEFT_SHOULDER) != 0,
            "RB" => (b & XINPUT_GAMEPAD_RIGHT_SHOULDER) != 0,
            "Start" => (b & XINPUT_GAMEPAD_START) != 0,
            "Back" => (b & XINPUT_GAMEPAD_BACK) != 0,
            "LSClick" => (b & XINPUT_GAMEPAD_LEFT_THUMB) != 0,
            "RSClick" => (b & XINPUT_GAMEPAD_RIGHT_THUMB) != 0,
            "DPadUp" => (b & XINPUT_GAMEPAD_DPAD_UP) != 0,
            "DPadDown" => (b & XINPUT_GAMEPAD_DPAD_DOWN) != 0,
            "DPadLeft" => (b & XINPUT_GAMEPAD_DPAD_LEFT) != 0,
            "DPadRight" => (b & XINPUT_GAMEPAD_DPAD_RIGHT) != 0,
            "LT" => state.Gamepad.bLeftTrigger > 120,
            "RT" => state.Gamepad.bRightTrigger > 120,
            "RSLeft" => rx < -0.50f,
            "RSRight" => rx > 0.50f,
            "RSUp" => ry > 0.50f,
            "RSDown" => ry < -0.50f,
            "LSLeft" => lx < -0.50f,
            "LSRight" => lx > 0.50f,
            "LSUp" => ly > 0.50f,
            "LSDown" => ly < -0.50f,
            _ => false,
        };
    }

    public uint PollMask() => PollFullState(false).ButtonMask;

    public void UpdateRumble(float intensity0To1)
    {
        if (_xInputSetState == null) return;

        ushort level = (ushort)Math.Clamp(intensity0To1 * 65535f, 0f, 65535f);
        if (level == _lastMotor) return;
        _lastMotor = level;

        XINPUT_VIBRATION vib = new()
        {
            wLeftMotorSpeed = level,
            wRightMotorSpeed = (ushort)(level * 3 / 4),
        };
        _xInputSetState(0, &vib);
    }

    public void StopRumble() => UpdateRumble(0f);
}
