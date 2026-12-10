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
/// controller 0 to STORM GCW button masks, analog sticks, triggers, and rumble motors.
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

    public GamepadPollResult PollFullState(bool xyAsTurbo)
    {
        if (_xInputGetState == null)
        {
            IsConnected = false;
            return default;
        }

        XINPUT_STATE state = default;
        if (_xInputGetState(0, &state) != 0)
        {
            IsConnected = false;
            return default;
        }

        IsConnected = true;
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
