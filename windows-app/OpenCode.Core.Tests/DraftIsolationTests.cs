using OpenCode.Core.Storage;
using Xunit;

namespace OpenCode.Core.Tests;

public sealed class DraftIsolationTests : IDisposable
{
    private readonly string _tempFile = Path.Combine(Path.GetTempPath(), $"opencode_drafts_{Guid.NewGuid():N}.json");

    [Fact]
    public void SessionDrafts_AreStrictlyIsolatedAndPersist()
    {
        var store = new AppSettingsStore(_tempFile);
        store.SetDraft(null, "draft in new chat");
        store.SetDraft("sess_a", "draft for A");
        store.SetDraft("sess_b", "draft for B");

        Assert.Equal("draft in new chat", store.GetDraft(null));
        Assert.Equal("draft for A", store.GetDraft("sess_a"));
        Assert.Equal("draft for B", store.GetDraft("sess_b"));
        Assert.Equal(string.Empty, store.GetDraft("sess_c"));

        var reloaded = new AppSettingsStore(_tempFile);
        Assert.Equal("draft for A", reloaded.GetDraft("sess_a"));
        Assert.Equal("draft in new chat", reloaded.GetDraft(null));
    }

    [Fact]
    public void MigrateDraft_MovesNewChatDraftToCreatedSessionWithoutBleed()
    {
        var store = new AppSettingsStore(_tempFile);
        store.SetDraft(null, "hello world");
        store.MigrateDraft(AppSettingsStore.NewChatDraftKey, "sess_123");

        Assert.Equal(string.Empty, store.GetDraft(null));
        Assert.Equal("hello world", store.GetDraft("sess_123"));
    }

    public void Dispose()
    {
        try { if (File.Exists(_tempFile)) File.Delete(_tempFile); } catch { }
    }
}
