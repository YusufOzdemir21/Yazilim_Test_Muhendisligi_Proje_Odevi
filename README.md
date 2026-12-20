# Rota Kargo — servis regresyon testleri

Kargo ücretini hesaplayan yerel Java servisi ve gerçek HTTP üzerinden çalışan REST Assured testleri. Örnek tarife bir taşıyıcıya ait değildir. [Konuşmacı notlu sunum](sunum/Rota-Kargo.pptx) · [PDF](sunum/Rota-Kargo.pdf) · [Koşum özeti](rapor/regresyon.txt)

## Çalıştırma

JDK 17 veya 21 ve Maven 3.9.x kurun; `java -version` ve `mvn -v` ile Maven'ın kullandığı JDK'yı kontrol edin. İlk çalıştırmada Maven Central erişimi gerekir. `pom.xml` ile aynı dizinde:

```sh
mvn test
mvn compile exec:java
```

İkinci komut servisi açık tutar. Güncel bir tarayıcıda **http://127.0.0.1:8080/** adresini açın. Durdurmak için `Ctrl+C`; port doluysa `mvn -Dport=8081 compile exec:java` ile başlatıp adresin portunu değiştirin. Sunumdan önce iki komutu da bir kez çalıştırın. Aynı makinede bağımlılıklar indirildikten sonra `mvn -o test` ve `mvn -o compile exec:java` ile çevrimdışı çalışabilirsiniz.

Testler ayrıca uygulama başlatmanızı gerektirmez. JUnit sınıfı, gerçek servisi `127.0.0.1` üzerinde işletim sisteminin seçtiği boş bir portta açıp koşum sonunda kapatır. Uygulama yalnızca yerel erişim içindir. Hesap, anahtar, veritabanı, harici API veya yapay zekâ aboneliği yoktur. Kayıt tutulmaz.

**Bağımlılıklar:** JDK HTTP Server, Jackson Databind 2.21.10, test kapsamında REST Assured 6.0.0 ve JUnit Jupiter 5.13.4. Derleme, test ve çalıştırma eklentileri `pom.xml` içinde sürümlenmiştir. Arayüz için ayrı kurulum gerekmez.

## Sözleşme ve demo verileri

- `GET /api/tarife` → 200; `minKg: 1`, `maxKg: 30`, `ilkKg: 50`, `ekKg: 10`, `ekspresFarki: 40`, `paraBirimi: "TRY"`.
- `POST /api/teklif` → 200; `Content-Type: application/json`. Yalnız `kg` (1–30 dahil, JSON tamsayısı) ve `hizmet` (`standart` veya `ekspres`) kabul edilir. İlk kg 50 TL, ilave her kg 10 TL. Ekspres gönderi başına bir kez 40 TL ekler. Hesaplama kaynak oluşturmaz.
- Hatalar `{"hata":"…"}` biçimindedir: 400 geçersiz girdi/JSON, 404 bilinmeyen yol, 405 yanlış yöntem (`Allow` başlığıyla), 413 gövde 4096 baytı aşıyor, 415 JSON olmayan içerik türü.

Örnek POST gövdesi ve beklenen yanıt:

```json
{"kg":3,"hizmet":"ekspres"}
```

```json
{"kg":3,"hizmet":"ekspres","temelUcret":50,"ekAgirlikUcreti":20,"hizmetFarki":40,"toplam":110,"paraBirimi":"TRY"}
```

## Canlı anlatım

1. Sayfa açıldığında GET tarifeyi, POST 3 kg standart örneğini getirir. 70 TL'yi gösterin. **Servis çağrıları** altında iki satırı açın. Bunlar son gerçek çağrılardır; tarayıcı ölçümleri JUnit sonucu değildir.
2. **Ekspres** seçin ve **Ücreti hesapla** düğmesine basın. 50 + 20 + 40 = 110 TL. 31 kg girin: arayüz isteği durdurur. Doğrudan API'ye aynı girdiyi gönderen test 400 ve hata metnini bekler.
3. [KargoApiTest.java](src/test/java/tr/rota/KargoApiTest.java) içinde `istek()` ile adresi, `tarifeyiGetirir` ile GET'i, `ucretiHesaplar` ile JSON gövdeyi ve `@CsvSource` verilerini gösterin. Beklentiler üretim kodundan hesaplanmaz. `dogrula` her yanıtta kod, JSON türü ve süreyi denetler; `.body` kontrolleri senaryoya özeldir.
4. İkinci terminalde `mvn test` çalıştırın. Ayrıntılar `target/surefire-reports/` dizinine yazılır. Başarısız doğrulamada istek ve yanıt kayda girer.
5. İsteğe bağlı karşı örnek: `mvn -Dtest=KargoApiTest#tarifeyiGetirir -DlimitMs=0 test` **bilerek başarısız olur**. HTTP 200 tek başına yeterli değildir. Ardından normal eşiğe dönmek ve raporu yenilemek için `mvn test` çalıştırın.

V2 belgesinde **x için sayı veya birim verilmemiştir**. Bu projenin yerel hedefi her yanıtta **süre < 2000 ms**; eşitlik geçmez. `mvn -DlimitMs=1500 test` gibi bir komutla değiştirilebilir. REST Assured istemci tarafında ölçer; makine yükü ve ilk çağrı maliyeti sonucu etkileyebilir. Bu, eşzamanlı yük veya kapasite testi değildir.

## Gereksinim ve test izlenebilirliği

| V2 / uygulama koşulu | Gerçekleştirme ve kontrol |
|---|---|
| Java, Maven, JUnit, REST Assured; kendi servisi | `pom.xml`, [KargoSunucusu](src/main/java/tr/rota/KargoSunucusu.java), [Tarife](src/main/java/tr/rota/Tarife.java), `KargoApiTest` |
| GET ve beklenen değerler | `tarifeyiGetirir`: alt/üst sınır, üç ücret ve para birimi |
| Gövdeli POST | `ucretiHesaplar`: 7 örnekte kg, hizmet, kalemler, toplam, para birimi |
| Durum kodu, yanıt gövdesi ve süre | Tüm HTTP yanıtlarında `dogrula` ve vaka bazlı alan kontrolleri; olumsuz yanıtta `hata` metni ve `toplam` alanının yokluğu |
| Denklik payları ve üç noktalı sınır analizi | 0/1/2 ve 29/30/31 kg, negatif, kesirli, metin, null, büyük sayı, geçersiz hizmet |
| İstisnalar | Eksik/fazla alan, boş/bozuk/çift anahtarlı JSON, ikinci JSON, 4096/4097 bayt, yol, yöntem ve içerik türü |
| Tekrarlanabilir regresyon | Bağımsız yerel koşum, sabit beklenen sonuçlar, parametreli testler, Maven Surefire raporu |
| Yapay zekâ destekli test mühendisliği ve kod gösterimi | `sunum/` altındaki PPTX, konuşmacı notları, PDF ve yukarıdaki demo akışı hazır. Derste sunumu ve canlı gösterimi öğrencinin yapması gerekir. |
| Herkese açık kişisel GitHub deposu ve URL | Kod ve sunumu birlikte yayınlayıp bağlantıyı paylaşmak için aşağıdaki adımları izleyin. |

## Doğrulama kaydı

17 Aralık 2026, Linux x64, OpenJDK 21.0.13.1, Maven 3.9.12. `mvn test` ve ardından çevrimdışı koşum başarılı. [Son çevrimdışı koşum](rapor/regresyon.txt): **34 test geçti, 0 başarısız, 0 hata, 0 atlandı**. Boyut ve yöntem testleri ikişer çağrı yaptığı için toplam 36 HTTP yanıtı var. Gözlenen aralık 4–385 ms. Beklenen ve gerçekleşen sayılar:

| HTTP | Beklenen | Gerçekleşen |
|---|---:|---:|
| 200 | 9 | 9 |
| 400 | 22 | 22 |
| 404 | 1 | 1 |
| 405 | 2 | 2 |
| 413 | 1 | 1 |
| 415 | 1 | 1 |

[Kontrollü eşik ihlali](rapor/bilincli-esik-ihlali.txt) ayrı bir deneydir: 200 yanıtı 364 ms sürdü ve `< 0 ms` kontrolü beklendiği gibi testi düşürdü. Normal paket sonrasında yeniden geçti. `rapor/` dosyaları ilgili konsol satırlarının özetidir; yeni koşumlar bunları değiştirmez.

Chrome'da 1366, 1024, 781, 768, 390 ve 320 piksel genişliklerinde yatay taşma kontrol edildi. Form, artı/eksi sınırları, ilk hesap, iki hizmet, JSON satırları, boş/negatif/0/31/kesirli giriş, çevrimdışı gönderim ve yeniden bağlanma ayrı bir tarayıcı kontrolünden geçti; 34 JUnit testine dahil değildir. Diğer tarayıcılar, fiziksel telefonlar ve üretim yükü doğrulanmadı.

## GitHub teslimi

Kendi hesabınızda boş ve **Public** bir `rota-kargo` deposu oluşturun. Yalnızca bu proje dizinindeki `.gitignore`, `pom.xml`, `README.md`, `src/`, `rapor/` ve `sunum/` öğelerini depo köküne yükleyin. `target/`, ders belgeleri veya kişisel erişim bilgilerini yüklemeyin. Oturum kapalıyken depoyu açıp hem kodun hem PPTX'in erişilebilir olduğunu denetleyin ve tarayıcıdaki gerçek depo URL'sini paylaşın.

Alternatif: Git ve GitHub CLI ile **henüz uzak depo oluşturmadıysanız** proje dizininde:

```sh
gh auth login
git init -b main
git add .gitignore pom.xml README.md src rapor sunum
git commit -m "Rota Kargo: servis regresyon testleri ve sunum"
gh repo create rota-kargo --public --source=. --remote=origin --push
gh repo view --json url -q .url
```

## Kaynaklar

Ödev V2 s. 1 kapsamı belirler. ISTQB® Temel Seviye Ders Programı (© ISTQB 2018, §1.4, §2.3–2.4, §4.2, §6) ve ISTQB Yazılım Testi Terimler Sözlüğü (© Yazılım Test ve Kalite Derneği, 2014, s. 61–62) terminoloji ve test tasarımı için kullanıldı. A. Akın, *Sektörde Yazılım Test Mühendisliği* s. 26–40, 47, 75–77; *SDLC Boyunca Test: Bakım Testleri ve Etki Analizi*, Hafta 6, slayt 38–47. [REST Assured](https://rest-assured.io/) · [Kullanım kılavuzu](https://github.com/rest-assured/rest-assured/wiki/Usage) · [JUnit](https://junit.org/) · [Maven](https://maven.apache.org/).
