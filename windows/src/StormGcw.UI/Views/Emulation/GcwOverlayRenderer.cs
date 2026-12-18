// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia;
using Avalonia.Media.Imaging;
using Avalonia.Platform;
using SkiaSharp;
using StormGcw.Core.Configuration;
using StormGcw.Core.Native;

namespace StormGcw.UI.Views.Emulation;

public sealed record ButtonStylePalette(
    string DisplayName,
    SKColor DeckFill,
    SKColor DpadColor,
    SKColor ButtonAFill,
    SKColor ButtonBFill,
    SKColor TriggerFill,
    SKColor StartSelectFill,
    SKColor GlyphColor,
    SKColor GlowColor
);

public enum OverlayStickKind : byte
{
    None = 0,
    LeftStick = 1,
    RightStick = 2,
}

public readonly record struct OverlayHitbox(
    StormKeyMask Key,
    Rect Bounds,
    bool IsTurbo = false,
    OverlayStickKind StickKind = OverlayStickKind.None);

/// <summary>
/// Per-System Overlay & Interactive Button Deck renderer using SkiaSharp.
/// Renders selectable bezel/deck styles and authentic GameCube / Panasonic Q / Wii / Triforce / Wii Arcade controls.
/// </summary>
public static class GcwOverlayRenderer
{
    public static ButtonStylePalette GetButtonPalette(OverlayButtonStyle style) => style switch
    {
        OverlayButtonStyle.GameCubeIndigo => new("GameCube Indigo", new SKColor(28, 24, 56, 155), SKColor.Parse("#1E1B4B"), SKColor.Parse("#10B981"), SKColor.Parse("#EF4444"), SKColor.Parse("#6366F1"), SKColor.Parse("#4B5563"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#818CF8")),
        OverlayButtonStyle.QPlatinum => new("Panasonic Q Platinum", new SKColor(30, 41, 59, 155), SKColor.Parse("#334155"), SKColor.Parse("#10B981"), SKColor.Parse("#EF4444"), SKColor.Parse("#64748B"), SKColor.Parse("#475569"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#38BDF8")),
        OverlayButtonStyle.WiiFrost => new("Wii Frost", new SKColor(15, 23, 42, 145), SKColor.Parse("#E2E8F0"), SKColor.Parse("#06B6D4"), SKColor.Parse("#38BDF8"), SKColor.Parse("#0284C7"), SKColor.Parse("#64748B"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#22D3EE")),
        OverlayButtonStyle.TriforceCrimson => new("Triforce Arcade", new SKColor(67, 20, 7, 155), SKColor.Parse("#1E1B18"), SKColor.Parse("#EA580C"), SKColor.Parse("#FACC15"), SKColor.Parse("#C2410C"), SKColor.Parse("#431407"), SKColor.Parse("#FFF7ED"), SKColor.Parse("#FB923C")),
        OverlayButtonStyle.WiiArcadeBlue => new("Wii Arcade Blue", new SKColor(46, 16, 101, 155), SKColor.Parse("#1E1B4B"), SKColor.Parse("#8B5CF6"), SKColor.Parse("#F43F5E"), SKColor.Parse("#6D28D9"), SKColor.Parse("#3B0764"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#A78BFA")),
        OverlayButtonStyle.ArcadeNeonBlue => new("Arcade Neon Blue", new SKColor(12, 42, 74, 155), SKColor.Parse("#0F172A"), SKColor.Parse("#0284C7"), SKColor.Parse("#0EA5E9"), SKColor.Parse("#F59E0B"), SKColor.Parse("#1E293B"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#38BDF8")),
        OverlayButtonStyle.StormNeon => new("STORM NEON", new SKColor(14, 16, 32, 150), SKColor.Parse("#1E293B"), SKColor.Parse("#6366F1"), SKColor.Parse("#8B5CF6"), SKColor.Parse("#06B6D4"), SKColor.Parse("#334155"), SKColor.Parse("#FFFFFF"), SKColor.Parse("#22D3EE")),
        OverlayButtonStyle.MatteDark => new("Matte Dark", new SKColor(18, 20, 26, 165), SKColor.Parse("#272A35"), SKColor.Parse("#323644"), SKColor.Parse("#323644"), SKColor.Parse("#272A35"), SKColor.Parse("#1F222D"), SKColor.Parse("#E2E8F0"), SKColor.Parse("#94A3B8")),
        OverlayButtonStyle.CrystalGlass => new("Crystal Glass", new SKColor(255, 255, 255, 90), new SKColor(226, 232, 240, 135), new SKColor(56, 189, 248, 150), new SKColor(168, 85, 247, 150), new SKColor(203, 213, 225, 135), new SKColor(148, 163, 184, 135), SKColor.Parse("#FFFFFF"), SKColor.Parse("#38BDF8")),
        OverlayButtonStyle.Cyberpunk => new("Cyberpunk", new SKColor(16, 12, 28, 160), SKColor.Parse("#1F1A38"), SKColor.Parse("#FCEE09"), SKColor.Parse("#FF007F"), SKColor.Parse("#00F0FF"), SKColor.Parse("#312E81"), SKColor.Parse("#0B0A10"), SKColor.Parse("#FF007F")),
        OverlayButtonStyle.Sakura => new("Sakura", new SKColor(80, 28, 52, 145), SKColor.Parse("#FBCFE8"), SKColor.Parse("#F472B6"), SKColor.Parse("#EC4899"), SKColor.Parse("#F9A8D4"), SKColor.Parse("#9D174D"), SKColor.Parse("#FFFFFF"), SKColor.Parse("#F472B6")),
        OverlayButtonStyle.CrimsonGold => new("Crimson Gold", new SKColor(85, 16, 16, 160), SKColor.Parse("#27272A"), SKColor.Parse("#D4AF37"), SKColor.Parse("#D4AF37"), SKColor.Parse("#B45309"), SKColor.Parse("#52525B"), SKColor.Parse("#18181B"), SKColor.Parse("#FACC15")),
        OverlayButtonStyle.EmeraldMint => new("Emerald Mint", new SKColor(20, 83, 45, 150), SKColor.Parse("#15803D"), SKColor.Parse("#BEF264"), SKColor.Parse("#4ADE80"), SKColor.Parse("#22C55E"), SKColor.Parse("#166534"), SKColor.Parse("#052E16"), SKColor.Parse("#84CC16")),
        OverlayButtonStyle.MinimalBlack => new("Minimal Black", new SKColor(12, 13, 18, 170), SKColor.Parse("#1F222A"), SKColor.Parse("#2D323E"), SKColor.Parse("#2D323E"), SKColor.Parse("#374151"), SKColor.Parse("#181A20"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#E2E8F0")),
        OverlayButtonStyle.SmokedGlass => new("Smoked Glass", new SKColor(31, 41, 55, 125), new SKColor(75, 85, 99, 165), new SKColor(107, 114, 128, 175), new SKColor(107, 114, 128, 175), new SKColor(55, 65, 81, 165), new SKColor(31, 41, 55, 170), SKColor.Parse("#F3F4F6"), SKColor.Parse("#9CA3AF")),
        OverlayButtonStyle.StudioCyan => new("Studio Cyan", new SKColor(15, 23, 42, 155), SKColor.Parse("#1E293B"), SKColor.Parse("#06B6D4"), SKColor.Parse("#38BDF8"), SKColor.Parse("#0EA5E9"), SKColor.Parse("#334155"), SKColor.Parse("#FFFFFF"), SKColor.Parse("#22D3EE")),
        _ => new("STORM NEON", new SKColor(14, 16, 32, 150), SKColor.Parse("#1E293B"), SKColor.Parse("#6366F1"), SKColor.Parse("#8B5CF6"), SKColor.Parse("#06B6D4"), SKColor.Parse("#334155"), SKColor.Parse("#FFFFFF"), SKColor.Parse("#22D3EE")),
    };

    public static List<OverlayHitbox> ComputeHitboxes(
        int width,
        int height,
        SystemOverlayProfile profile,
        StormPlatform platform = StormPlatform.None,
        int leftControlMode = 0,
        bool useLeftHandedMode = false)
    {
        var boxes = new List<OverlayHitbox>();
        if (!profile.ShowControlsDeck || width < 120 || height < 120) return boxes;

        double s = Math.Clamp(profile.Scale, 0.5, 2.0);
        double deckH = Math.Clamp(height * 0.21 * s, 84, 170);
        double cy = height - deckH * 0.56;
        bool isArcadePlat = platform is StormPlatform.Triforce or StormPlatform.WiiBased;

        // Left side: Arcade platforms strictly omit D-Pad (Rule 22: 8-Way Lever <-> Floating Stick only)
        double dpadR = Math.Clamp(deckH * 0.28, 22, 42);
        double dpadCx = Math.Clamp(width * 0.068, dpadR + 14, 108);
        double arm = dpadR * 0.72;
        if (!isArcadePlat)
        {
            boxes.Add(new(StormKeyMask.Up, new Rect(dpadCx - arm * 0.5, cy - dpadR, arm, arm)));
            boxes.Add(new(StormKeyMask.Down, new Rect(dpadCx - arm * 0.5, cy + dpadR - arm, arm, arm)));
            boxes.Add(new(StormKeyMask.Left, new Rect(dpadCx - dpadR, cy - arm * 0.5, arm, arm)));
            boxes.Add(new(StormKeyMask.Right, new Rect(dpadCx + dpadR - arm, cy - arm * 0.5, arm, arm)));
        }

        double lStickR = isArcadePlat ? Math.Clamp(deckH * 0.30, 24, 46) : Math.Clamp(deckH * 0.25, 20, 38);
        double lStickCx = isArcadePlat ? Math.Clamp(width * 0.095, lStickR + 16, 132) : (dpadCx + dpadR + lStickR + 14);
        boxes.Add(new(StormKeyMask.None, new Rect(lStickCx - lStickR, cy - lStickR, lStickR * 2, lStickR * 2), StickKind: OverlayStickKind.LeftStick));

        // Right side: Authentic GameCube asymmetric A (large green) + B (small red) + kidney X/Y + C-stick
        double btnR = Math.Clamp(deckH * 0.165, 14, 26);
        bool isGcLike = platform is StormPlatform.GameCube or StormPlatform.PanasonicQ or StormPlatform.None;
        double aBtnR = isGcLike ? btnR * 1.14 : btnR;
        double bBtnR = isGcLike ? btnR * 0.82 : btnR;
        double spacingFactor = Math.Clamp(profile.AbSpacingPercent, 95, 200) / 100.0;
        double distX = btnR * (profile.SeparateABButtons ? 2.50 : 2.25) * spacingFactor;
        double abBaseX = width - Math.Clamp(width * 0.088, btnR * 2.6 + 14, 136);
        double bCx = abBaseX - distX * 0.55;
        double aCx = abBaseX + distX * 0.45;
        double bCy = profile.SeparateABButtons ? cy + btnR * 0.42 : cy + btnR * 0.46;
        double aCy = profile.SeparateABButtons ? cy - btnR * 0.28 : cy - btnR * 0.22;
        boxes.Add(new(StormKeyMask.B, new Rect(bCx - bBtnR, bCy - bBtnR, bBtnR * 2, bBtnR * 2)));
        boxes.Add(new(StormKeyMask.A, new Rect(aCx - aBtnR, aCy - aBtnR, aBtnR * 2, aBtnR * 2)));

        double xyR = Math.Clamp(btnR * 0.78, 12, 22);
        double yCy = Math.Max(8 + xyR, bCy - btnR - xyR - 8);
        double xCy = Math.Max(8 + xyR, aCy - btnR - xyR - 8);
        boxes.Add(new(StormKeyMask.Y, new Rect(bCx - xyR, yCy, xyR * 2, xyR * 2)));
        boxes.Add(new(StormKeyMask.X, new Rect(aCx - xyR, xCy, xyR * 2, xyR * 2)));

        double topRowY = Math.Min(yCy, xCy) - xyR;
        if (profile.ShowTurboButtons)
        {
            double tR = Math.Clamp(btnR * 0.65, 11, 19);
            double gapY = xyR + tR + Math.Clamp(btnR * 0.22, 4, 8);
            double tbCy = Math.Max(8 + tR, yCy - gapY);
            double taCy = Math.Max(8 + tR, xCy - gapY);
            boxes.Add(new(StormKeyMask.B, new Rect(bCx - tR, tbCy - tR, tR * 2, tR * 2), IsTurbo: true));
            boxes.Add(new(StormKeyMask.A, new Rect(aCx - tR, taCy - tR, tR * 2, tR * 2), IsTurbo: true));
            topRowY = Math.Min(tbCy, taCy) - tR;
        }

        double rStickR = Math.Clamp(deckH * 0.24, 19, 36);
        double rStickCx = Math.Max(lStickCx + lStickR + rStickR + 24, bCx - btnR - rStickR - 18);
        boxes.Add(new(StormKeyMask.None, new Rect(rStickCx - rStickR, cy + 4 - rStickR, rStickR * 2, rStickR * 2), StickKind: OverlayStickKind.RightStick));

        double lrW = Math.Clamp(48 * s, 36, 68);
        double lrH = Math.Clamp(18 * s, 14, 22);
        bool isWii = platform is StormPlatform.Wii or StormPlatform.WiiBased;
        double leftShoulderY = Math.Max(8, cy - Math.Max(dpadR, lStickR) - lrH - 10);
        double rightShoulderY = Math.Max(8, topRowY - lrH - 10);
        boxes.Add(new(StormKeyMask.L, new Rect(Math.Max(14, dpadCx - lrW * 0.5), leftShoulderY, lrW, lrH)));
        boxes.Add(new(StormKeyMask.R, new Rect(Math.Min(width - lrW - 14, aCx - lrW * 0.5), rightShoulderY, lrW, lrH)));
        if (isWii)
        {
            boxes.Add(new(StormKeyMask.L2, new Rect(Math.Max(14 + lrW + 8, lStickCx - lrW * 0.5), leftShoulderY, lrW, lrH)));
            boxes.Add(new(StormKeyMask.R2, new Rect(Math.Max(14, bCx - lrW * 0.5), rightShoulderY, lrW, lrH)));
        }

        // Bottom pills (Z/-/SVC & START/+/1P)
        double pillW = Math.Clamp(52 * s, 40, 76);
        double pillH = Math.Clamp(18 * s, 14, 22);
        double pillY = height - pillH - 10;
        boxes.Add(new(isWii ? StormKeyMask.Minus : (platform == StormPlatform.Triforce ? StormKeyMask.Service : StormKeyMask.Z), new Rect(Math.Max(14, (dpadCx + lStickCx) * 0.5 - pillW * 0.5), pillY, pillW, pillH)));
        boxes.Add(new(isWii ? StormKeyMask.Plus : StormKeyMask.Start, new Rect(Math.Min(width - pillW - 14, abBaseX - pillW * 0.5), pillY, pillW, pillH)));

        double auxW = Math.Clamp(60 * s, 44, 86);
        double auxH = Math.Clamp(20 * s, 16, 26);
        double auxY = Math.Max(8, Math.Min(rightShoulderY, leftShoulderY) - auxH - 8);

        if (platform is StormPlatform.Triforce)
        {
            boxes.Add(new(StormKeyMask.Coin, new Rect(18, auxY, auxW, auxH)));
            boxes.Add(new(StormKeyMask.Test, new Rect(width - auxW - 18, auxY, auxW, auxH)));
        }
        else if (isWii)
        {
            boxes.Add(new(StormKeyMask.Z, new Rect(18, auxY, auxW * 0.72, auxH)));
            boxes.Add(new(StormKeyMask.C, new Rect(18 + auxW * 0.72 + 6, auxY, auxW * 0.72, auxH)));
            boxes.Add(new(StormKeyMask.One, new Rect(18 + auxW * 1.44 + 12, auxY, auxW * 0.64, auxH)));
            boxes.Add(new(StormKeyMask.Two, new Rect(18 + auxW * 2.08 + 18, auxY, auxW * 0.64, auxH)));
            boxes.Add(new(StormKeyMask.Home, new Rect(width - auxW * 2 - 24, auxY, auxW, auxH)));
            boxes.Add(new(StormKeyMask.Shake, new Rect(width - auxW - 18, auxY, auxW, auxH)));
            if (platform == StormPlatform.WiiBased)
            {
                boxes.Add(new(StormKeyMask.Coin, new Rect(width * 0.5 - auxW - 6, auxY, auxW, auxH)));
                boxes.Add(new(StormKeyMask.Test, new Rect(width * 0.5 + 6, auxY, auxW, auxH)));
            }
        }
        else
        {
            boxes.Add(new(StormKeyMask.DiscSwap, new Rect(width - auxW - 18, auxY, auxW, auxH)));
        }

        if (useLeftHandedMode)
        {
            for (int i = 0; i < boxes.Count; i++)
            {
                var b = boxes[i];
                var mirrored = new Rect(width - b.Bounds.Right, b.Bounds.Y, b.Bounds.Width, b.Bounds.Height);
                boxes[i] = b with { Bounds = mirrored };
            }
        }

        return boxes;
    }

    public static WriteableBitmap RenderOverlayBitmap(
        int width,
        int height,
        Rect screenRect,
        StormPlatform platform,
        SystemOverlayProfile profile,
        uint pressedMask,
        uint pressedTurboMask = 0,
        bool hideControlsDeck = false,
        float leftStickX = 0f,
        float leftStickY = 0f,
        float rightStickX = 0f,
        float rightStickY = 0f,
        int leftControlMode = 0,
        bool useLeftHandedMode = false)
    {
        int w = Math.Max(64, width);
        int h = Math.Max(64, height);
        var wb = new WriteableBitmap(new PixelSize(w, h), new Vector(96, 96), PixelFormat.Bgra8888, AlphaFormat.Premul);

        using var locked = wb.Lock();
        var info = new SKImageInfo(w, h, SKColorType.Bgra8888, SKAlphaType.Premul);
        using var surface = SKSurface.Create(info, locked.Address, locked.RowBytes);
        var canvas = surface.Canvas;
        canvas.Clear(SKColors.Transparent);

        byte alpha = (byte)Math.Clamp((int)(profile.Opacity * 255f), 25, 255);
        var pal = GetButtonPalette(profile.ButtonStyle);

        // 1. Optional LCD Bezel Frame Overlay around screenRect
        DrawBezelOverlay(canvas, screenRect, profile.OverlayLayout, pal, alpha);

        // 2. Interactive / Live Status Button Deck
        if (profile.ShowControlsDeck && !hideControlsDeck)
        {
            var hitboxes = ComputeHitboxes(w, h, profile, platform, leftControlMode, useLeftHandedMode);
            DrawButtonDeck(canvas, w, h, profile, pal, hitboxes, pressedMask, alpha, platform, pressedTurboMask, leftStickX, leftStickY, rightStickX, rightStickY);
        }

        canvas.Flush();
        return wb;
    }

    public static WriteableBitmap RenderPreviewBitmap(int width, int height, StormPlatform platform, SystemOverlayProfile profile)
    {
        var wb = new WriteableBitmap(new PixelSize(width, height), new Vector(96, 96), PixelFormat.Bgra8888, AlphaFormat.Premul);
        using var locked = wb.Lock();
        var info = new SKImageInfo(width, height, SKColorType.Bgra8888, SKAlphaType.Premul);
        using var surface = SKSurface.Create(info, locked.Address, locked.RowBytes);
        var canvas = surface.Canvas;
        canvas.Clear(SKColor.Parse("#0B0D16"));

        var pal = GetButtonPalette(profile.ButtonStyle);
        var screenRect = new Rect(18, 10, width - 36, height * 0.50);
        DrawBezelOverlay(canvas, screenRect, profile.OverlayLayout, pal, 240);

        if (profile.ShowControlsDeck)
        {
            var miniProfile = new SystemOverlayProfile
            {
                OverlayLayout = profile.OverlayLayout,
                ButtonStyle = profile.ButtonStyle,
                Opacity = profile.Opacity,
                Scale = 0.72f,
                ShowControlsDeck = true,
                ShowPlatformActions = profile.ShowPlatformActions,
                SeparateABButtons = profile.SeparateABButtons,
                AbSpacingPercent = profile.AbSpacingPercent
            };
            var hitboxes = ComputeHitboxes(width, height, miniProfile, platform);
            DrawButtonDeck(canvas, width, height, miniProfile, pal, hitboxes, (uint)(StormKeyMask.A | StormKeyMask.Right), 240, platform);
        }

        canvas.Flush();
        return wb;
    }

    private static void DrawBezelOverlay(SKCanvas canvas, Rect screenRect, OverlayBezelStyle style, ButtonStylePalette pal, byte alpha)
    {
        if (style == OverlayBezelStyle.None) return;

        var r = new SKRect((float)screenRect.X - 4, (float)screenRect.Y - 4, (float)screenRect.Right + 4, (float)screenRect.Bottom + 4);
        var rr = new SKRoundRect(r, 8f, 8f);

        using var stroke = new SKPaint
        {
            Style = SKPaintStyle.Stroke,
            StrokeWidth = style is OverlayBezelStyle.StormNeonDeck or OverlayBezelStyle.CyberGrid ? 2.4f : 1.5f,
            Color = (style is OverlayBezelStyle.StormNeonDeck or OverlayBezelStyle.CyberGrid ? pal.GlowColor : SKColor.Parse("#94A3B8")).WithAlpha(alpha),
            IsAntialias = true
        };
        canvas.DrawRoundRect(rr, stroke);

        if (style == OverlayBezelStyle.StormNeonDeck)
        {
            using var glow = new SKPaint
            {
                Style = SKPaintStyle.Stroke,
                StrokeWidth = 4f,
                Color = pal.GlowColor.WithAlpha((byte)(alpha / 3)),
                MaskFilter = SKMaskFilter.CreateBlur(SKBlurStyle.Normal, 5f),
                IsAntialias = true
            };
            canvas.DrawRoundRect(rr, glow);
        }
        else if (style == OverlayBezelStyle.CyberGrid)
        {
            using var cornerPaint = new SKPaint { Color = pal.GlowColor.WithAlpha(alpha), StrokeWidth = 3f, IsAntialias = true };
            float cl = 14f;
            canvas.DrawLine(r.Left, r.Top, r.Left + cl, r.Top, cornerPaint);
            canvas.DrawLine(r.Left, r.Top, r.Left, r.Top + cl, cornerPaint);
            canvas.DrawLine(r.Right - cl, r.Top, r.Right, r.Top, cornerPaint);
            canvas.DrawLine(r.Right, r.Top, r.Right, r.Top + cl, cornerPaint);
            canvas.DrawLine(r.Left, r.Bottom, r.Left + cl, r.Bottom, cornerPaint);
            canvas.DrawLine(r.Left, r.Bottom - cl, r.Left, r.Bottom, cornerPaint);
            canvas.DrawLine(r.Right - cl, r.Bottom, r.Right, r.Bottom, cornerPaint);
            canvas.DrawLine(r.Right, r.Bottom - cl, r.Right, r.Bottom, cornerPaint);
        }
    }

    private static void DrawButtonDeck(
        SKCanvas canvas,
        int w,
        int h,
        SystemOverlayProfile profile,
        ButtonStylePalette pal,
        List<OverlayHitbox> hitboxes,
        uint pressedMask,
        byte alpha,
        StormPlatform platform,
        uint pressedTurboMask = 0,
        float leftStickX = 0f,
        float leftStickY = 0f,
        float rightStickX = 0f,
        float rightStickY = 0f)
    {
        if (profile.OverlayLayout is OverlayBezelStyle.GlassDeck or OverlayBezelStyle.StormNeonDeck or OverlayBezelStyle.RetroPlastic)
        {
            float deckH = (float)Math.Clamp(h * 0.19 * profile.Scale, 60, 150);
            var deckRect = new SKRect(10, h - deckH - 4, w - 10, h - 4);
            var deckColor = pal.DeckFill.WithAlpha((byte)Math.Clamp((int)(pal.DeckFill.Alpha * (alpha / 255f)), 25, 210));
            using var deckPaint = new SKPaint { Color = deckColor, IsAntialias = true };
            canvas.DrawRoundRect(new SKRoundRect(deckRect, 14f), deckPaint);

            using var rim = new SKPaint
            {
                Style = SKPaintStyle.Stroke,
                StrokeWidth = 1.2f,
                Color = pal.GlowColor.WithAlpha((byte)(alpha * 0.45)),
                IsAntialias = true
            };
            canvas.DrawRoundRect(new SKRoundRect(deckRect, 14f), rim);
        }

        foreach (var box in hitboxes)
        {
            var r = new SKRect((float)box.Bounds.X, (float)box.Bounds.Y, (float)box.Bounds.Right, (float)box.Bounds.Bottom);
            if (box.StickKind != OverlayStickKind.None)
            {
                bool isRight = box.StickKind == OverlayStickKind.RightStick;
                float sx = isRight ? rightStickX : leftStickX;
                float sy = isRight ? rightStickY : leftStickY;
                bool isArcadePlat = platform is StormPlatform.Triforce or StormPlatform.WiiBased;
                string badge = isRight ? "C" : (isArcadePlat ? "STK" : "L");
                SKColor? stickOverride = isRight && platform is StormPlatform.GameCube or StormPlatform.PanasonicQ or StormPlatform.None
                    ? SKColor.Parse("#EAB308")
                    : null;
                DrawAnalogStick(canvas, r.MidX, r.MidY, r.Width * 0.48f, pal, alpha, badge, sx, sy, stickOverride);
                continue;
            }
            if (box.IsTurbo)
            {
                bool tPressed = (pressedTurboMask & (uint)box.Key) != 0;
                SKColor tFill = tPressed ? pal.GlowColor : SKColor.Parse("#D97706");
                string tLabel = box.Key == StormKeyMask.A ? "TA" : "TB";
                DrawRoundButton(canvas, r.MidX, r.MidY, r.Width * 0.46f, tFill.WithAlpha(alpha), pal.GlyphColor.WithAlpha(alpha), tLabel, tPressed, pal.GlowColor);
                continue;
            }

            bool pressed = (pressedMask & (uint)box.Key) != 0;

            if (box.Key is StormKeyMask.A or StormKeyMask.B or StormKeyMask.X or StormKeyMask.Y)
            {
                SKColor fill = box.Key switch
                {
                    StormKeyMask.A => pal.ButtonAFill,
                    StormKeyMask.B => pal.ButtonBFill,
                    _ => pal.TriggerFill,
                };
                if (pressed) fill = pal.GlowColor;
                string label = box.Key switch
                {
                    StormKeyMask.A => "A",
                    StormKeyMask.B => "B",
                    StormKeyMask.X => "X",
                    _ => "Y",
                };
                DrawRoundButton(canvas, r.MidX, r.MidY, r.Width * 0.46f, fill.WithAlpha(alpha), pal.GlyphColor.WithAlpha(alpha), label, pressed, pal.GlowColor);
            }
            else if (box.Key is StormKeyMask.Start or StormKeyMask.Z or StormKeyMask.L or StormKeyMask.R or StormKeyMask.L2 or StormKeyMask.R2 or StormKeyMask.C or StormKeyMask.One or StormKeyMask.Two or StormKeyMask.Minus or StormKeyMask.Plus or StormKeyMask.Power)
            {
                SKColor fill = pressed ? pal.GlowColor : (box.Key == StormKeyMask.Z && platform is StormPlatform.GameCube or StormPlatform.PanasonicQ ? SKColor.Parse("#8B5CF6") : pal.StartSelectFill);
                string label = box.Key switch
                {
                    StormKeyMask.Start => platform == StormPlatform.Triforce ? "1P" : "START",
                    StormKeyMask.Z => "Z",
                    StormKeyMask.C => "C",
                    StormKeyMask.One => "1",
                    StormKeyMask.Two => "2",
                    StormKeyMask.L => "L",
                    StormKeyMask.R => "R",
                    StormKeyMask.L2 => "ZL",
                    StormKeyMask.R2 => "ZR",
                    StormKeyMask.Minus => "-",
                    StormKeyMask.Plus => "+",
                    _ => "PWR",
                };
                DrawPillButton(canvas, r, fill.WithAlpha(alpha), pal.GlyphColor.WithAlpha(alpha), label, pressed, pal.GlowColor);
            }
            else if (box.Key is StormKeyMask.DiscSwap or StormKeyMask.Home or StormKeyMask.Shake or StormKeyMask.Coin or StormKeyMask.Service or StormKeyMask.Test)
            {
                SKColor fill = pressed ? pal.GlowColor : pal.TriggerFill;
                string label = box.Key switch
                {
                    StormKeyMask.DiscSwap => "DISC",
                    StormKeyMask.Home => "HOME",
                    StormKeyMask.Shake => "SHAKE",
                    StormKeyMask.Service => "SVC",
                    StormKeyMask.Test => "TEST",
                    _ => "COIN",
                };
                DrawPillButton(canvas, r, fill.WithAlpha(alpha), pal.GlyphColor.WithAlpha(alpha), label, pressed, pal.GlowColor);
            }
            else
            {
                SKColor fill = pressed ? pal.GlowColor : pal.DpadColor;
                string arrow = box.Key switch
                {
                    StormKeyMask.Up => "^",
                    StormKeyMask.Down => "v",
                    StormKeyMask.Left => "<",
                    _ => ">",
                };
                DrawDpadSegment(canvas, r, fill.WithAlpha(alpha), pal.GlyphColor.WithAlpha(alpha), arrow, pressed);
            }
        }
    }

    private static void DrawAnalogStick(SKCanvas canvas, float cx, float cy, float radius, ButtonStylePalette pal, byte alpha, string badge, float normX, float normY, SKColor? capOverride = null)
    {
        bool active = MathF.Abs(normX) > 0.05f || MathF.Abs(normY) > 0.05f;
        using (var basePaint = new SKPaint { Color = pal.DpadColor.WithAlpha((byte)(alpha * 0.72f)), IsAntialias = true })
        {
            canvas.DrawCircle(cx, cy, radius, basePaint);
        }
        using (var rim = new SKPaint { Style = SKPaintStyle.Stroke, StrokeWidth = 1.4f, Color = (active ? pal.GlowColor : SKColors.White).WithAlpha(alpha), IsAntialias = true })
        {
            canvas.DrawCircle(cx, cy, radius, rim);
        }
        float travel = radius * 0.42f;
        float tx = cx + Math.Clamp(normX, -1f, 1f) * travel;
        float ty = cy + Math.Clamp(normY, -1f, 1f) * travel;
        float thumbR = radius * 0.58f;
        SKColor capColor = (active ? pal.GlowColor : (capOverride ?? pal.ButtonAFill)).WithAlpha(alpha);
        DrawRoundButton(canvas, tx, ty, thumbR, capColor, pal.GlyphColor.WithAlpha(alpha), badge, active, pal.GlowColor);
    }

    private static void DrawRoundButton(SKCanvas canvas, float cx, float cy, float radius, SKColor fill, SKColor glyphCol, string text, bool pressed, SKColor glow)
    {
        if (pressed)
        {
            using var gp = new SKPaint { Color = glow.WithAlpha(160), MaskFilter = SKMaskFilter.CreateBlur(SKBlurStyle.Normal, 6f), IsAntialias = true };
            canvas.DrawCircle(cx, cy, radius + 3f, gp);
        }
        using (var p = new SKPaint
        {
            Shader = SKShader.CreateRadialGradient(new SKPoint(cx - radius * 0.25f, cy - radius * 0.25f), radius * 1.3f, [fill, new SKColor((byte)(fill.Red * 0.65), (byte)(fill.Green * 0.65), (byte)(fill.Blue * 0.65), fill.Alpha)], SKShaderTileMode.Clamp),
            IsAntialias = true
        })
        {
            canvas.DrawCircle(cx, cy, radius, p);
        }
        using var border = new SKPaint { Style = SKPaintStyle.Stroke, StrokeWidth = 1.4f, Color = new SKColor((byte)(255), (byte)(255), (byte)(255), (byte)(140)), IsAntialias = true };
        canvas.DrawCircle(cx, cy, radius, border);

        using var tf = SKTypeface.FromFamilyName("Segoe UI", SKFontStyleWeight.Bold, SKFontStyleWidth.Normal, SKFontStyleSlant.Upright);
        using var font = new SKFont(tf, Math.Max(10f, radius * 0.92f));
        using var tp = new SKPaint { Color = glyphCol, IsAntialias = true };
        var fm = font.Metrics;
        float textY = cy - (fm.Ascent + fm.Descent) * 0.5f;
        canvas.DrawText(text, cx, textY, SKTextAlign.Center, font, tp);
    }

    private static void DrawPillButton(SKCanvas canvas, SKRect rect, SKColor fill, SKColor glyphCol, string text, bool pressed, SKColor glow)
    {
        if (pressed)
        {
            using var gp = new SKPaint { Color = glow.WithAlpha(150), MaskFilter = SKMaskFilter.CreateBlur(SKBlurStyle.Normal, 5f), IsAntialias = true };
            canvas.DrawRoundRect(new SKRoundRect(rect, rect.Height * 0.5f), gp);
        }
        using var p = new SKPaint { Color = fill, IsAntialias = true };
        canvas.DrawRoundRect(new SKRoundRect(rect, rect.Height * 0.5f), p);
        using var border = new SKPaint { Style = SKPaintStyle.Stroke, StrokeWidth = 1.1f, Color = new SKColor((byte)(255), (byte)(255), (byte)(255), (byte)(130)), IsAntialias = true };
        canvas.DrawRoundRect(new SKRoundRect(rect, rect.Height * 0.5f), border);

        using var tf = SKTypeface.FromFamilyName("Segoe UI", SKFontStyleWeight.Bold, SKFontStyleWidth.Normal, SKFontStyleSlant.Upright);
        using var font = new SKFont(tf, Math.Clamp(rect.Height * 0.56f, 8.5f, 12f));
        using var tp = new SKPaint { Color = glyphCol, IsAntialias = true };
        var fm = font.Metrics;
        float textY = rect.MidY - (fm.Ascent + fm.Descent) * 0.5f;
        canvas.DrawText(text, rect.MidX, textY, SKTextAlign.Center, font, tp);
    }

    private static void DrawDpadSegment(SKCanvas canvas, SKRect rect, SKColor fill, SKColor glyphCol, string arrow, bool pressed)
    {
        using var p = new SKPaint { Color = fill, IsAntialias = true };
        canvas.DrawRoundRect(new SKRoundRect(rect, 5f), p);
        using var border = new SKPaint { Style = SKPaintStyle.Stroke, StrokeWidth = pressed ? 1.6f : 1.0f, Color = new SKColor((byte)(255), (byte)(255), (byte)(255), (byte)(110)), IsAntialias = true };
        canvas.DrawRoundRect(new SKRoundRect(rect, 5f), border);

        using var tf = SKTypeface.FromFamilyName("Consolas", SKFontStyleWeight.Bold, SKFontStyleWidth.Normal, SKFontStyleSlant.Upright);
        using var font = new SKFont(tf, Math.Clamp(rect.Height * 0.56f, 9f, 13f));
        using var tp = new SKPaint { Color = glyphCol, IsAntialias = true };
        var fm = font.Metrics;
        float textY = rect.MidY - (fm.Ascent + fm.Descent) * 0.5f;
        canvas.DrawText(arrow, rect.MidX, textY, SKTextAlign.Center, font, tp);
    }
}
