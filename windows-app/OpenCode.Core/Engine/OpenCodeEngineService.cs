using System.Collections.Concurrent;
using System.Diagnostics;

namespace OpenCode.Core.Engine;

/// <summary>
/// Manages an optional local OpenCode server child process bound to a Win32 Job Object.
/// Keeps a bounded log ring buffer (max 250 lines) so long sessions never accumulate RAM.
/// </summary>
public sealed class OpenCodeEngineService : IDisposable
{
    private const int MaxLogLines = 250;

    private readonly object _gate = new();
    private readonly NativeJobObject _jobObject = new();
    private readonly ConcurrentQueue<string> _logBuffer = new();
    private Process? _process;
    private bool _disposed;

    public bool IsRunning
    {
        get
        {
            lock (_gate)
            {
                return _process is not null && !_process.HasExited;
            }
        }
    }

    public event Action<string>? LogReceived;
    public event Action<bool>? RunningStateChanged;

    public IReadOnlyList<string> GetRecentLogs() => _logBuffer.ToArray();

    public bool Start(
        int port,
        string? workingDirectory,
        string bridgeUrl,
        string bridgeToken,
        string? executableOverride = null)
    {
        lock (_gate)
        {
            if (_disposed) return false;
            if (_process is not null && !_process.HasExited) return true;

            string exe = !string.IsNullOrWhiteSpace(executableOverride)
                ? executableOverride
                : "opencode";

            var psi = new ProcessStartInfo
            {
                FileName = exe,
                Arguments = $"serve --hostname 127.0.0.1 --port {port}",
                WorkingDirectory = !string.IsNullOrWhiteSpace(workingDirectory) && Directory.Exists(workingDirectory)
                    ? workingDirectory
                    : Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),
                UseShellExecute = false,
                CreateNoWindow = true,
                RedirectStandardOutput = true,
                RedirectStandardError = true,
            };

            psi.Environment["OPENCODE_BRIDGE_URL"] = bridgeUrl;
            psi.Environment["OPENCODE_BRIDGE_TOKEN"] = bridgeToken;

            try
            {
                var proc = new Process
                {
                    StartInfo = psi,
                    EnableRaisingEvents = true,
                };

                proc.OutputDataReceived += (_, e) => { if (e.Data is not null) AppendLog(e.Data); };
                proc.ErrorDataReceived += (_, e) => { if (e.Data is not null) AppendLog("[err] " + e.Data); };
                proc.Exited += (_, _) => RunningStateChanged?.Invoke(false);

                if (!proc.Start())
                {
                    proc.Dispose();
                    return false;
                }

                _jobObject.TryAssignProcess(proc);
                proc.BeginOutputReadLine();
                proc.BeginErrorReadLine();

                _process = proc;
                RunningStateChanged?.Invoke(true);
                return true;
            }
            catch (Exception ex)
            {
                AppendLog($"[engine] Failed to start '{exe}': {ex.Message}");
                return false;
            }
        }
    }

    public void Stop()
    {
        Process? proc;
        lock (_gate)
        {
            proc = _process;
            _process = null;
        }

        if (proc is not null)
        {
            try
            {
                if (!proc.HasExited)
                {
                    proc.Kill(entireProcessTree: true);
                    proc.WaitForExit(3000);
                }
            }
            catch
            {
            }
            finally
            {
                proc.Dispose();
            }
            RunningStateChanged?.Invoke(false);
        }
    }

    private void AppendLog(string line)
    {
        _logBuffer.Enqueue(line);
        while (_logBuffer.Count > MaxLogLines && _logBuffer.TryDequeue(out _)) { }
        LogReceived?.Invoke(line);
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        Stop();
        _jobObject.Dispose();
    }
}
