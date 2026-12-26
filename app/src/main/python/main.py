import json
import time


def olay(yazici, tur, **alanlar):
    alanlar["tur"] = tur
    yazici.yaz(json.dumps(alanlar, ensure_ascii=False))


def run(yazici, bayrak, argumanlar_json):
    """Kotlin tarafından çağrılan giriş noktası."""
    argumanlar = json.loads(argumanlar_json)
    gorev = argumanlar.get("gorev", "bilinmiyor")

    olay(yazici, "basladi", gorev=gorev)

    # İskelet ilerleme akışı; fazlarda gerçek işler buraya bağlanacak
    for adim in range(1, 11):
        if bayrak.durduruldu():
            olay(yazici, "iptal", gorev=gorev)
            return
        time.sleep(0.05)
        olay(yazici, "ilerleme", gorev=gorev, yuzde=adim * 10)

    olay(yazici, "bitti", gorev=gorev)
