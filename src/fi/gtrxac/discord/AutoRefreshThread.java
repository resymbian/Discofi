package fi.gtrxac.discord;

import fi.gtrxac.bluewap.Util;
import fi.gtrxac.bluewap.ui.AppBase;
import fi.gtrxac.bluewap.ui.Screen;

/**
 * Keeps the open chat up to date.
 *
 * Discofi talks to Discord over REST only (no gateway), so before this thread
 * a chat stayed frozen until the user picked Refresh. Every few seconds we ask
 * the visible ChatScreen to merge any newer messages. Only the foreground app
 * does this; in the background NotificationPoller owns the polling.
 */
public class AutoRefreshThread extends Thread {
    private static final int INTERVAL_MS = 10000;

    private static AutoRefreshThread instance;

    public static synchronized void startThread() {
        if (instance != null) return;

        instance = new AutoRefreshThread();
        instance.start();
    }

    public void run() {
        while (AppBase.isRunning()) {
            Util.sleep(INTERVAL_MS);

            if (!App.foreground) continue;

            Screen current = AppBase.getCurrentScreen();
            if (!(current instanceof ChatScreen)) continue;

            try {
                ((ChatScreen) current).autoRefresh();
            }
            catch (Throwable t) {
                // A bad response must not stop future refreshes.
                t.printStackTrace();
            }
        }
    }
}
