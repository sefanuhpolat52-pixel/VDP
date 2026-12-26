# Prime Video katalog betiği
# Kotlin tarafı "gorev" alanıyla hangi işin yapılacağını söyler.
import json
import random
import re
from urllib.parse import quote

import requests

MASAUSTU_UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
)

WEB = "https://www.primevideo.com"

# Katalog önce web konaginda denenir; tutmazsa bolge konaklari
KONAKLAR = [
    WEB,
    "https://atv-ps.primevideo.com",
    "https://atv-ps-eu.primevideo.com",
]

# Web cerezi "gti-web" ile calisir; tutmazsa uygulama cihaz kimligi denenir
CIHAZLAR = ["gti-web", "AOAGZA014O5RE"]

PAZAR = "A3K6Y4MI8GDYMT"
ZAMAN_ASIMI = 8
DENEME_SINIRI = 7

HOME_YOLLAR = [
    "/cdp/catalog/GetHomepage",
    "/cdp/catalog/GetPage",
    "/cdp/catalog/GetStorefrontPage",
]
ARA_YOLLAR = [
    "/cdp/catalog/GetSearchPage",
    "/cdp/catalog/GetSearch",
    "/cdp/catalog/GetSearchResults",
]
DETAY_YOLLAR = [
    "/cdp/catalog/GetDetailPage",
    "/cdp/catalog/GetTitleDetail",
    "/cdp/catalog/GetDetail",
]

# Calisan konak, yol ve cihaz; oturum boyunca hatirlanir
_CALISAN = None
_CIHAZ_KIMLIK = ""


def olay(yazici, tur, **alanlar):
    alanlar["tur"] = tur
    yazici.yaz(json.dumps(alanlar, ensure_ascii=False))


def cihaz_kimlik():
    # Istekler arasinda sabit kalan rastgele cihaz kimligi
    global _CIHAZ_KIMLIK
    if not _CIHAZ_KIMLIK:
        _CIHAZ_KIMLIK = "".join(random.choice("0123456789abcdef") for _ in range(40))
    return _CIHAZ_KIMLIK


def giris_var(argumanlar):
    # Giriş yapilmadiysa cerezde session-token bulunmaz
    return "session-token" in (argumanlar.get("cerez") or "")


def basliklar(argumanlar):
    # Prime istekleri masaüstü tarayıcı gibi görünmeli
    return {
        "User-Agent": argumanlar.get("ua") or MASAUSTU_UA,
        "Cookie": argumanlar.get("cerez") or "",
        "Accept": "application/json, text/plain, */*",
        "Accept-Language": "tr-TR,tr;q=0.9,en-US;q=0.8,en;q=0.7",
        "Origin": WEB,
        "Referer": WEB + "/",
        "x-requested-with": "XMLHttpRequest",
        "Sec-Fetch-Dest": "empty",
        "Sec-Fetch-Mode": "cors",
        "Sec-Fetch-Site": "same-origin",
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


def parametreler(cihaz, ek):
    # Katalog isteklerinin zorunlu ortak parametreleri
    ortak = {
        "deviceTypeID": cihaz,
        "deviceID": cihaz_kimlik(),
        "marketplaceID": PAZAR,
        "format": "json",
        "version": "1",
        "gascEnabled": "true",
    }
    ortak.update(ek or {})
    return ortak


def katalog_yolu(argumanlar, yollar, params):
    # Once bilinen calisan ikili, sonra sirayla adaylar denenir
    global _CALISAN

    if _CALISAN:
        konak, yol, cihaz = _CALISAN
        kod, govde = istek(konak + yol, argumanlar, parametreler(cihaz, params))
        if kod == 200 and govde:
            return kod, govde

    adaylar = []
    for konak in KONAKLAR:
        for yol in yollar[:2]:
            adaylar.append((konak, yol, CIHAZLAR[0]))
    adaylar.append((WEB, yollar[0], CIHAZLAR[1]))

    denemeler = []
    for konak, yol, cihaz in adaylar[:DENEME_SINIRI]:
        kod, govde = istek(konak + yol, argumanlar, parametreler(cihaz, params))
        denemeler.append("%s%s=%s" % (konak.replace("https://", ""), yol, kod))
        if kod == 200 and govde:
            _CALISAN = (konak, yol, cihaz)
            return kod, govde
        if kod in (401, 403):
            return kod, ""

    _CALISAN = None
    return 404, " | ".join(denemeler)


def gomulu_cek(argumanlar, yollar):
    # API tutmazsa sayfanin icindeki veriye dusulur
    son_kod = 0
    for konak in KONAKLAR:
        for yol in yollar:
            kod, govde = istek(konak + yol, argumanlar)
            son_kod = kod
            if kod == 200 and "titleId" in govde:
                return kod, govde
    return son_kod, ""


def nesne_kes(metin, bas):
    # Baslangic parantezinden itibaren dengeli JSON nesnesini keser
    derinlik = 0
    tirnak = False
    kacis = False
    son = min(len(metin), bas + 20000)
    for i in range(bas, son):
        karakter = metin[i]
        if tirnak:
            if kacis:
                kacis = False
            elif karakter == "\\":
                kacis = True
            elif karakter == '"':
                tirnak = False
            continue
        if karakter == '"':
            tirnak = True
        elif karakter == "{":
            derinlik += 1
        elif karakter == "}":
            derinlik -= 1
            if derinlik == 0:
                return metin[bas:i + 1]
    return ""


def gomulu_nesneler(govde):
    # HTML icine gomulu JSON parcalarindaki baslik nesnelerini cikarir
    metin = govde.replace('\\"', '"').replace("\\/", "/")
    sonuc = []
    for eslesme in re.finditer(r'\{"titleId"', metin):
        parca = nesne_kes(metin, eslesme.start())
        if not parca:
            continue
        try:
            veri = json.loads(parca)
        except Exception:
            continue
        if isinstance(veri, dict):
            sonuc.append(veri)
        if len(sonuc) >= 400:
            break
    return sonuc


def _yuru(dugum, toplayici, derinlik=0):
    # Bilinmeyen JSON yapisinda ilgili alanlari bulmak icin tum agac gezilir
    if derinlik > 20:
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
    ad = dugum.get("title") or dugum.get("name") or dugum.get("titleText") or ""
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


def _gomulu_raflar(govde):
    # Gomulu veri raf adlarini tasimiyorsa tek raf halinde toplanir
    gruplar = {}
    for dugum in gomulu_nesneler(govde):
        oge = _oge(dugum)
        if not oge:
            continue
        ad = dugum.get("widgetTitle") or dugum.get("header") or "Öne çıkanlar"
        liste = gruplar.setdefault(str(ad), [])
        if all(eski["kimlik"] != oge["kimlik"] for eski in liste):
            liste.append(oge)

    raflar = []
    for ad, liste in gruplar.items():
        if len(liste) >= 2:
            raflar.append({"ad": ad, "ogeler": liste[:24]})
    if raflar:
        return raflar[:15]

    hepsi = []
    gorulen = set()
    for liste in gruplar.values():
        for oge in liste:
            if oge["kimlik"] not in gorulen:
                gorulen.add(oge["kimlik"])
                hepsi.append(oge)
    return [{"ad": "Öne çıkanlar", "ogeler": hepsi[:24]}] if hepsi else []


def _ogeler(veri):
    liste = []
    kimlikler = set()

    def topla(dugum):
        oge = _oge(dugum)
        if oge and oge["kimlik"] not in kimlikler:
            kimlikler.add(oge["kimlik"])
            liste.append(oge)

    _yuru(veri, topla)
    return liste


def _sezonlar(govde):
    sezonlar = []
    gorulen = set()

    def topla(dugum):
        # Bolumlerin de sezon numarasi var; bolumleri burada atliyoruz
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
    if not giris_var(argumanlar):
        olay(yazici, "oturum_bitti")
        return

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
    if not giris_var(argumanlar):
        olay(yazici, "oturum_bitti")
        return

    params = {"pageType": "home", "pageId": "home", "uxLocale": "tr_TR"}
    kod, govde = katalog_yolu(argumanlar, HOME_YOLLAR, params)

    if bayrak.durduruldu():
        olay(yazici, "iptal")
        return
    if kod in (401, 403):
        olay(yazici, "oturum_bitti")
        return

    raflar = []
    if kod == 200 and govde:
        try:
            raflar = _raflar(json.loads(govde))
        except Exception:
            raflar = _gomulu_raflar(govde)

    if not raflar:
        kod2, html = gomulu_cek(argumanlar, ["/gp/video/storefront", "/"])
        if bayrak.durduruldu():
            olay(yazici, "iptal")
            return
        if kod2 in (401, 403):
            olay(yazici, "oturum_bitti")
            return
        if kod2 == 200:
            raflar = _gomulu_raflar(html)

    if not raflar:
        ayrinti = govde if kod == 404 else "kod %s" % kod
        olay(yazici, "hata", mesaj="Ana sayfa alınamadı: %s" % ayrinti)
        return

    olay(yazici, "bitti", veri=raflar)


def _ara(yazici, argumanlar):
    terim = (argumanlar.get("terim") or "").strip()
    if not terim:
        olay(yazici, "hata", mesaj="Arama terimi boş")
        return
    if not giris_var(argumanlar):
        olay(yazici, "oturum_bitti")
        return

    params = {"pageType": "search", "pageId": "search", "searchTerm": terim}
    kod, govde = katalog_yolu(argumanlar, ARA_YOLLAR, params)
    if kod in (401, 403):
        olay(yazici, "oturum_bitti")
        return

    ogeler = []
    if kod == 200 and govde:
        try:
            ogeler = _ogeler(json.loads(govde))
        except Exception:
            ogeler = _ogeler(gomulu_nesneler(govde))

    if not ogeler:
        yol = "/gp/video/search?phrase=" + quote(terim)
        kod2, html = gomulu_cek(argumanlar, [yol])
        if kod2 in (401, 403):
            olay(yazici, "oturum_bitti")
            return
        if kod2 == 200:
            ogeler = _ogeler(gomulu_nesneler(html))

    if not ogeler:
        ayrinti = govde if kod == 404 else "kod %s" % kod
        olay(yazici, "hata", mesaj="Arama yapılamadı: %s" % ayrinti)
        return

    olay(yazici, "bitti", veri=ogeler[:60])


def _detay(yazici, argumanlar):
    kimlik = argumanlar.get("kimlik") or ""
    if not kimlik:
        olay(yazici, "hata", mesaj="Kimlik boş")
        return
    if not giris_var(argumanlar):
        olay(yazici, "oturum_bitti")
        return

    params = {"pageType": "detail", "pageId": "detail", "titleId": kimlik}
    kod, govde = katalog_yolu(argumanlar, DETAY_YOLLAR, params)
    if kod in (401, 403):
        olay(yazici, "oturum_bitti")
        return

    veri = None
    if kod == 200 and govde:
        try:
            veri = json.loads(govde)
        except Exception:
            veri = None

    if veri is None:
        kod2, html = gomulu_cek(argumanlar, ["/gp/video/detail/" + quote(kimlik)])
        if kod2 in (401, 403):
            olay(yazici, "oturum_bitti")
            return
        if kod2 == 200:
            veri = gomulu_nesneler(html)

    if not veri:
        ayrinti = govde if kod == 404 else "kod %s" % kod
        olay(yazici, "hata", mesaj="Detay alınamadı: %s" % ayrinti)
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

    if isinstance(veri, list):
        for dugum in veri:
            topla(dugum)
    else:
        _yuru(veri, topla)

    if baslik is None:
        olay(yazici, "hata", mesaj="Başlık bilgisi bulunamadı")
        return

    kaynak = veri if not isinstance(veri, list) else {"liste": veri}
    olay(yazici, "bitti", veri={
        "baslik": baslik,
        "ozet": ozet,
        "sezonlar": _sezonlar(kaynak),
        "bolumler": _bolumler(kaynak),
    })


def _kaynak(yazici, argumanlar):
    # Oynatma ve indirme icin MPD, lisans adresi, PSSH, ses ve altyazi
    kimlik = argumanlar.get("kimlik") or ""
    if not kimlik:
        olay(yazici, "hata", mesaj="Kimlik boş")
        return
    if not giris_var(argumanlar):
        olay(yazici, "oturum_bitti")
        return

    params = {
        "asin": kimlik,
        "deviceTypeID": CIHAZLAR[1],
        "deviceID": cihaz_kimlik(),
        "marketplaceID": PAZAR,
        "format": "json",
        "version": "1",
        "gascEnabled": "true",
        "firmware": "1",
        "operatingSystemName": "Linux",
        "consumptionType": "Streaming",
        "resourceUsage": "ImmediateConsumption",
        "deviceStreamingTechnologyOverride": "DASH",
        "deviceProtocolOverride": "Https",
        "deviceDrmOverride": "CENC",
        "deviceBitrateAdaptationsOverride": "CVBR,CBR",
        "videoMaterialType": "Feature",
        "supportedDRMKeyScheme": "DUAL_KEY",
        "subtitleFormat": "TTMLv2",
        "audioTrackId": "all",
        "languageFeature": "MLFv2",
        "desiredResources": "PlaybackUrls,SubtitleUrls,ForcedNarratives,TransitionTimecodes",
    }

    kod = 0
    govde = ""
    for konak in KONAKLAR:
        kod, govde = istek(konak + "/cdp/catalog/GetPlaybackResources", argumanlar, params)
        if kod == 200 and govde:
            break
        if kod in (401, 403):
            break

    if kod in (401, 403):
        olay(yazici, "oturum_bitti")
        return
    if kod != 200 or not govde:
        olay(yazici, "hata", mesaj="Kaynak alınamadı (kod %s)" % kod)
        return

    try:
        veri = json.loads(govde)
    except Exception:
        olay(yazici, "hata", mesaj="Kaynak yanıtı okunamadı")
        return

    sonuc = {"mpd": "", "pssh": "", "lisans": "", "sesler": [], "altyazilar": []}
    yigin = [veri]
    while yigin:
        dugum = yigin.pop()
        if isinstance(dugum, list):
            yigin.extend(dugum)
            continue
        if not isinstance(dugum, dict):
            continue
        for anahtar, deger in dugum.items():
            anahtar = anahtar.lower()
            if isinstance(deger, str) and deger:
                if anahtar in ("mpd", "manifesturl", "dashmanifesturl") and not sonuc["mpd"]:
                    sonuc["mpd"] = deger
                if anahtar in ("licenseurl", "widevinelicenseurl") and not sonuc["lisans"]:
                    sonuc["lisans"] = deger
                if "pssh" in anahtar and not sonuc["pssh"]:
                    sonuc["pssh"] = deger
            if isinstance(deger, list) and anahtar in ("audiotracks", "audiotracklist"):
                for ses in deger:
                    if isinstance(ses, dict):
                        sonuc["sesler"].append({
                            "id": str(ses.get("audioTrackId") or ""),
                            "dil": str(ses.get("languageCode") or ""),
                            "ad": str(ses.get("displayName") or ""),
                        })
            if isinstance(deger, list) and anahtar in ("subtitleurls", "subtitletracks"):
                for alt in deger:
                    if isinstance(alt, dict):
                        sonuc["altyazilar"].append({
                            "dil": str(alt.get("languageCode") or ""),
                            "ad": str(alt.get("displayName") or ""),
                            "url": str(alt.get("url") or ""),
                        })
            yigin.append(deger)

    if not sonuc["mpd"]:
        olay(yazici, "hata", mesaj="MPD adresi yanıtta yok")
        return

    # PSSH yanitta yoksa manifestin icinden okunur
    if not sonuc["pssh"]:
        kod2, mpd = istek(sonuc["mpd"], argumanlar)
        if kod2 == 200 and mpd:
            eslesme = re.search(r"<cenc:pssh[^>]*>([^<]+)</cenc:pssh>", mpd)
            if eslesme:
                sonuc["pssh"] = eslesme.group(1).strip()

    olay(yazici, "bitti", veri=sonuc)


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
    elif gorev == "kaynak":
        _kaynak(yazici, argumanlar)
    else:
        olay(yazici, "hata", mesaj="Bilinmeyen görev: " + gorev)


def run(yazici, bayrak, argumanlar_json):
    """Kotlin tarafından çağrılan giriş noktası."""
    try:
        _calistir(yazici, bayrak, argumanlar_json)
    except Exception as hata:
        olay(yazici, "hata", mesaj="Beklenmeyen hata: %s" % hata)
