// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Globalization;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Input;
using Avalonia.Media;
using Avalonia.Rendering.SceneGraph;
using Avalonia.Skia;
using SkiaSharp;

namespace StormGcw.UI.Views.Emulation;

/// <summary>
/// Unified 3-gesture state machine for Fast-Forward and Rewind hotkeys (Rule 27):
/// - Single short tap (< 260ms): Toggle ON / OFF
/// - Press-and-hold (>= 260ms): Momentary active while held, turns OFF on release (NO radial wheel)
/// - Fast double-tap (<= 280ms): Restores pre-tap state cleanly and opens Circular Speed Radial Wheel
/// </summary>
public sealed class SpeedHotkeyGestureController
{
    public const long HoldThresholdMs = 260;
    public const long DoubleTapWindowMs = 280;

    private readonly long _holdThresholdMs;
    private readonly long _doubleTapWindowMs;
    private readonly Func<bool> _isCurrentlyActive;
    private readonly Action<bool> _onActiveChanged;
    private readonly Action _onOpenRadialMenu;

    private bool _isPressed;
    private long _pressStartMs;
    private bool _becameHold;
    private bool _stateBeforePress;
    private bool _awaitingSecondTap;
    private bool _isSecondTapCandidate;
    private long _lastTapUpMs;
    private bool _preFirstTapActiveState;

    public SpeedHotkeyGestureController(
        Func<bool> isCurrentlyActive,
        Action<bool> onActiveChanged,
        Action onOpenRadialMenu,
        long holdThresholdMs = HoldThresholdMs,
        long doubleTapWindowMs = DoubleTapWindowMs)
    {
        _isCurrentlyActive = isCurrentlyActive;
        _onActiveChanged = onActiveChanged;
        _onOpenRadialMenu = onOpenRadialMenu;
        _holdThresholdMs = holdThresholdMs;
        _doubleTapWindowMs = doubleTapWindowMs;
    }

    public bool IsHoldingMomentary => _isPressed && _becameHold;

    public void OnPressDown(long nowMs)
    {
        _isPressed = true;
        _pressStartMs = nowMs;
        _becameHold = false;

        if (_awaitingSecondTap && (nowMs - _lastTapUpMs) <= _doubleTapWindowMs)
        {
            _isSecondTapCandidate = true;
            _awaitingSecondTap = false;
        }
        else
        {
            _isSecondTapCandidate = false;
            _awaitingSecondTap = false;
            _stateBeforePress = _isCurrentlyActive();
        }
    }

    public void OnHoldTimerElapsed()
    {
        if (!_isPressed || _becameHold) return;
        _becameHold = true;
        _isSecondTapCandidate = false;
        _awaitingSecondTap = false;
        _onActiveChanged(true);
    }

    public void OnPressUp(long nowMs)
    {
        if (!_isPressed) return;
        _isPressed = false;
        long heldDuration = nowMs - _pressStartMs;

        if (_becameHold || heldDuration >= _holdThresholdMs)
        {
            _becameHold = false;
            _isSecondTapCandidate = false;
            _awaitingSecondTap = false;
            _onActiveChanged(false);
            return;
        }

        if (_isSecondTapCandidate)
        {
            _isSecondTapCandidate = false;
            _awaitingSecondTap = false;
            _onActiveChanged(_preFirstTapActiveState);
            _onOpenRadialMenu();
            return;
        }

        _preFirstTapActiveState = _stateBeforePress;
        _lastTapUpMs = nowMs;
        _awaitingSecondTap = true;
        _onActiveChanged(!_stateBeforePress);
    }

    public void OnCancel()
    {
        bool wasHold = _becameHold;
        _isPressed = false;
        _becameHold = false;
        _isSecondTapCandidate = false;
        _awaitingSecondTap = false;
        if (wasHold)
        {
            _onActiveChanged(false);
        }
    }

    public void Reset()
    {
        _isPressed = false;
        _becameHold = false;
        _isSecondTapCandidate = false;
        _awaitingSecondTap = false;
    }
}

/// <summary>
/// Circular Speed Radial Wheel overlay for Windows Fast-Forward (1.5x..8x) and Rewind (0.5x..4x).
/// </summary>
public sealed class SpeedRadialWheelOverlay : Control
{
    public static readonly float[] FastForwardPresets = [1.5f, 2.0f, 3.0f, 4.0f, 6.0f, 8.0f];
    public static readonly float[] RewindPresets = [0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f];

    private const float WheelRadius = 104f;
    private const float HubRatio = 0.36f;

    private string _title = string.Empty;
    private float[] _presets = FastForwardPresets;
    private float _currentSpeed = 2.0f;
    private Color _accent = Color.Parse("#F59E0B");
    private Action<float>? _onSelected;
    private int? _hoveredIndex;

    public SpeedRadialWheelOverlay()
    {
        IsVisible = false;
        HorizontalAlignment = Avalonia.Layout.HorizontalAlignment.Stretch;
        VerticalAlignment = Avalonia.Layout.VerticalAlignment.Stretch;
        Cursor = new Cursor(StandardCursorType.Hand);
    }

    public void Open(string title, float[] presets, float currentSpeed, Color accent, Action<float> onSelected)
    {
        _title = title;
        _presets = presets;
        _currentSpeed = currentSpeed;
        _accent = accent;
        _onSelected = onSelected;
        _hoveredIndex = null;
        IsVisible = true;
        InvalidateVisual();
    }

    public void Dismiss()
    {
        IsVisible = false;
        _hoveredIndex = null;
        _onSelected = null;
    }

    protected override void OnPointerMoved(PointerEventArgs e)
    {
        base.OnPointerMoved(e);
        if (!IsVisible) return;
        int? next = HitTestSector(e.GetPosition(this));
        if (next != _hoveredIndex)
        {
            _hoveredIndex = next;
            InvalidateVisual();
        }
    }

    protected override void OnPointerPressed(PointerPressedEventArgs e)
    {
        base.OnPointerPressed(e);
        if (!IsVisible) return;
        int? hit = HitTestSector(e.GetPosition(this));
        if (hit.HasValue && hit.Value >= 0 && hit.Value < _presets.Length)
        {
            float chosen = _presets[hit.Value];
            var cb = _onSelected;
            Dismiss();
            cb?.Invoke(chosen);
        }
        else
        {
            Dismiss();
        }
        e.Handled = true;
    }

    private int? HitTestSector(Point p)
    {
        double cx = Bounds.Width * 0.5;
        double cy = Bounds.Height * 0.5;
        double dx = p.X - cx;
        double dy = p.Y - cy;
        double dist = Math.Sqrt(dx * dx + dy * dy);
        if (dist < WheelRadius * HubRatio || dist > WheelRadius * 1.45) return null;
        double deg = ((Math.Atan2(dy, dx) * 180.0 / Math.PI) + 360.0) % 360.0;
        double shifted = (deg - 240.0 + 360.0) % 360.0;
        return Math.Clamp((int)(shifted / 60.0), 0, _presets.Length - 1);
    }

    private static string FormatSpeed(float s) =>
        Math.Abs(s % 1f) < 0.01f
            ? $"{(int)Math.Round(s)}x"
            : $"{s.ToString("0.0", CultureInfo.InvariantCulture)}x";

    private int FindClosestPresetIndex()
    {
        int bestIdx = 0;
        float bestDiff = float.MaxValue;
        for (int i = 0; i < _presets.Length; i++)
        {
            float d = Math.Abs(_presets[i] - _currentSpeed);
            if (d < bestDiff)
            {
                bestDiff = d;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    public override void Render(DrawingContext context)
    {
        if (!IsVisible || Bounds.Width < 20 || Bounds.Height < 20) return;
        var bounds = new Rect(0, 0, Bounds.Width, Bounds.Height);
        var skAccent = new SKColor(_accent.R, _accent.G, _accent.B, _accent.A);
        context.Custom(new WheelDrawOp(bounds, _title, _presets, _currentSpeed, FindClosestPresetIndex(), _hoveredIndex, skAccent));
    }

    private sealed class WheelDrawOp(
        Rect bounds,
        string title,
        float[] presets,
        float currentSpeed,
        int activeIdx,
        int? hoveredIdx,
        SKColor accent) : ICustomDrawOperation
    {
        public Rect Bounds { get; } = bounds;
        public bool HitTest(Point p) => Bounds.Contains(p);
        public bool Equals(ICustomDrawOperation? other) => false;
        public void Dispose() { }

        public void Render(ImmediateDrawingContext context)
        {
            var leaseFeature = context.TryGetFeature<ISkiaSharpApiLeaseFeature>();
            if (leaseFeature == null) return;
            using var lease = leaseFeature.Lease();
            var canvas = lease.SkCanvas;

            float cx = (float)(Bounds.Width * 0.5);
            float cy = (float)(Bounds.Height * 0.5);
            float r = WheelRadius;
            float hubR = r * HubRatio;

            using var dimPaint = new SKPaint { Color = new SKColor(4, 7, 14, 120) };
            canvas.DrawRect(SKRect.Create(0, 0, (float)Bounds.Width, (float)Bounds.Height), dimPaint);

            using var bgPaint = new SKPaint
            {
                IsAntialias = true,
                Shader = SKShader.CreateRadialGradient(
                    new SKPoint(cx, cy),
                    r,
                    [new SKColor(11, 17, 32, 244), new SKColor(7, 11, 20, 236)],
                    SKShaderTileMode.Clamp),
            };
            canvas.DrawCircle(cx, cy, r, bgPaint);

            var oval = new SKRect(cx - r, cy - r, cx + r, cy + r);
            using var linePaint = new SKPaint { Color = new SKColor(255, 255, 255, 36), StrokeWidth = 1.2f, IsAntialias = true };
            using var labelFont = new SKFont(SKTypeface.Default, 13f);
            using var titleFont = new SKFont(SKTypeface.Default, 10f);
            using var hubSpeedFont = new SKFont(SKTypeface.Default, 14f);
            using var textPaint = new SKPaint { IsAntialias = true, Color = SKColors.White };

            for (int i = 0; i < presets.Length; i++)
            {
                float startDeg = -120f + i * 60f;
                bool isHov = hoveredIdx == i;
                bool isAct = activeIdx == i;
                if (isHov || isAct)
                {
                    using var arcPaint = new SKPaint
                    {
                        IsAntialias = true,
                        Color = new SKColor(accent.Red, accent.Green, accent.Blue, (byte)(isHov ? 92 : 36)),
                        Style = SKPaintStyle.Fill,
                    };
                    using var path = new SKPath();
                    path.MoveTo(cx, cy);
                    path.ArcTo(oval, startDeg, 60f, false);
                    path.Close();
                    canvas.DrawPath(path, arcPaint);
                }
                if (isHov)
                {
                    using var hovStroke = new SKPaint
                    {
                        IsAntialias = true,
                        Color = accent,
                        StrokeWidth = 3f,
                        StrokeCap = SKStrokeCap.Round,
                        Style = SKPaintStyle.Stroke,
                    };
                    using var arcPath = new SKPath();
                    arcPath.AddArc(oval, startDeg + 2f, 56f);
                    canvas.DrawPath(arcPath, hovStroke);
                }

                double rad = startDeg * Math.PI / 180.0;
                canvas.DrawLine(
                    cx + hubR * (float)Math.Cos(rad),
                    cy + hubR * (float)Math.Sin(rad),
                    cx + r * (float)Math.Cos(rad),
                    cy + r * (float)Math.Sin(rad),
                    linePaint);

                double midRad = (startDeg + 30f) * Math.PI / 180.0;
                float ringR = r * 0.67f;
                float lx = cx + ringR * (float)Math.Cos(midRad);
                float ly = cy + ringR * (float)Math.Sin(midRad);
                textPaint.Color = (isHov || isAct) ? SKColors.White : new SKColor(203, 213, 225);
                canvas.DrawText(FormatSpeed(presets[i]), lx, ly + 4.5f, SKTextAlign.Center, labelFont, textPaint);
            }

            using var outerRing = new SKPaint { IsAntialias = true, Color = new SKColor(accent.Red, accent.Green, accent.Blue, 140), StrokeWidth = 1.6f, Style = SKPaintStyle.Stroke };
            canvas.DrawCircle(cx, cy, r, outerRing);

            using var hubFill = new SKPaint { IsAntialias = true, Color = new SKColor(14, 21, 37, 250) };
            canvas.DrawCircle(cx, cy, hubR, hubFill);
            using var hubStroke = new SKPaint { IsAntialias = true, Color = new SKColor(accent.Red, accent.Green, accent.Blue, 190), StrokeWidth = 1.6f, Style = SKPaintStyle.Stroke };
            canvas.DrawCircle(cx, cy, hubR, hubStroke);

            float shown = hoveredIdx.HasValue && hoveredIdx.Value >= 0 && hoveredIdx.Value < presets.Length
                ? presets[hoveredIdx.Value]
                : currentSpeed;
            textPaint.Color = accent;
            canvas.DrawText(title, cx, cy - 5f, SKTextAlign.Center, titleFont, textPaint);
            textPaint.Color = SKColors.White;
            canvas.DrawText(FormatSpeed(shown), cx, cy + 12f, SKTextAlign.Center, hubSpeedFont, textPaint);
        }
    }
}
