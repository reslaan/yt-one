package com.reslan.ytone;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The car's Bluetooth: when the phone connects to it, what was heard last goes on. Off, and not even asked by Android, until the user wants it. */
public final class CarSound extends BroadcastReceiver {
    @SuppressLint("MissingPermission") // the broadcasts only come with it
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        boolean sound = BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(action);
        if (!sound && !BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)) return;
        if (sound && intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) != BluetoothProfile.STATE_CONNECTED) return;
        BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        if (d == null || !Settings.carSound() || !d.getAddress().equals(Settings.car())) return;
        Diary.note(sound ? "car: sound connected" : "car: connected");
        PlaybackService.carCame();
    }

    static void listen(boolean on) {
        Context c = App.context();
        c.getPackageManager().setComponentEnabledSetting(new ComponentName(c, CarSound.class),
                on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
    }

    /** What the phone knows that can play sound: address, name, and whether it says that it is a car. */
    @SuppressLint("MissingPermission") // asked for first; without it Android throws, and there is nothing to list
    static JSONArray paired() {
        JSONArray all = new JSONArray();
        BluetoothManager m = App.context().getSystemService(BluetoothManager.class);
        BluetoothAdapter a = m == null ? null : m.getAdapter();
        if (a == null) return all;
        try {
            for (BluetoothDevice d : a.getBondedDevices()) {
                BluetoothClass k = d.getBluetoothClass();
                if (k != null && k.getMajorDeviceClass() != BluetoothClass.Device.Major.AUDIO_VIDEO && k.getMajorDeviceClass() != BluetoothClass.Device.Major.UNCATEGORIZED) continue;
                int kind = k == null ? 0 : k.getDeviceClass();
                all.put(new JSONObject().put("a", d.getAddress()).put("n", d.getName() == null ? d.getAddress() : d.getName())
                        .put("car", kind == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO || kind == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE));
            }
        } catch (SecurityException e) {
            return new JSONArray();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return all;
    }

    /** Whether sound comes out of the car already. It takes a while after the connection, and would come out of the phone until then. */
    static boolean ready() {
        for (AudioDeviceInfo d : App.context().getSystemService(AudioManager.class).getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            int t = d.getType();
            if (t != AudioDeviceInfo.TYPE_BLUETOOTH_A2DP && t != AudioDeviceInfo.TYPE_BLE_HEADSET && t != AudioDeviceInfo.TYPE_BLE_SPEAKER) continue;
            if (isCar(d)) return true;
        }
        return androidAuto();
    }

    /** The one the user chose. */
    static boolean isCar(AudioDeviceInfo d) {
        // newer versions hide the first part of an address
        String address = Settings.car(), at = d.getAddress();
        if (address.isEmpty()) return false;
        return Settings.carName().contentEquals(d.getProductName()) || at.length() == 17 && address.length() == 17 && at.substring(12).equalsIgnoreCase(address.substring(12));
    }

    /** Android Auto takes the sound another way. It tells other apps about itself at this address. */
    private static boolean androidAuto() {
        try (Cursor c = App.context().getContentResolver().query(Uri.parse("content://androidx.car.app.connection"), new String[] {"CarConnectionState"}, null, null, null)) {
            if (c == null || !c.moveToNext()) return false;
            int column = c.getColumnIndex("CarConnectionState");
            return column >= 0 && c.getInt(column) == 2;
        } catch (SecurityException e) {
            return false;
        }
    }
}
