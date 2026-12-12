using System.Diagnostics;
using System.Runtime.InteropServices;
using OpenCode.Core.Native;

namespace OpenCode.Core.Engine;

/// <summary>
/// Wraps a Win32 Job Object configured with JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE.
/// Guarantees that any child OpenCode server process terminates immediately if the desktop app exits or crashes.
/// </summary>
public sealed class NativeJobObject : IDisposable
{
    private nint _handle;
    private bool _disposed;

    public NativeJobObject()
    {
        _handle = NativeMethods.CreateJobObject(nint.Zero, null);
        if (_handle == nint.Zero) return;

        var info = new NativeMethods.JOBOBJECT_EXTENDED_LIMIT_INFORMATION
        {
            BasicLimitInformation = new NativeMethods.JOBOBJECT_BASIC_LIMIT_INFORMATION
            {
                LimitFlags = NativeMethods.JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE,
            },
        };

        _ = NativeMethods.SetInformationJobObject(
            _handle,
            NativeMethods.JobObjectExtendedLimitInformation,
            ref info,
            (uint)Marshal.SizeOf<NativeMethods.JOBOBJECT_EXTENDED_LIMIT_INFORMATION>());
    }

    public bool TryAssignProcess(Process process)
    {
        if (_disposed || _handle == nint.Zero) return false;
        try
        {
            return NativeMethods.AssignProcessToJobObject(_handle, process.Handle);
        }
        catch
        {
            return false;
        }
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        if (_handle != nint.Zero)
        {
            NativeMethods.CloseHandle(_handle);
            _handle = nint.Zero;
        }
    }
}
