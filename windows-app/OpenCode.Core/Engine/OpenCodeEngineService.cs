using System.Collections.Concurrent;
using System.Diagnostics;
using System.Security.Cryptography;

namespace OpenCode.Core.Engine;

/// <summary>
/// Manages an optional local OpenCode server child process bound to a Win32 Job Object.
/// Resolves Windows npm shims (opencode.cmd) as well as native opencode.exe binaries,
/// injects OPENCODE_SERVER_PASSWORD for seamless local auto-connect, and keeps a bounded
/// log ring buffer (max 250 lines) so long sessions never accumulate RAM.
/// </summary>
public sealed class OpenCodeEngineService : IDisposable
{
    private const int MaxLogLines = 250;

    private readonly object _gate = new();
    private readonly NativeJobObject _jobObject = new();
    private readonly ConcurrentQueue<string> _logBuffer = new();
    private Process? _process;
    private bool _disposed;

    public string EffectivePassword { get; private set; } = string.Empty;
    public int ActivePort { get; private set; } = 4096;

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

    public static string? ResolveOpenCodeExecutable(string? executableOverride = null)
    {
        if (!string.IsNullOrWhiteSpace(executableOverride) && File.Exists(executableOverride))
        {
            return executableOverride;
        }

        var searchDirs = new List<string>();
        string? pathEnv = Environment.GetEnvironmentVariable("PATH");
        if (!string.IsNullOrWhiteSpace(pathEnv))
        {
            searchDirs.AddRange(pathEnv.Split(Path.PathSeparator, StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries));
        }

        string appData = Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);
        if (!string.IsNullOrWhiteSpace(appData))
        {
            searchDirs.Add(Path.Combine(appData, "npm"));
        }

        string userProfile = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
        if (!string.IsNullOrWhiteSpace(userProfile))
        {
            searchDirs.Add(Path.Combine(userProfile, ".opencode", "bin"));
        }

        string[] candidates = ["opencode.exe", "opencode.cmd", "opencode.bat"];
        foreach (string candidate in candidates)
        {
            foreach (string dir in searchDirs)
            {
                try
                {
                    string full = Path.Combine(dir, candidate);
                    if (File.Exists(full)) return full;
                }
                catch
                {
                }
            }
        }

        return null;
    }

    public bool Start(
        int port,
        string? workingDirectory,
        string bridgeUrl,
        string bridgeToken,
        string? serverPassword = null,
        string? executableOverride = null)
    {
        lock (_gate)
        {
            if (_disposed) return false;
            if (_process is not null && !_process.HasExited) return true;

            string? resolved = ResolveOpenCodeExecutable(executableOverride);
            if (resolved is null)
            {
                AppendLog("[engine] Could not find 'opencode.exe' or 'opencode.cmd' on PATH or %APPDATA%\\npm.");
                return false;
            }

            string effectivePass = !string.IsNullOrWhiteSpace(serverPassword)
                ? serverPassword
                : Convert.ToHexString(RandomNumberGenerator.GetBytes(24)).ToLowerInvariant();
            EffectivePassword = effectivePass;
            ActivePort = port;

            bool isBatch = resolved.EndsWith(".cmd", StringComparison.OrdinalIgnoreCase)
                || resolved.EndsWith(".bat", StringComparison.OrdinalIgnoreCase);

            string serveArgs = $"serve --hostname 127.0.0.1 --port {port} --print-logs";
            var psi = new ProcessStartInfo
            {
                FileName = isBatch ? "cmd.exe" : resolved,
                Arguments = isBatch ? $"/d /s /c \"\"{resolved}\" {serveArgs}\"" : serveArgs,
                WorkingDirectory = !string.IsNullOrWhiteSpace(workingDirectory) && Directory.Exists(workingDirectory)
                    ? workingDirectory
                    : Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),
                UseShellExecute = false,
                CreateNoWindow = true,
                RedirectStandardOutput = true,
                RedirectStandardError = true,
            };

            psi.Environment["OPENCODE_SERVER_PASSWORD"] = effectivePass;
            psi.Environment["OPENCODE_BRIDGE_URL"] = bridgeUrl;
            psi.Environment["OPENCODE_BRIDGE_TOKEN"] = bridgeToken;

            try
            {
                var proc = new Process
                {
                    StartInfo = psi,
                    EnableRaisingEvents = true,
                };

                proc.OutputDataReceived += (_, e) =>
                {
                    if (e.Data is null) return;
                    if (e.Data.StartsWith("server password ", StringComparison.OrdinalIgnoreCase))
                    {
                        EffectivePassword = e.Data["server password ".Length..].Trim();
                        AppendLog("[engine] server password <configured>");
                        return;
                    }
                    AppendLog(e.Data);
                };
                proc.ErrorDataReceived += (_, e) => { if (e.Data is not null) AppendLog("[err] " + e.Data); };
                proc.Exited += (_, _) =>
                {
                    AppendLog("[engine] OpenCode process exited.");
                    RunningStateChanged?.Invoke(false);
                };

                if (!proc.Start())
                {
                    proc.Dispose();
                    return false;
                }

                _jobObject.TryAssignProcess(proc);
                proc.BeginOutputReadLine();
                proc.BeginErrorReadLine();

                _process = proc;
                AppendLog($"[engine] Started '{Path.GetFileName(resolved)}' on http://127.0.0.1:{port}");
                RunningStateChanged?.Invoke(true);
                return true;
            }
            catch (Exception ex)
            {
                AppendLog($"[engine] Failed to start '{resolved}': {ex.Message}");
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
