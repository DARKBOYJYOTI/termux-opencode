namespace OpenCode.Core.Security;

/// <summary>
/// Thread-safe hardware kill-switch coordinator (Ctrl+Alt+Esc).
/// Triggering cancels all in-flight AI bridge & computer-use operations immediately.
/// </summary>
public sealed class KillSwitchState : IDisposable
{
    private readonly object _gate = new();
    private CancellationTokenSource _cts = new();
    private volatile bool _engaged;
    private bool _disposed;

    public bool IsEngaged => _engaged;

    public event Action<bool>? StateChanged;

    public CancellationToken ActiveToken
    {
        get
        {
            lock (_gate)
            {
                return _cts.Token;
            }
        }
    }

    public void Trigger()
    {
        CancellationTokenSource? toCancel = null;
        lock (_gate)
        {
            if (_disposed || _engaged) return;
            _engaged = true;
            toCancel = _cts;
        }

        try
        {
            toCancel?.Cancel();
        }
        catch (ObjectDisposedException)
        {
        }

        StateChanged?.Invoke(true);
    }

    public void Reset()
    {
        CancellationTokenSource? old = null;
        lock (_gate)
        {
            if (_disposed || !_engaged) return;
            _engaged = false;
            old = _cts;
            _cts = new CancellationTokenSource();
        }

        old?.Dispose();
        StateChanged?.Invoke(false);
    }

    public void Dispose()
    {
        CancellationTokenSource? old;
        lock (_gate)
        {
            if (_disposed) return;
            _disposed = true;
            _engaged = true;
            old = _cts;
        }

        try { old.Cancel(); } catch (ObjectDisposedException) { }
        old.Dispose();
    }
}
