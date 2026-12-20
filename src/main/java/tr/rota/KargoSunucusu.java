package tr.rota;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Map;

import static tr.rota.Tarife.GUNCEL;

public final class KargoSunucusu {
    private static final int MAX_BYTES = 4096;
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
    private static final Map<String, String> DOSYALAR = Map.of(
            "/", "text/html", "/stil.css", "text/css", "/uygulama.js", "text/javascript");

    public static void main(String[] args) throws IOException {
        var sunucu = baslat(Integer.parseInt(System.getProperty("port", "8080")));
        System.out.println("Rota Kargo: http://127.0.0.1:" + sunucu.getAddress().getPort());
    }

    static HttpServer baslat(int port) throws IOException {
        var sunucu = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        sunucu.createContext("/", KargoSunucusu::isle);
        sunucu.start();
        return sunucu;
    }

    private static void isle(HttpExchange istek) throws IOException {
        try (istek) {
            String yol = istek.getRequestURI().getPath();
            String tur = DOSYALAR.get(yol);
            if (tur == null && !yol.equals("/api/tarife") && !yol.equals("/api/teklif")) {
                hata(istek, 404, "Kaynak bulunamadı.");
                return;
            }
            String yontem = yol.equals("/api/teklif") ? "POST" : "GET";
            if (!yontem.equals(istek.getRequestMethod())) {
                istek.getResponseHeaders().set("Allow", yontem);
                hata(istek, 405, "Bu adres için " + yontem + " kullanın.");
            } else if (tur != null) {
                String dosya = yol.equals("/") ? "/index.html" : yol;
                try (var kaynak = KargoSunucusu.class.getResourceAsStream("/web" + dosya)) {
                    gonder(istek, 200, tur, kaynak.readAllBytes());
                }
            } else if (yol.equals("/api/tarife")) {
                json(istek, 200, GUNCEL);
            } else {
                teklif(istek);
            }
        }
    }

    private static void teklif(HttpExchange istek) throws IOException {
        String tur = istek.getRequestHeaders().getFirst("Content-Type");
        if (tur == null || !tur.split(";", 2)[0].strip().equalsIgnoreCase("application/json")) {
            hata(istek, 415, "Content-Type application/json olmalıdır.");
            return;
        }
        byte[] veri = istek.getRequestBody().readNBytes(MAX_BYTES + 1);
        if (veri.length > MAX_BYTES) {
            hata(istek, 413, "İstek gövdesi en fazla " + MAX_BYTES + " bayt olabilir.");
            return;
        }
        JsonNode govde;
        try {
            govde = JSON.readTree(veri);
        } catch (JsonProcessingException e) {
            hata(istek, 400, "Geçersiz JSON gövdesi.");
            return;
        }
        if (!govde.isObject() || govde.size() != 2 || !govde.has("kg") || !govde.has("hizmet")) {
            hata(istek, 400, "Yalnızca kg ve hizmet alanlarını içeren bir JSON nesnesi gönderin.");
            return;
        }
        JsonNode kg = govde.get("kg");
        if (!kg.isIntegralNumber() || !kg.canConvertToInt()) {
            hata(istek, 400, "Ağırlığı tam sayı olarak girin.");
            return;
        }
        if (!govde.get("hizmet").isTextual()) {
            hata(istek, 400, "Hizmet metin olmalıdır.");
            return;
        }
        Tarife.Teklif sonuc;
        try {
            sonuc = GUNCEL.hesapla(kg.intValue(), govde.get("hizmet").textValue());
        } catch (IllegalArgumentException e) {
            hata(istek, 400, e.getMessage());
            return;
        }
        json(istek, 200, sonuc);
    }

    private static void hata(HttpExchange istek, int kod, String mesaj) throws IOException {
        json(istek, kod, Map.of("hata", mesaj));
    }

    private static void json(HttpExchange istek, int kod, Object nesne) throws IOException {
        gonder(istek, kod, "application/json", JSON.writeValueAsBytes(nesne));
    }

    private static void gonder(HttpExchange istek, int kod, String tur, byte[] veri) throws IOException {
        var basliklar = istek.getResponseHeaders();
        basliklar.set("Content-Type", tur + "; charset=utf-8");
        basliklar.set("Cache-Control", "no-store");
        istek.sendResponseHeaders(kod, veri.length);
        istek.getResponseBody().write(veri);
    }
}
