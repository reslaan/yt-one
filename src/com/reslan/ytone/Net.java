package com.reslan.ytone;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

/** Whether the phone is on Wi-Fi or on its own data. */
final class Net {
    static volatile boolean wifi = true;
    /** Whether there is any. */
    static volatile boolean online = true;

    private Net() {}

    static void start() {
        ConnectivityManager m = App.context().getSystemService(ConnectivityManager.class);
        online = m.getActiveNetwork() != null;
        m.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) {
                tell(true);
            }

            @Override public void onLost(Network network) {
                tell(false);
            }

            @Override public void onUnavailable() {
                tell(false);
            }

            private void tell(final boolean now) {
                if (now == online) return;
                online = now;
                App.MAIN.post(new Runnable() {
                    @Override public void run() {
                        Browser.get().netChanged();
                    }
                });
            }

            @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities c) {
                boolean now = c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
                if (now == wifi) return;
                wifi = now;
                App.MAIN.post(new Runnable() {
                    @Override public void run() {
                        Browser.get().qualityChanged();
                    }
                });
            }
        });
    }
}
