package jp.example.akari;

import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;

/** 背面ライト。カメラの権限は不要。段数は端末が申告する値を使う。 */
final class Torch {
    interface Listener {
        /** 実際の点灯状態が変わったとき */
        void onTorchState(boolean on);
        /** OSの設定など、このアプリの外から明るさが変わったとき */
        void onOutsideLevel(int level);
        void onTorchError(String message);
    }

    private final CameraManager manager;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread thread = new HandlerThread("torch");
    private final Handler worker;
    private String id;
    /** 0: ライトなし、1: 点灯と消灯のみ、2以上: 明るさの段数 */
    int max;

    private volatile int wanted;
    private int sent = -1;          // worker だけが触る
    private volatile long sentAt;

    Torch(Context c, Listener l) {
        manager = c.getSystemService(CameraManager.class);
        listener = l;
        thread.start();
        worker = new Handler(thread.getLooper());
        try {
            for (String cam : manager.getCameraIdList()) {
                CameraCharacteristics k = manager.getCameraCharacteristics(cam);
                Integer facing = k.get(CameraCharacteristics.LENS_FACING);
                if (!Boolean.TRUE.equals(k.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))
                        || facing == null || facing != CameraCharacteristics.LENS_FACING_BACK) continue;
                Integer m = k.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL);
                int steps = m == null ? 1 : Math.max(1, m);
                if (steps > max) { max = steps; id = cam; }
            }
        } catch (Exception e) {
            Log.w("akari", "camera list", e);
        }
        if (id != null) manager.registerTorchCallback(callback, main);
    }

    private final CameraManager.TorchCallback callback = new CameraManager.TorchCallback() {
        @Override public void onTorchModeChanged(String cam, boolean on) {
            if (!cam.equals(id)) return;
            if (!on) worker.post(() -> { if (System.currentTimeMillis() - sentAt > 500) sent = 0; });
            listener.onTorchState(on);
        }
        @Override public void onTorchModeUnavailable(String cam) {
            if (cam.equals(id)) listener.onTorchState(false);
        }
        @Override public void onTorchStrengthLevelChanged(String cam, int level) {
            // 自分が送った値の通知が遅れて届くことがあるので、直後のものは無視する
            if (cam.equals(id) && level != wanted && System.currentTimeMillis() - sentAt > 500)
                listener.onOutsideLevel(level);
        }
    };

    /** なぞっている間に何度呼んでも、古い値は捨てて最新の値だけを送る。 */
    void set(int level) {
        if (id == null) return;
        wanted = Math.max(0, Math.min(max, level));
        worker.removeCallbacks(send);
        worker.post(send);
    }

    private final Runnable send = new Runnable() {
        @Override public void run() {
            int level = wanted;
            if (level == sent) return;
            sentAt = System.currentTimeMillis();
            try {
                if (level == 0) manager.setTorchMode(id, false);
                else if (max > 1) manager.turnOnTorchWithStrengthLevel(id, level);
                else manager.setTorchMode(id, true);
                sent = level;
            } catch (Exception e) {
                sent = -1;
                Log.w("akari", "torch " + level, e);
                main.post(() -> listener.onTorchError("ライトを操作できません。カメラを使っているアプリを閉じてください"));
            }
        }
    };

    void close() {
        if (id != null) manager.unregisterTorchCallback(callback);
        thread.quitSafely();
    }
}
