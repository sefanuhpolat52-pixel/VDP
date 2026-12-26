# Prime Video katalog betiği
# Kotlin tarafı "gorev" alanıyla hangi işin yapılacağını söyler.
import json

import requests

MASAUSTU_UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
)

WEB = "https://www.primevideo.com"
KONAKLAR = [
    "https://atv-ps-eu.primevideo.com",
    "https://atv-ps.primevideo.com",
]
ZAMAN_ASIMI = 25


def olay(yazici, tur, **alanlar):
    alanlar["tur"] = tur
    yazici.yaz(json.dumps(alanlar, ensure_ascii=False))


def basliklar(argumanlar):
    # Prime istekleri masaüstü tarayıcı gibi görünmeli
    return {
        "User-Agent": argumanlar.get("ua") or MASAUSTU_UA,
        "Cookie": argumanlar.get("cerez") or "",
        "Accept": "application/json, text/plain, */*",
        "Accept-Language": "tr-TR,tr;q=0.9,en-US;q=0.8,en;q=0.7",
        "Origin": WEB,
        "Referer": WEB + "/",
    }


def istek(adres, argumanlar, params=None):
    try:
        yanit = requests.get(
            adres,
            headers=basliklar(argumanlar),
            params=params,
            timeout=ZAMAN_ASIMI,
            allow_redirects=True,
        )
        return yanit.status_code, yanit.text
    except Exception as hata:
        return 0, str(hata)


def katalog_istek(yol, argumanlar, params):
    # Bölge sunucusu cevap vermezse genel sunucuya düşer
    son_kod = 0
    for konak in KONAKLAR:
        kod, govde = istek(konak + yol, argumanlar, params)
        son_kod = kod
        if kod == 200:
            return kod, govde
        if kod in (401, 403):
            return kod, govde
    return son_kod, ""


def _yuru(dugum, toplayici, derinlik=0):
    # Bilinmeyen JSON yapısında ilgili alanları bulmak için tüm ağaç gezilir
    if derinlik > 14:
        return
    if isinstance(dugum, dict):
        toplayici(dugum)
        for deger in dugum.values():
            _yuru(deger, toplayici, derinlik + 1)
    elif isinstance(dugum, list):
        for deger in dugum:
            _yuru(deger, toplayici, derinlik + 1)


def _kapak(dugum):
    resimler = dugum.get("images") or dugum.get("image") or {}
    if isinstance(resimler, str):
        return resimler
    if isinstance(resimler, dict):
        for anahtar in ("packshot", "cover", "poster", "boxArt", "titleImage"):
            deger = resimler.get(anahtar)
            if isinstance(deger, dict) and deger.get("url"):
                return str(deger["url"])
            if isinstance(deger, str) and deger:
                return deger
    return str(dugum.get("imageUrl") or "")


def _oge(dugum):
    kimlik = dugum.get("titleId") or dugum.get("asin") or ""
    ad = dugum.get("title") or dugum.get("name") or ""
    if not kimlik or not ad:
        return None
    return {
        "kimlik": str(kimlik),
        "ad": str(ad),
        "kapak": _kapak(dugum),
        "yil": str(dugum.get("releaseYear") or dugum.get("year") or ""),
        "tur": str(dugum.get("titleType") or dugum.get("contentType") or ""),
    }


def _raflar(govde):
    raflar = []
    gorulen = set()

    def topla(dugum):
        ogeler = dugum.get("items")
        if not isinstance(ogeler, list) or len(ogeler) < 2:
            return
        liste = []
        kimlikler = set()
        for ham in ogeler:
            if not isinstance(ham, dict):
                continue
            oge = _oge(ham)
            if oge and oge["kimlik"] not in kimlikler:
                kimlikler.add(oge["kimlik"])
                liste.append(oge)
        if len(liste) < 2:
            return
        ad = dugum.get("title") or dugum.get("header") or dugum.get("widgetTitle") or "Öne çıkanlar"
        anahtar = str(ad) + "|" + liste[0]["kimlik"]
        if anahtar in gorulen:
            return
        gorulen.add(anahtar)
        raflar.append({"ad": str(ad), "ogeler": liste})

    _yuru(govde, topla)
    return raflar[:15]


def _sezonlar(govde):
    sezonlar = []
    gorulen = set()

    def topla(dugum):
        # Bölümlerin de sezon numarası var; bölümleri burada atlıyoruz
        if dugum.get("episodeNumber") is not None:
            return
        numara = dugum.get("seasonNumber")
        kimlik = dugum.get("titleId") or dugum.get("seasonId")
        if numara is None or not kimlik or str(kimlik) in gorulen:
            return
        gorulen.add(str(kimlik))
        sezonlar.append({
            "no": int(numara),
            "kimlik": str(kimlik),
            "ad": str(dugum.get("title") or ("Sezon " + str(numara))),
        })

    _yuru(govde, topla)
    sezonlar.sort(key=lambda sezon: sezon["no"])
    return sezonlar


def _bolumler(govde):
    bolumler = []
    gorulen = set()

    def topla(dugum):
        numara = dugum.get("episodeNumber")
        kimlik = dugum.get("titleId") or dugum.get("asin")
        if numara is None or not kimlik or str(kimlik) in gorulen:
            return
        gorulen.add(str(kimlik))
        bolumler.append({
            "kimlik": str(kimlik),
            "sezon": int(dugum.get("seasonNumber") or 1),
            "no": int(numara),
            "ad": str(dugum.get("title") or dugum.get("name") or ("Bölüm " + str(numara))),
            "sure": str(dugum.get("duration") or ""),
        })

    _yuru(govde, topla)
    bolumler.sort(key=lambda bolum: (bolum["sezon"], bolum["no"]))
    return bolumler


def _dogrula(yazici, argumanlar):
    kod, govde = istek(WEB + "/gp/video/storefront", argumanlar)
    if kod in (401, 403):
        olay(yazici, "oturum_bitti")
        return
    if kod != 200:
        olay(yazici, "hata", mesaj="Oturum doğrulanamadı (kod %s)" % kod)
        return
    if "/ap/signin" in govde:
        olay(yazici, "oturum_bitti")
        return
    olay(yazici, "bitti", veri={"gecerli": True})


def _ana_raflar(yazici, bayrak, argumanlar):
    params = {
        "deviceTypeId": "gti-web",
        "gascEnabled": "false",
        "marketplaceId": "primevideo",
        "pageType": "home",
        "pageId": "home",
    }
    kod, govde = katalog_istek("/catalog/GetHomepage", argumanlar, params)
    if bayrak.durduruldu():
        olay(yazici, "iptal")
        return
    if kod in (401, 403):
        olay(yazici, "oturum_bitti")
        return
    if kod != 200 or not govde:
        olay(yazici, "hata", mesaj="Ana sayfa alınamadı (kod %s)" % kod)
        return
    try:
        veri = json.loads(govde)
    except Exception:
        olay(yazici, "hata", mesaj="Ana sayfa yanıtı okunamadı")
        return
    olay(yazici, "bitti", veri=_raflar(veri))


def _ara(yazici, argumanlar):
    terim = (argumanlar.get("terim") or "").strip()
    if not terim:
        olay(yazici, "hata", mesaj="Arama terimi boş")
        return

    params = {
        "deviceTypeId": "gti-web",
        "gascEnabled": "false",
        "searchTerm": terim,
        "pageType": "search",
    }
    kod, govde = katalog_istek("/catalog/GetSearchPage", argumanlar, params)
    if kod in (401, 403):
        olay(yazici, "oturum_bitti")
        return
    if kod != 200 or not govde:
        olay(yazici, "hata", mesaj="Arama yapılamadı (kod %s)" % kod)
        return
    try:
        veri = json.loads(govde)
    except Exception:
        olay(yazici, "hata", mesaj="Arama yanıtı okunamadı")
        return

    ogeler = []
    kimlikler = set()

    def topla(dugum):
        oge = _oge(dugum)
        if oge and oge["kimlik"] not in kimlikler:
            kimlikler.add(oge["kimlik"])
            ogeler.append(oge)

    _yuru(veri, topla)
    olay(yazici, "bitti", veri=ogeler[:60])


def _detay(yazici, argumanlar):
    kimlik = argumanlar.get("kimlik") or ""
    if not kimlik:
        olay(yazici, "hata", mesaj="Kimlik boş")
        return

    params = {
        "deviceTypeId": "gti-web",
        "gascEnabled": "false",
        "titleId": kimlik,
        "pageType": "detail",
    }
    kod, govde = katalog_istek("/catalog/GetDetailPage", argumanlar, params)
    if kod in (401, 403):
        olay(yazici, "oturum_bitti")
        return
    if kod != 200 or not govde:
        olay(yazici, "hata", mesaj="Detay alınamadı (kod %s)" % kod)
        return
    try:
        veri = json.loads(govde)
    except Exception:
        olay(yazici, "hata", mesaj="Detay yanıtı okunamadı")
        return

    baslik = None
    ozet = ""

    def topla(dugum):
        nonlocal baslik, ozet
        if baslik is None:
            aday = dugum.get("titleId") or dugum.get("asin")
            if aday and str(aday) == kimlik:
                oge = _oge(dugum)
                if oge:
                    baslik = oge
        if not ozet:
            for anahtar in ("synopsis", "description", "plotSummary", "longSynopsis"):
                deger = dugum.get(anahtar)
                if isinstance(deger, str) and deger:
                    ozet = deger
                    break

    _yuru(veri, topla)

    if baslik is None:
        olay(yazici, "hata", mesaj="Başlık bilgisi bulunamadı")
        return

    olay(yazici, "bitti", veri={
        "baslik": baslik,
        "ozet": ozet,
        "sezonlar": _sezonlar(veri),
        "bolumler": _bolumler(veri),
    })


def _calistir(yazici, bayrak, argumanlar_json):
    try:
        argumanlar = json.loads(argumanlar_json or "{}")
    except Exception:
        olay(yazici, "hata", mesaj="Argüman okunamadı")
        return

    gorev = argumanlar.get("gorev") or ""

    if gorev == "dogrula":
        _dogrula(yazici, argumanlar)
    elif gorev == "ana_raflar":
        _ana_raflar(yazici, bayrak, argumanlar)
    elif gorev == "ara":
        _ara(yazici, argumanlar)
    elif gorev == "detay":
        _detay(yazici, argumanlar)
    else:
        olay(yazici, "hata", mesaj="Bilinmeyen görev: " + gorev)


def run(yazici, bayrak, argumanlar_json):
    """Kotlin tarafından çağrılan giriş noktası."""
    try:
        _calistir(yazici, bayrak, argumanlar_json)
    except Exception as hata:
        olay(yazici, "hata", mesaj="Beklenmeyen hata: %s" % hata)
