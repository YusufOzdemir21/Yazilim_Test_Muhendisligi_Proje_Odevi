package tr.rota;

import com.sun.net.httpserver.HttpServer;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.lessThan;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasKey;

class KargoApiTest {
    private static final long LIMIT_MS = Long.parseLong(System.getProperty("limitMs", "2000"));
    private static final String TARIFE = "/api/tarife";
    private static final String TEKLIF = "/api/teklif";
    private static HttpServer sunucu;

    @BeforeAll
    static void baslat() throws IOException {
        sunucu = KargoSunucusu.baslat(0);
    }

    @AfterAll
    static void durdur() {
        if (sunucu != null) sunucu.stop(0);
    }

    private RequestSpecification istek() {
        return given().baseUri("http://127.0.0.1").port(sunucu.getAddress().getPort())
                .accept(ContentType.JSON).log().ifValidationFails();
    }

    private ValidatableResponse dogrula(Response yanit, int durum) {
        System.out.printf("HTTP %d | %d ms | sınır < %d ms%n", yanit.statusCode(), yanit.time(), LIMIT_MS);
        return yanit.then().log().ifValidationFails()
                .statusCode(durum).contentType(ContentType.JSON)
                .time(lessThan(LIMIT_MS), TimeUnit.MILLISECONDS);
    }

    @Test
    void tarifeyiGetirir() {
        Response yanit = istek().when().get(TARIFE);
        dogrula(yanit, 200)
                .body("minKg", equalTo(1), "maxKg", equalTo(30))
                .body("ilkKg", equalTo(50), "ekKg", equalTo(10))
                .body("ekspresFarki", equalTo(40), "paraBirimi", equalTo("TRY"));
    }

    @ParameterizedTest(name = "{0} kg {1}: {4} TL")
    @CsvSource({
            // kg, hizmet, ek ağırlık ücreti, hizmet farkı, toplam
            "1,  standart,   0,  0,  50",
            "2,  standart,  10,  0,  60",
            "3,  standart,  20,  0,  70",
            "3,  ekspres,   20, 40, 110",
            "29, ekspres,  280, 40, 370",
            "30, standart, 290,  0, 340",
            "30, ekspres,  290, 40, 380"
    })
    void ucretiHesaplar(int kg, String hizmet, int ek, int fark, int toplam) {
        String govde = """
                {"kg": %d, "hizmet": "%s"}
                """.formatted(kg, hizmet);
        Response yanit = istek().contentType(ContentType.JSON).body(govde).when().post(TEKLIF);
        dogrula(yanit, 200)
                .body("kg", equalTo(kg), "hizmet", equalTo(hizmet))
                .body("temelUcret", equalTo(50), "ekAgirlikUcreti", equalTo(ek))
                .body("hizmetFarki", equalTo(fark), "toplam", equalTo(toplam))
                .body("paraBirimi", equalTo("TRY"));
    }

    private Response teklif(String govde) {
        return istek().contentType(ContentType.JSON).body(govde).when().post(TEKLIF);
    }

    private ValidatableResponse hata(Response yanit, int durum, String mesaj) {
        return dogrula(yanit, durum).body("hata", equalTo(mesaj)).body("$", not(hasKey("toplam")));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 31})
    void sinirDisiniReddeder(int kg) {
        hata(teklif("{\"kg\":" + kg + ",\"hizmet\":\"standart\"}"), 400,
                "Ağırlık 1–30 kg arasında olmalıdır.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "true", "\"3\"", "1.5", "4294967297"})
    void gecersizAgirligiDonusturmez(String kg) {
        hata(teklif("{\"kg\":" + kg + ",\"hizmet\":\"standart\"}"), 400,
                "Ağırlığı tam sayı olarak girin.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "acil", "Standart"})
    void tanimsizHizmetiReddeder(String hizmet) {
        hata(teklif("{\"kg\":1,\"hizmet\":\"" + hizmet + "\"}"), 400,
                "Hizmet 'standart' veya 'ekspres' olmalıdır.");
    }

    @Test
    void nullHizmetiReddeder() {
        hata(teklif("{\"kg\":1,\"hizmet\":null}"), 400, "Hizmet metin olmalıdır.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "{}", "{\"kg\":3}", "{\"hizmet\":\"ekspres\"}",
            "{\"kg\":1,\"hizmet\":\"ekspres\",\"toplam\":0}"})
    void eksikVeyaFazlaAlaniReddeder(String govde) {
        hata(teklif(govde), 400, "Yalnızca kg ve hizmet alanlarını içeren bir JSON nesnesi gönderin.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "{\"kg\":1,\"hizmet\":\"standart\"} {}",
            "{\"kg\":1,\"kg\":30,\"hizmet\":\"standart\"}"})
    void bozukVeyaBelirsizJsonuReddeder(String govde) {
        hata(teklif(govde), 400, "Geçersiz JSON gövdesi.");
    }

    @Test
    void govdeBoyutSiniriniUygular() {
        String veri = "{\"kg\":1,\"hizmet\":\"standart\"}";
        String sinir = veri + " ".repeat(4096 - veri.length());
        dogrula(teklif(sinir), 200).body("toplam", equalTo(50));
        hata(teklif(sinir + " "), 413, "İstek gövdesi en fazla 4096 bayt olabilir.");
    }

    @Test
    void yanlisIcerikTurunuReddeder() {
        hata(istek().contentType(ContentType.TEXT).body("{}").post(TEKLIF), 415,
                "Content-Type application/json olmalıdır.");
    }

    @Test
    void yanlisYontemdeDogrusunuBildirir() {
        hata(istek().get(TEKLIF), 405, "Bu adres için POST kullanın.").header("Allow", "POST");
        hata(istek().post(TARIFE), 405, "Bu adres için GET kullanın.").header("Allow", "GET");
    }

    @Test
    void bilinmeyenYoluReddeder() {
        hata(istek().get(TARIFE + "/yok"), 404, "Kaynak bulunamadı.");
    }
}
