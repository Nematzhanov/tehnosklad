package ru.tehnosklad.data;

import android.content.Context;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Arrays;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

import ru.tehnosklad.R;

/**
 * Защищённое соединение с сервером ТехноСклад. Приложение доверяет ровно одному сертификату — сертификату
 * нашего сервера (res/raw/tehnosklad_server.pem), а не адресу. Поэтому IP-адрес Mac в сети может меняться,
 * а подменить сервер чужим компьютером в той же Wi-Fi нельзя: у него нет нашего закрытого ключа.
 * Открытый HTTP не используется вовсе.
 */
final class Tls {
    private static SSLSocketFactory factory;
    private static Certificate pinned;

    private Tls() {}

    static synchronized void init(Context c) {
        if (factory != null) return;
        try (InputStream in = c.getResources().openRawResource(R.raw.tehnosklad_server)) {
            pinned = CertificateFactory.getInstance("X.509").generateCertificate(in);
            KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
            ks.load(null, null);
            ks.setCertificateEntry("tehnosklad", pinned);
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(ks);
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, tmf.getTrustManagers(), null);
            factory = ctx.getSocketFactory();
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось подготовить защищённое соединение", e);
        }
    }

    /** Сертификат уже проверен цепочкой доверия; здесь дополнительно сверяем, что это именно он, байт в байт. */
    private static final HostnameVerifier SAME_CERT = (host, session) -> {
        try {
            Certificate[] chain = session.getPeerCertificates();
            return chain.length > 0 && Arrays.equals(chain[0].getEncoded(), pinned.getEncoded());
        } catch (Exception e) {
            return false;
        }
    };

    static HttpURLConnection open(String url, int connectMs, int readMs) throws java.io.IOException {
        if (!url.startsWith("https://")) throw new java.io.IOException("Разрешено только HTTPS");
        HttpsURLConnection c = (HttpsURLConnection) new URL(url).openConnection();
        c.setSSLSocketFactory(factory);
        c.setHostnameVerifier(SAME_CERT);
        c.setConnectTimeout(connectMs);
        c.setReadTimeout(readMs);
        c.setUseCaches(false);
        return c;
    }
}
