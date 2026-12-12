using System.Runtime.InteropServices;
using OpenCode.Core.Models;

namespace OpenCode.Core.Native;

public static class WindowsSystemInfo
{
    public static SystemInfoSnapshot CaptureSystemInfo()
    {
        var mem = new NativeMethods.MEMORYSTATUSEX
        {
            dwLength = (uint)Marshal.SizeOf<NativeMethods.MEMORYSTATUSEX>(),
        };
        ulong totalMb = 0;
        ulong availMb = 0;
        uint load = 0;
        if (NativeMethods.GlobalMemoryStatusEx(ref mem))
        {
            totalMb = mem.ullTotalPhys / (1024UL * 1024UL);
            availMb = mem.ullAvailPhys / (1024UL * 1024UL);
            load = mem.dwMemoryLoad;
        }

        int? batteryPct = null;
        bool onAc = true;
        if (NativeMethods.GetSystemPowerStatus(out var pwr))
        {
            onAc = pwr.ACLineStatus == 1;
            if (pwr.BatteryLifePercent <= 100)
            {
                batteryPct = pwr.BatteryLifePercent;
            }
        }

        return new SystemInfoSnapshot(
            OsVersion: Environment.OSVersion.VersionString,
            Architecture: RuntimeInformation.ProcessArchitecture.ToString(),
            CpuCores: Environment.ProcessorCount,
            TotalRamMb: totalMb,
            AvailableRamMb: availMb,
            MemoryLoadPercent: load,
            BatteryPercent: batteryPct,
            OnAcPower: onAc,
            MachineName: Environment.MachineName);
    }

    public static unsafe List<WindowSummary> EnumerateVisibleWindows(int maxCount = 80)
    {
        var results = new List<WindowSummary>(32);
        NativeMethods.EnumWindows((hwnd, lParam) =>
        {
            if (results.Count >= maxCount) return false;
            if (!NativeMethods.IsWindowVisible(hwnd)) return true;

            int len = NativeMethods.GetWindowTextLength(hwnd);
            if (len <= 0 || len > 512) return true;

            char* buf = stackalloc char[len + 1];
            int copied = NativeMethods.GetWindowText(hwnd, buf, len + 1);
            if (copied <= 0) return true;

            string title = new string(buf, 0, copied).Trim();
            if (string.IsNullOrEmpty(title)) return true;

            _ = NativeMethods.GetWindowThreadProcessId(hwnd, out uint pid);
            results.Add(new WindowSummary(hwnd.ToInt64(), pid, title));
            return true;
        }, nint.Zero);

        return results;
    }

    public static string? ReadClipboardText()
    {
        if (!NativeMethods.OpenClipboard(nint.Zero)) return null;
        try
        {
            nint handle = NativeMethods.GetClipboardData(NativeMethods.CF_UNICODETEXT);
            if (handle == nint.Zero) return null;
            nint ptr = NativeMethods.GlobalLock(handle);
            if (ptr == nint.Zero) return null;
            try
            {
                return Marshal.PtrToStringUni(ptr);
            }
            finally
            {
                NativeMethods.GlobalUnlock(handle);
            }
        }
        finally
        {
            NativeMethods.CloseClipboard();
        }
    }

    public static bool WriteClipboardText(string text)
    {
        if (!NativeMethods.OpenClipboard(nint.Zero)) return false;
        try
        {
            NativeMethods.EmptyClipboard();
            nuint bytes = (nuint)((text.Length + 1) * sizeof(char));
            nint hGlobal = NativeMethods.GlobalAlloc(NativeMethods.GMEM_MOVEABLE, bytes);
            if (hGlobal == nint.Zero) return false;

            nint target = NativeMethods.GlobalLock(hGlobal);
            if (target == nint.Zero)
            {
                NativeMethods.GlobalFree(hGlobal);
                return false;
            }

            try
            {
                Marshal.Copy(text.ToCharArray(), 0, target, text.Length);
                Marshal.WriteInt16(target, text.Length * sizeof(char), 0);
            }
            finally
            {
                NativeMethods.GlobalUnlock(hGlobal);
            }

            if (NativeMethods.SetClipboardData(NativeMethods.CF_UNICODETEXT, hGlobal) == nint.Zero)
            {
                NativeMethods.GlobalFree(hGlobal);
                return false;
            }
            return true;
        }
        finally
        {
            NativeMethods.CloseClipboard();
        }
    }
}
