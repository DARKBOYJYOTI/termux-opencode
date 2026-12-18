package com.termux.terminal;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.UUID;

/**
 * Pure-Java Termux TerminalSession adapted for remote/OpenCode PTY & Shell streams (zero JNI/NDK).
 * Preserves the exact public API expected by com.termux.view.TerminalView.
 */
public final class TerminalSession extends TerminalOutput {

    public interface RemoteBridge {
        void onWrite(byte[] data, int offset, int count);
        void onResize(int cols, int rows);
    }

    private static final int MSG_NEW_INPUT = 1;
    private static final int MSG_RESET_AND_INPUT = 2;
    private static final int MAX_PENDING_BYTES = 2 * 1024 * 1024;

    public final String mHandle = UUID.randomUUID().toString();
    TerminalEmulator mEmulator;

    private final Object mQueueLock = new Object();
    private final ArrayDeque<byte[]> mRemoteOutputQueue = new ArrayDeque<>();
    private int mQueuedBytes = 0;
    private final byte[] mUtf8InputBuffer = new byte[5];

    TerminalSessionClient mClient;
    private RemoteBridge mBridge;
    private boolean mRunning = true;
    int mShellPid = 0;
    int mShellExitStatus = 0;
    public String mSessionName;
    private final String mCwd;
    private final Integer mTranscriptRows;
    private String mPendingResetText = null;

    private final Handler mMainThreadHandler = new MainThreadHandler();

    public TerminalSession(
        String shellPath,
        String cwd,
        String[] args,
        String[] env,
        Integer transcriptRows,
        TerminalSessionClient client
    ) {
        this.mCwd = cwd != null ? cwd : "";
        this.mTranscriptRows = transcriptRows;
        this.mClient = client;
    }

    public void setRemoteBridge(RemoteBridge bridge) {
        this.mBridge = bridge;
    }

    public void updateTerminalSessionClient(TerminalSessionClient client) {
        mClient = client;
        if (mEmulator != null) {
            mEmulator.updateTerminalSessionClient(client);
        }
    }

    public void updateSize(int columns, int rows, int cellWidthPixels, int cellHeightPixels) {
        if (mEmulator == null) {
            initializeEmulator(columns, rows, cellWidthPixels, cellHeightPixels);
        } else {
            mEmulator.resize(columns, rows, cellWidthPixels, cellHeightPixels);
            RemoteBridge b = mBridge;
            if (b != null) b.onResize(columns, rows);
        }
    }

    public String getTitle() {
        return (mEmulator == null) ? mSessionName : mEmulator.getTitle();
    }

    public void initializeEmulator(int columns, int rows, int cellWidthPixels, int cellHeightPixels) {
        mEmulator = new TerminalEmulator(this, columns, rows, cellWidthPixels, cellHeightPixels, mTranscriptRows, mClient);
        RemoteBridge b = mBridge;
        if (b != null) b.onResize(columns, rows);
        // Flush any remote reset/bytes that arrived before the View measured its dimensions
        String pending = mPendingResetText;
        if (pending != null) {
            mPendingResetText = null;
            Message msg = mMainThreadHandler.obtainMessage(MSG_RESET_AND_INPUT, pending);
            mMainThreadHandler.sendMessage(msg);
        } else {
            mMainThreadHandler.sendEmptyMessage(MSG_NEW_INPUT);
        }
    }

    /** Feed incoming remote PTY / shell bytes into Termux's native TerminalEmulator (never blocks caller/main thread). */
    public void appendRemoteOutput(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return;
        byte[] copy = new byte[bytes.length];
        System.arraycopy(bytes, 0, copy, 0, bytes.length);
        synchronized (mQueueLock) {
            if (!mRunning) return;
            mRemoteOutputQueue.addLast(copy);
            mQueuedBytes += copy.length;
            while (mQueuedBytes > MAX_PENDING_BYTES && mRemoteOutputQueue.size() > 1) {
                byte[] dropped = mRemoteOutputQueue.removeFirst();
                mQueuedBytes -= dropped.length;
            }
        }
        if (!mMainThreadHandler.hasMessages(MSG_NEW_INPUT)) {
            mMainThreadHandler.sendEmptyMessage(MSG_NEW_INPUT);
        }
    }

    public void appendRemoteText(String text) {
        if (text == null || text.isEmpty()) return;
        appendRemoteOutput(text.getBytes(StandardCharsets.UTF_8));
    }

    /** Reset emulator screen and replay full buffer (used when switching terminal tabs). */
    public void resetAndWriteRemoteText(String text) {
        Message msg = mMainThreadHandler.obtainMessage(MSG_RESET_AND_INPUT, text != null ? text : "");
        mMainThreadHandler.sendMessage(msg);
    }

    @Override
    public void write(byte[] data, int offset, int count) {
        if (count <= 0) return;
        RemoteBridge b = mBridge;
        if (b != null) {
            byte[] copy = new byte[count];
            System.arraycopy(data, offset, copy, 0, count);
            b.onWrite(copy, 0, count);
        }
    }

    /** Write the Unicode code point to the terminal encoded in UTF-8. */
    public void writeCodePoint(boolean prependEscape, int codePoint) {
        if (codePoint > 1114111 || (codePoint >= 0xD800 && codePoint <= 0xDFFF)) {
            throw new IllegalArgumentException("Invalid code point: " + codePoint);
        }
        int bufferPosition = 0;
        if (prependEscape) mUtf8InputBuffer[bufferPosition++] = 27;

        if (codePoint <= 0b1111111) {
            mUtf8InputBuffer[bufferPosition++] = (byte) codePoint;
        } else if (codePoint <= 0b11111111111) {
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b11000000 | (codePoint >> 6));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | (codePoint & 0b111111));
        } else if (codePoint <= 0b1111111111111111) {
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b11100000 | (codePoint >> 12));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | ((codePoint >> 6) & 0b111111));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | (codePoint & 0b111111));
        } else {
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b11110000 | (codePoint >> 18));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | ((codePoint >> 12) & 0b111111));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | ((codePoint >> 6) & 0b111111));
            mUtf8InputBuffer[bufferPosition++] = (byte) (0b10000000 | (codePoint & 0b111111));
        }
        write(mUtf8InputBuffer, 0, bufferPosition);
    }

    public TerminalEmulator getEmulator() {
        return mEmulator;
    }

    protected void notifyScreenUpdate() {
        if (mClient != null) mClient.onTextChanged(this);
    }

    public void reset() {
        if (mEmulator != null) {
            mEmulator.reset();
            byte[] clearSeq = "\u001B[2J\u001B[3J\u001B[H".getBytes(StandardCharsets.UTF_8);
            mEmulator.append(clearSeq, clearSeq.length);
            notifyScreenUpdate();
        }
    }

    public void finishIfRunning() {
        mRunning = false;
        synchronized (mQueueLock) {
            mRemoteOutputQueue.clear();
            mQueuedBytes = 0;
        }
        mMainThreadHandler.removeCallbacksAndMessages(null);
    }

    @Override
    public void titleChanged(String oldTitle, String newTitle) {
        if (mClient != null) mClient.onTitleChanged(this);
    }

    public synchronized boolean isRunning() {
        return mRunning;
    }

    public synchronized int getExitStatus() {
        return mShellExitStatus;
    }

    @Override
    public void onCopyTextToClipboard(String text) {
        if (mClient != null) mClient.onCopyTextToClipboard(this, text);
    }

    @Override
    public void onPasteTextFromClipboard() {
        if (mClient != null) mClient.onPasteTextFromClipboard(this);
    }

    @Override
    public void onBell() {
        if (mClient != null) mClient.onBell(this);
    }

    @Override
    public void onColorsChanged() {
        if (mClient != null) mClient.onColorsChanged(this);
    }

    public int getPid() {
        return mShellPid;
    }

    public String getCwd() {
        return mCwd;
    }

    @SuppressLint("HandlerLeak")
    class MainThreadHandler extends Handler {
        MainThreadHandler() {
            super(Looper.getMainLooper());
        }

        @Override
        public void handleMessage(Message msg) {
            if (msg.what == MSG_RESET_AND_INPUT) {
                String full = (String) msg.obj;
                if (mEmulator == null) {
                    mPendingResetText = full != null ? full : "";
                    return;
                }
                // Discard any pending queued bytes before resetting
                synchronized (mQueueLock) {
                    mRemoteOutputQueue.clear();
                    mQueuedBytes = 0;
                }
                mEmulator.reset();
                byte[] clearSeq = "\u001B[2J\u001B[3J\u001B[H".getBytes(StandardCharsets.UTF_8);
                mEmulator.append(clearSeq, clearSeq.length);
                if (full != null && !full.isEmpty()) {
                    byte[] bytes = full.getBytes(StandardCharsets.UTF_8);
                    mEmulator.append(bytes, bytes.length);
                }
                notifyScreenUpdate();
                return;
            }
            if (mEmulator == null) return;
            if (msg.what == MSG_NEW_INPUT) {
                boolean updated = false;
                while (true) {
                    byte[] chunk;
                    synchronized (mQueueLock) {
                        chunk = mRemoteOutputQueue.pollFirst();
                        if (chunk != null) {
                            mQueuedBytes -= chunk.length;
                        }
                    }
                    if (chunk == null) break;
                    mEmulator.append(chunk, chunk.length);
                    updated = true;
                }
                if (updated) {
                    notifyScreenUpdate();
                }
            }
        }
    }
}
