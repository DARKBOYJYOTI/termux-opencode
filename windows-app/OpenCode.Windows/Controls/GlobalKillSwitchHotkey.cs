using System.Runtime.InteropServices;
using OpenCode.Core.Security;

namespace OpenCode.Windows.Controls;

/// <summary>
/// Registers a system-wide Ctrl+Alt+Esc hardware kill-switch hotkey on a dedicated Win32 message thread.
/// Works globally even when OpenCode is minimized or unfocused, requires zero HWND subclassing,
/// and terminates deterministically via WM_QUIT on Dispose (zero leaked threads/handles).
/// </summary>
internal sealed partial class GlobalKillSwitchHotkey : IDisposable
{
    private const int HotkeyId = 0x4F43; // 'OC'
    private const uint MOD_ALT = 0x0001;
    private const uint MOD_CONTROL = 0x0002;
    private const uint MOD_NOREPEAT = 0x4000;
    private const uint VK_ESCAPE = 0x1B;
    private const uint WM_HOTKEY = 0x0312;
    private const uint WM_QUIT = 0x0012;

    [StructLayout(LayoutKind.Sequential)]
    private struct MSG
    {
        public nint hwnd;
        public uint message;
        public nuint wParam;
        public nint lParam;
        public uint time;
        public int ptX;
        public int ptY;
    }

    [LibraryImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool RegisterHotKey(nint hWnd, int id, uint fsModifiers, uint vk);

    [LibraryImport("user32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool UnregisterHotKey(nint hWnd, int id);

    [LibraryImport("user32.dll", EntryPoint = "GetMessageW", SetLastError = true)]
    private static partial int GetMessage(out MSG lpMsg, nint hWnd, uint wMsgFilterMin, uint wMsgFilterMax);

    [LibraryImport("user32.dll", EntryPoint = "PostThreadMessageW", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static partial bool PostThreadMessage(uint idThread, uint msg, nuint wParam, nint lParam);

    [LibraryImport("kernel32.dll")]
    private static partial uint GetCurrentThreadId();

    private readonly KillSwitchState _killSwitch;
    private readonly Thread _thread;
    private volatile uint _nativeThreadId;
    private bool _disposed;

    public GlobalKillSwitchHotkey(KillSwitchState killSwitch)
    {
        _killSwitch = killSwitch;
        _thread = new Thread(MessageLoop)
        {
            Name = "OpenCodeKillSwitchHotkey",
            IsBackground = true,
        };
        _thread.Start();
    }

    private void MessageLoop()
    {
        _nativeThreadId = GetCurrentThreadId();
        bool registered = RegisterHotKey(nint.Zero, HotkeyId, MOD_CONTROL | MOD_ALT | MOD_NOREPEAT, VK_ESCAPE);
        if (!registered) return;

        try
        {
            while (GetMessage(out var msg, nint.Zero, 0, 0) > 0)
            {
                if (msg.message == WM_HOTKEY && (int)msg.wParam == HotkeyId)
                {
                    _killSwitch.Trigger();
                }
            }
        }
        finally
        {
            UnregisterHotKey(nint.Zero, HotkeyId);
        }
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        uint tid = _nativeThreadId;
        if (tid != 0)
        {
            PostThreadMessage(tid, WM_QUIT, 0, 0);
        }
        _thread.Join(500);
    }
}
