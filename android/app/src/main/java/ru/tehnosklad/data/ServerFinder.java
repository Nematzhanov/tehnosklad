package ru.tehnosklad.data;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Поиск сервера ТехноСклад в локальной сети. Mac объявляет сервис _tehnosklad._tcp через Bonjour,
 * телефон находит его средствами Android (NSD) — IP-адрес знать и вводить не нужно.
 * Вызывать только из фонового потока: метод ждёт ответа сети.
 */
public final class ServerFinder {
    private static final String TYPE = "_tehnosklad._tcp";

    private ServerFinder() {}

    /** Адрес работающего сервера или исключение с понятным сообщением. */
    public static String find(Context c, String manual, String lastKnown, int timeoutMs) {
        Tls.init(c);
        if (manual != null) {
            if (healthy(manual)) return manual;
            throw new ApiRepository.ApiError(0, "Сервер " + host(manual) + " не отвечает");
        }
        List<String> quick = new ArrayList<>();
        if (lastKnown != null) quick.add(lastKnown);
        if (isEmulator()) quick.add("https://10.0.2.2:8443"); // эмулятор видит свой компьютер по этому адресу
        for (String u : quick) if (healthy(u)) return u;

        String found = discover(c, timeoutMs);
        if (found != null) return found;
        throw new ApiRepository.ApiError(0, "Подключитесь к той же Wi-Fi, что и сервер");
    }

    private static String discover(Context c, int timeoutMs) {
        NsdManager nsd = (NsdManager) c.getApplicationContext().getSystemService(Context.NSD_SERVICE);
        if (nsd == null) return null;
        LinkedBlockingQueue<String> resolved = new LinkedBlockingQueue<>();
        AtomicBoolean resolving = new AtomicBoolean();
        List<NsdServiceInfo> pending = new ArrayList<>();

        NsdManager.ResolveListener[] resolver = new NsdManager.ResolveListener[1];
        resolver[0] = new NsdManager.ResolveListener() {
            @Override public void onResolveFailed(NsdServiceInfo s, int err) { next(); }
            @Override public void onServiceResolved(NsdServiceInfo s) {
                String u = url(s);
                if (u != null) resolved.offer(u);
                next();
            }
            // Android разрешает одно разрешение адреса за раз — остальные найденные сервисы ждут очереди
            private void next() {
                NsdServiceInfo n;
                synchronized (pending) { n = pending.isEmpty() ? null : pending.remove(0); }
                if (n == null) resolving.set(false); else resolveSafe(nsd, n, resolver[0]);
            }
        };

        NsdManager.DiscoveryListener listener = new NsdManager.DiscoveryListener() {
            @Override public void onStartDiscoveryFailed(String t, int e) { }
            @Override public void onStopDiscoveryFailed(String t, int e) { }
            @Override public void onDiscoveryStarted(String t) { }
            @Override public void onDiscoveryStopped(String t) { }
            @Override public void onServiceLost(NsdServiceInfo s) { }
            @Override public void onServiceFound(NsdServiceInfo s) {
                if (resolving.compareAndSet(false, true)) resolveSafe(nsd, s, resolver[0]);
                else synchronized (pending) { pending.add(s); }
            }
        };

        try {
            nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, listener);
        } catch (Exception e) {
            return null;
        }
        try {
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (true) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0) return null;
                String u = resolved.poll(left, TimeUnit.MILLISECONDS);
                if (u != null && healthy(u)) return u;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            try { nsd.stopServiceDiscovery(listener); } catch (Exception ignore) { }
        }
    }

    @SuppressWarnings("deprecation")
    private static void resolveSafe(NsdManager nsd, NsdServiceInfo s, NsdManager.ResolveListener l) {
        try { nsd.resolveService(s, l); } catch (Exception ignore) { }
    }

    @SuppressWarnings("deprecation")
    private static String url(NsdServiceInfo s) {
        InetAddress best = null;
        if (Build.VERSION.SDK_INT >= 34) {
            for (InetAddress a : s.getHostAddresses()) if (a instanceof Inet4Address) { best = a; break; }
            if (best == null && !s.getHostAddresses().isEmpty()) best = s.getHostAddresses().get(0);
        } else {
            best = s.getHost();
        }
        if (best == null || s.getPort() <= 0) return null;
        String h = best.getHostAddress();
        if (best instanceof Inet6Address) {
            if (best.isLinkLocalAddress()) return null; // адрес с зоной интерфейса в URL не использовать
            h = "[" + h + "]";
        }
        return "https://" + h + ":" + s.getPort();
    }

    /** Отвечает ли по адресу именно наш сервер (проверяются и /api/health, и его сертификат). */
    static boolean healthy(String base) {
        HttpURLConnection c = null;
        try {
            c = Tls.open(base + "/api/health", 2000, 2500);
            if (c.getResponseCode() != 200) return false;
            byte[] buf = new byte[64];
            int n = c.getInputStream().read(buf);
            return n > 0 && new String(buf, 0, n, java.nio.charset.StandardCharsets.UTF_8).contains("ok");
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    public static String host(String url) { return url.replaceFirst("^https?://", ""); }

    public static boolean isEmulator() {
        return Build.FINGERPRINT.startsWith("generic") || Build.FINGERPRINT.contains("emulator")
                || Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish") || Build.PRODUCT.contains("sdk");
    }
}
