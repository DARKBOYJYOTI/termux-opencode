import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.IDisplayManager;
import android.hardware.display.IVirtualDisplayCallback;
import android.hardware.display.VirtualDisplayConfig;
import android.media.ImageReader;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ServiceManager;
import android.view.Surface;

public class Vd {
    // android.view.WindowManager.DISPLAY_IME_POLICY_HIDE = 2
    // Prevents soft keyboard (IME) from popping up on the primary display when
    // typing or tapping text fields on the virtual display.
    private static final int DISPLAY_IME_POLICY_HIDE = 2;

    static class Cb extends IVirtualDisplayCallback.Stub {
        public void onPaused() { System.out.println("VD paused"); System.out.flush(); }
        public void onResumed() { System.out.println("VD resumed"); System.out.flush(); }
        public void onStopped() { System.out.println("VD stopped"); System.out.flush(); }
    }

    private static void hideImeOnDisplay(int displayId) {
        try {
            IBinder wb = ServiceManager.getService("window");
            if (wb == null) {
                System.out.println("IME_POLICY=skipped (no window service)");
                return;
            }
            Class<?> stub = Class.forName("android.view.IWindowManager$Stub");
            Object wm = stub.getMethod("asInterface", IBinder.class).invoke(null, wb);
            try {
                wm.getClass()
                  .getMethod("setDisplayImePolicy", int.class, int.class)
                  .invoke(wm, displayId, DISPLAY_IME_POLICY_HIDE);
                System.out.println("IME_POLICY=HIDE (setDisplayImePolicy=" + DISPLAY_IME_POLICY_HIDE + ")");
                return;
            } catch (NoSuchMethodException ignored) {
                // Fallback for Android 10-11 (API 29-30)
            }
            try {
                wm.getClass()
                  .getMethod("setShouldShowIme", int.class, boolean.class)
                  .invoke(wm, displayId, false);
                System.out.println("IME_POLICY=HIDE (setShouldShowIme=false)");
            } catch (NoSuchMethodException e) {
                System.out.println("IME_POLICY=unsupported");
            }
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            System.out.println("IME_POLICY=fallback (" + cause + ")");
        }
    }

    public static void main(String[] args) throws Exception {
        Looper.prepare();
        int w = args.length > 0 ? Integer.parseInt(args[0]) : 720;
        int h = args.length > 1 ? Integer.parseInt(args[1]) : 1280;
        int dpi = args.length > 2 ? Integer.parseInt(args[2]) : 320;

        ImageReader ir = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 4);
        Surface surf = ir.getSurface();
        ir.setOnImageAvailableListener(r -> {
            try {
                android.media.Image img = r.acquireLatestImage();
                if (img != null) img.close();
            } catch (Exception ignored) {}
        }, new Handler(Looper.myLooper()));

        IBinder b = ServiceManager.getService("display");
        IDisplayManager dm = IDisplayManager.Stub.asInterface(b);

        int flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC
                | DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                | DisplayManager.VIRTUAL_DISPLAY_FLAG_TRUSTED
                | DisplayManager.VIRTUAL_DISPLAY_FLAG_SUPPORTS_TOUCH;
        int id;
        try {
            VirtualDisplayConfig cfg = new VirtualDisplayConfig.Builder("opencode_vd", w, h, dpi)
                    .setSurface(surf).setFlags(flags).build();
            id = dm.createVirtualDisplay(cfg, new Cb(), null, "com.android.shell");
            System.out.println("created with TRUSTED flags=" + flags);
        } catch (Exception e) {
            System.out.println("trusted failed: " + e + ", retrying public only");
            int flags2 = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC
                    | DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                    | DisplayManager.VIRTUAL_DISPLAY_FLAG_SUPPORTS_TOUCH;
            VirtualDisplayConfig cfg = new VirtualDisplayConfig.Builder("opencode_vd", w, h, dpi)
                    .setSurface(surf).setFlags(flags2).build();
            id = dm.createVirtualDisplay(cfg, new Cb(), null, "com.android.shell");
        }
        hideImeOnDisplay(id);
        System.out.println("VD_ID=" + id);
        System.out.flush();
        Looper.loop();
    }
}
