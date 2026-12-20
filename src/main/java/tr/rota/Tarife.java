package tr.rota;

record Tarife(int minKg, int maxKg, int ilkKg, int ekKg, int ekspresFarki, String paraBirimi) {
    static final Tarife GUNCEL = new Tarife(1, 30, 50, 10, 40, "TRY");

    Teklif hesapla(int kg, String hizmet) {
        if (kg < minKg || kg > maxKg) {
            throw new IllegalArgumentException("Ağırlık %d–%d kg arasında olmalıdır.".formatted(minKg, maxKg));
        }
        int fark = switch (hizmet) {
            case "standart" -> 0;
            case "ekspres" -> ekspresFarki;
            default -> throw new IllegalArgumentException("Hizmet 'standart' veya 'ekspres' olmalıdır.");
        };
        int ekAgirlik = (kg - 1) * ekKg;
        return new Teklif(kg, hizmet, ilkKg, ekAgirlik, fark, ilkKg + ekAgirlik + fark, paraBirimi);
    }

    record Teklif(int kg, String hizmet, int temelUcret, int ekAgirlikUcreti,
                  int hizmetFarki, int toplam, String paraBirimi) {}
}
