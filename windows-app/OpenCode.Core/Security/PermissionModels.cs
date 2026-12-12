namespace OpenCode.Core.Security;

public enum PermissionRisk
{
    Safe,
    Medium,
    High,
}

public enum PermissionPolicy
{
    Deny,
    Ask,
    AllowAlways,
}

public enum AiCapability
{
    // Safe (Low Risk)
    SystemInfo,
    Notifications,
    TextToSpeech,
    MediaControl,

    // Medium Risk
    OpenUrls,
    OpenFiles,
    WindowInspection,
    LaunchApps,
    ClipboardWrite,
    ScreenCapture,
    UiAutomationRead,

    // High Risk (Explicit Opt-In)
    ClipboardRead,
    ForegroundInput,
    ShellExecution,
    MicrophoneVoice,
    CameraCapture,
    VirtualMonitor,
}

public sealed record CapabilityDescriptor(
    AiCapability Capability,
    string Id,
    string Title,
    string Description,
    string EndpointHint,
    PermissionRisk Risk,
    PermissionPolicy DefaultPolicy,
    bool RequiresOsPrivacyCheck = false);

public sealed record PermissionPromptRequest(
    string RequestId,
    CapabilityDescriptor Descriptor,
    string ActionTitle,
    string TargetDetail);

public enum GateOutcome
{
    Allowed,
    DeniedByUser,
    DeniedByKillSwitch,
    OsPermissionMissing,
}

public static class CapabilityCatalog
{
    public static readonly IReadOnlyList<CapabilityDescriptor> All =
    [
        // Safe
        new(AiCapability.SystemInfo, "system_info", "System & Hardware Status",
            "Read CPU cores, RAM usage, battery status, OS version, and architecture.",
            "GET /info", PermissionRisk.Safe, PermissionPolicy.AllowAlways),
        new(AiCapability.Notifications, "notifications", "Windows Notifications",
            "Show local Windows notifications when long-running AI tasks finish.",
            "POST /notify", PermissionRisk.Safe, PermissionPolicy.AllowAlways),
        new(AiCapability.TextToSpeech, "tts", "Voice Output (TTS)",
            "Speak responses or alerts aloud via EdgeTTS / Windows speech engine.",
            "POST /tts", PermissionRisk.Safe, PermissionPolicy.Ask),
        new(AiCapability.MediaControl, "media_control", "Media Playback Control",
            "Play, pause, or skip active Windows media playback.",
            "POST /media", PermissionRisk.Safe, PermissionPolicy.Ask),

        // Medium
        new(AiCapability.OpenUrls, "open_urls", "Open URLs & Deep Links",
            "Open web links or protocol URIs in your default Windows browser.",
            "POST /open (url)", PermissionRisk.Medium, PermissionPolicy.Ask),
        new(AiCapability.OpenFiles, "open_files", "Open Local Files",
            "Open local files in their default Windows application.",
            "POST /open (file)", PermissionRisk.Medium, PermissionPolicy.Ask),
        new(AiCapability.WindowInspection, "window_inspection", "Visible Windows List",
            "List visible desktop window titles and process IDs.",
            "GET /windows", PermissionRisk.Medium, PermissionPolicy.Ask),
        new(AiCapability.LaunchApps, "launch_apps", "Launch Windows Apps",
            "Start installed desktop applications on request.",
            "POST /launch", PermissionRisk.Medium, PermissionPolicy.Ask),
        new(AiCapability.ClipboardWrite, "clipboard_write", "Clipboard Write",
            "Copy AI-generated code, commands, or text to the Windows clipboard.",
            "POST /clipboard", PermissionRisk.Medium, PermissionPolicy.Ask),
        new(AiCapability.ScreenCapture, "screen_capture", "Screen & Window Capture",
            "Capture window or display frames via Windows.Graphics.Capture / DXGI.",
            "POST /screen/capture", PermissionRisk.Medium, PermissionPolicy.Ask),
        new(AiCapability.UiAutomationRead, "uia_read", "UI Automation Tree Read",
            "Inspect accessibility element trees of active windows in the background.",
            "GET /uia/tree", PermissionRisk.Medium, PermissionPolicy.Ask),

        // High Risk
        new(AiCapability.ClipboardRead, "clipboard_read", "Clipboard Read",
            "Read text currently copied on your clipboard. Keep on Deny or Ask to protect OTPs and passwords.",
            "GET /clipboard", PermissionRisk.High, PermissionPolicy.Deny),
        new(AiCapability.ForegroundInput, "foreground_input", "Mouse & Keyboard Control",
            "Inject real mouse clicks, typing, or hotkeys via Win32 SendInput.",
            "POST /input/send", PermissionRisk.High, PermissionPolicy.Deny),
        new(AiCapability.ShellExecution, "shell_exec", "PowerShell / Command Exec",
            "Execute Windows shell commands via the local bridge.",
            "POST /shell", PermissionRisk.High, PermissionPolicy.Deny),
        new(AiCapability.MicrophoneVoice, "microphone", "Microphone & Voice Capture",
            "Capture live microphone audio via WASAPI for voice commands.",
            "POST /audio/mic", PermissionRisk.High, PermissionPolicy.Deny, RequiresOsPrivacyCheck: true),
        new(AiCapability.CameraCapture, "camera", "Camera Capture",
            "Capture snapshots or video frames from your Windows webcam.",
            "POST /camera/snap", PermissionRisk.High, PermissionPolicy.Deny, RequiresOsPrivacyCheck: true),
        new(AiCapability.VirtualMonitor, "virtual_monitor", "Virtual Display (IddCx)",
            "Manage optional Virtual Display Driver monitors (requires one-time Admin driver setup).",
            "POST /vdd/*", PermissionRisk.High, PermissionPolicy.Deny),
    ];

    private static readonly Dictionary<AiCapability, CapabilityDescriptor> ByEnum =
        All.ToDictionary(x => x.Capability);

    public static CapabilityDescriptor Get(AiCapability cap) => ByEnum[cap];

    public static string PolicyToKey(PermissionPolicy p) => p switch
    {
        PermissionPolicy.Deny => "deny",
        PermissionPolicy.Ask => "ask",
        PermissionPolicy.AllowAlways => "always",
        _ => "deny",
    };

    public static PermissionPolicy PolicyFromKey(string? key, PermissionPolicy fallback) => key?.ToLowerInvariant() switch
    {
        "deny" => PermissionPolicy.Deny,
        "ask" => PermissionPolicy.Ask,
        "always" => PermissionPolicy.AllowAlways,
        _ => fallback,
    };
}
