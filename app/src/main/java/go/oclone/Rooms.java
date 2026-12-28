package go.oclone;

import android.content.pm.ApplicationInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.GmsCore;
import top.niunaijun.blackbox.core.system.user.BUserInfo;

/**
 * Pemetaan ruang clone yang dilihat pengguna ke user engine.
 *
 * Ruang 1 = user engine 0 (ruang clone lama, data tidak berubah).
 * Ruang 2 = user engine 1, ruang 3 = user engine 2, dan seterusnya.
 *
 * Clone di halaman awal tampil dengan nama asli aplikasinya;
 * ruangnya dibedakan keterangan "Ruang N" di bawah nama.
 */
final class Rooms {

    private Rooms() {
    }

    static int engineUserId(int room) {
        return room - 1;
    }

    static int roomOf(int engineUserId) {
        return engineUserId + 1;
    }

    /** Semua ruang yang sudah dibuat di engine, urut menaik. */
    static List<Integer> existingRooms() {
        TreeSet<Integer> rooms = new TreeSet<>();
        List<BUserInfo> users = BlackBoxCore.get().getUsers();
        if (users != null) {
            for (BUserInfo user : users) {
                if (user != null && user.id >= 0) {
                    rooms.add(roomOf(user.id));
                }
            }
        }
        if (rooms.isEmpty()) {
            BlackBoxCore.get().createUser(0);
            rooms.add(1);
        }
        return new ArrayList<>(rooms);
    }

    static void ensureRoom(int room) {
        BlackBoxCore.get().createUser(engineUserId(room));
    }

    static List<ApplicationInfo> installedInRoom(int room) {
        List<ApplicationInfo> installed = BlackBoxCore.get()
                .getInstalledApplications(0, engineUserId(room));
        return installed != null ? installed : Collections.emptyList();
    }

    static boolean hasUserClone(int room, String hostPackage) {
        return hasUserClone(installedInRoom(room), hostPackage);
    }

    /** Dari daftar yang sudah dipindai, tanpa pindai ulang. */
    static boolean hasUserClone(List<ApplicationInfo> installed,
                                String hostPackage) {
        for (ApplicationInfo info : installed) {
            if (info.packageName.equals(hostPackage)) continue;
            if (!GmsCore.isGoogleAppOrService(info.packageName)) return true;
        }
        return false;
    }

    /** Layanan Google Play terpasang di ruang ini atau tidak. */
    static boolean gmsInstalled(int room) {
        return gmsInstalled(room, null);
    }

    /** installed boleh null (dipindai di sini) atau daftar yang
     *  sudah dipindai pemanggil, agar satu ruang cukup dipindai
     *  sekali untuk cek clone pengguna dan layanan Google. */
    static boolean gmsInstalled(int room,
                                List<ApplicationInfo> installed) {
        try {
            if (BlackBoxCore.get().isInstallGms(engineUserId(room))) return true;
        } catch (Throwable ignored) {
        }
        if (installed == null) installed = installedInRoom(room);
        for (ApplicationInfo info : installed) {
            if ("com.google.android.gms".equals(info.packageName)
                    || "com.android.vending".equals(info.packageName)) {
                return true;
            }
        }
        return false;
    }

    /** Format keterangan Greo: [1, 3], urut menaik. */
    static String formatRooms(List<Integer> rooms) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < rooms.size(); i++) {
            if (i > 0) out.append(" | ");
            out.append("[ ").append(rooms.get(i)).append(" ]");
        }
        return out.toString();
    }
}
