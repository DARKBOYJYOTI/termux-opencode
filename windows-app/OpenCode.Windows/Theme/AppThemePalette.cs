using Microsoft.UI;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Windows.UI;

namespace OpenCode.Windows.Theme;

/// <summary>
/// Exact 4 color palettes mirroring Android Theme.kt (Claude, Gemini, OpenCode, ChatGPT)
/// plus official OpenCode agent accent colors and hover-safe button brush helpers.
/// </summary>
public sealed record AppThemePalette(
    string Id,
    string DisplayName,
    Color Canvas,
    Color Sidebar,
    Color Card,
    Color CardHover,
    Color CodeSurface,
    Color Border,
    Color Divider,
    Color Accent,
    Color AccentHover,
    Color AccentContainer,
    Color OnAccentContainer,
    Color OnAccent,
    Color TextPrimary,
    Color TextSecondary)
{
    public static readonly FontFamily UiFont = new("/Assets/Fonts/Inter.ttf#Inter");
    public static readonly FontFamily MonoFont = new("/Assets/Fonts/JetBrainsMono.ttf#JetBrains Mono");

    public static readonly Color Emerald = Color.FromArgb(255, 34, 197, 94);
    public static readonly Color Amber = Color.FromArgb(255, 245, 158, 11);
    public static readonly Color Coral = Color.FromArgb(255, 239, 68, 68);
    public static readonly Color Violet = Color.FromArgb(255, 139, 92, 246);

    public static readonly AppThemePalette Claude = new(
        Id: "claude",
        DisplayName: "Claude",
        Canvas: Color.FromArgb(255, 31, 30, 28),          // #1F1E1C
        Sidebar: Color.FromArgb(255, 24, 23, 21),         // #181715
        Card: Color.FromArgb(255, 42, 41, 38),            // #2A2926
        CardHover: Color.FromArgb(255, 53, 52, 48),       // #353430
        CodeSurface: Color.FromArgb(255, 22, 21, 19),     // #161513
        Border: Color.FromArgb(255, 58, 56, 52),          // #3A3834
        Divider: Color.FromArgb(255, 44, 43, 40),         // #2C2B28
        Accent: Color.FromArgb(255, 217, 119, 87),        // #D97757
        AccentHover: Color.FromArgb(255, 228, 134, 103),  // #E48667
        AccentContainer: Color.FromArgb(255, 52, 34, 27), // #34221B
        OnAccentContainer: Color.FromArgb(255, 253, 230, 220),
        OnAccent: Colors.White,
        TextPrimary: Color.FromArgb(255, 238, 236, 226),  // #EEECE2
        TextSecondary: Color.FromArgb(255, 166, 164, 156));

    public static readonly AppThemePalette Gemini = new(
        Id: "gemini",
        DisplayName: "Gemini",
        Canvas: Color.FromArgb(255, 19, 19, 20),          // #131314
        Sidebar: Color.FromArgb(255, 14, 14, 15),         // #0E0E0F
        Card: Color.FromArgb(255, 30, 31, 32),            // #1E1F20
        CardHover: Color.FromArgb(255, 40, 42, 44),       // #282A2C
        CodeSurface: Color.FromArgb(255, 12, 12, 14),     // #0C0C0E
        Border: Color.FromArgb(255, 51, 53, 55),          // #333537
        Divider: Color.FromArgb(255, 36, 38, 40),         // #242628
        Accent: Color.FromArgb(255, 168, 199, 250),       // #A8C7FA
        AccentHover: Color.FromArgb(255, 189, 214, 252),  // #BDD6FC
        AccentContainer: Color.FromArgb(255, 27, 44, 71), // #1B2C47
        OnAccentContainer: Color.FromArgb(255, 211, 227, 253),
        OnAccent: Color.FromArgb(255, 6, 46, 111),        // #062E6F
        TextPrimary: Color.FromArgb(255, 227, 227, 227),  // #E3E3E3
        TextSecondary: Color.FromArgb(255, 196, 199, 197));

    public static readonly AppThemePalette OpenCode = new(
        Id: "opencode",
        DisplayName: "OpenCode",
        Canvas: Color.FromArgb(255, 20, 20, 20),          // #141414
        Sidebar: Color.FromArgb(255, 15, 15, 15),         // #0F0F0F
        Card: Color.FromArgb(255, 30, 30, 30),            // #1E1E1E
        CardHover: Color.FromArgb(255, 38, 38, 38),       // #262626
        CodeSurface: Color.FromArgb(255, 12, 12, 12),     // #0C0C0C
        Border: Color.FromArgb(255, 46, 46, 46),          // #2E2E2E
        Divider: Color.FromArgb(255, 36, 36, 36),         // #242424
        Accent: Color.FromArgb(255, 92, 156, 245),        // #5C9CF5
        AccentHover: Color.FromArgb(255, 115, 172, 250),  // #73ACFA
        AccentContainer: Color.FromArgb(255, 26, 40, 66), // #1A2842
        OnAccentContainer: Color.FromArgb(255, 216, 231, 254),
        OnAccent: Color.FromArgb(255, 10, 20, 38),        // #0A1426
        TextPrimary: Color.FromArgb(255, 238, 238, 238),  // #EEEEEE
        TextSecondary: Color.FromArgb(255, 158, 158, 158));

    public static readonly AppThemePalette ChatGpt = new(
        Id: "chatgpt",
        DisplayName: "ChatGPT",
        Canvas: Color.FromArgb(255, 33, 33, 33),          // #212121
        Sidebar: Color.FromArgb(255, 23, 23, 23),         // #171717
        Card: Color.FromArgb(255, 47, 47, 47),            // #2F2F2F
        CardHover: Color.FromArgb(255, 58, 58, 58),       // #3A3A3A
        CodeSurface: Color.FromArgb(255, 18, 18, 18),     // #121212
        Border: Color.FromArgb(255, 62, 62, 62),          // #3E3E3E
        Divider: Color.FromArgb(255, 46, 46, 46),         // #2E2E2E
        Accent: Color.FromArgb(255, 16, 163, 127),        // #10A37F
        AccentHover: Color.FromArgb(255, 21, 184, 144),   // #15B890
        AccentContainer: Color.FromArgb(255, 19, 51, 43), // #13332B
        OnAccentContainer: Color.FromArgb(255, 200, 245, 233),
        OnAccent: Colors.White,
        TextPrimary: Color.FromArgb(255, 236, 236, 236),  // #ECECEC
        TextSecondary: Color.FromArgb(255, 180, 180, 180));

    public static readonly AppThemePalette[] All = [Claude, Gemini, OpenCode, ChatGpt];

    public static AppThemePalette FromId(string? id) => (id ?? string.Empty).Trim().ToLowerInvariant() switch
    {
        "gemini" => Gemini,
        "opencode" => OpenCode,
        "chatgpt" => ChatGpt,
        _ => Claude,
    };

    public static Color AgentAccentColor(string? agentId) => (agentId ?? string.Empty).Trim().ToLowerInvariant() switch
    {
        "build" or "" => Color.FromArgb(255, 92, 156, 245),  // Blue
        "plan" => Color.FromArgb(255, 167, 139, 250),        // Violet
        "general" => Color.FromArgb(255, 74, 222, 128),      // Emerald
        "explore" => Color.FromArgb(255, 56, 189, 248),      // Cyan
        _ => Color.FromArgb(255, 251, 191, 36),              // Amber
    };

    public static void ApplyButtonColors(
        Button btn,
        Color bg,
        Color hoverBg,
        Color pressedBg,
        Color fg,
        Color hoverFg,
        Color border,
        Color hoverBorder)
    {
        btn.Background = new SolidColorBrush(bg);
        btn.Foreground = new SolidColorBrush(fg);
        btn.BorderBrush = new SolidColorBrush(border);
        btn.Resources["ButtonBackgroundPointerOver"] = new SolidColorBrush(hoverBg);
        btn.Resources["ButtonBackgroundPressed"] = new SolidColorBrush(pressedBg);
        btn.Resources["ButtonForegroundPointerOver"] = new SolidColorBrush(hoverFg);
        btn.Resources["ButtonForegroundPressed"] = new SolidColorBrush(hoverFg);
        btn.Resources["ButtonBorderBrushPointerOver"] = new SolidColorBrush(hoverBorder);
        btn.Resources["ButtonBorderBrushPressed"] = new SolidColorBrush(hoverBorder);
    }
}
