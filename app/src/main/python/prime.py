# Prime Video katalog betiği
# Kotlin tarafı "gorev" alanıyla hangi işin yapılacağını söyler.
import base64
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

# Katalog once web konaginda denenir; tutmazsa bolge konaklari
KONAKLAR = [
    WEB,
    "https://atv-ps.primevideo.com",
    "https://atv-ps-eu.primevideo.com",
]

CIHAZLAR = ["AOAGZA014O5RE", "gti-web"]

PAZAR = "A3K6Y4MI8GDYMT"
ZAMAN_ASIMI = 12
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

# Manifest ve lisans adreslerinin yanitta gecebilecegi anahtarlar
MANIFEST_ANAHTARLARI = (
    "manifest", "manifesturl", "mpd", "mpdurl",
    "dashmanifest", "dashmanifesturl", "playbackurl",
    "playbackurls", "manifesturls", "dashmanifesturls", "urlset", "urls",
)
LISANS_ANAHTARLARI = (
    "license", "licenseurl", "licenseurls", "widevinelicenseurl", "drmlicenseurl",
)

# Calisan konak, yol ve cihaz; oturum boyunca hatirlanir
_CALISAN = None
_CIHAZ_KIMLIK = ""


def olay(yazici, tur, **alanlar):
    alanlar["tur"] = tur
    yazici.yaz(json.dumps(alanlar, ensure_ascii=False))


def _cerez_haritasi(argumanlar):
    # Cerez metni anahtar/deger haritasina cevrilir
    sonuc = {}
    for parca in (argumanlar.get("cerez") or "").split(";"):
        parca = parca.strip()
        if "=" not in parca:
            continue
        anahtar, deger = parca.split("=", 1)
        sonuc[anahtar.strip()] = deger.strip()
    return sonuc


def cihaz_kimlik(argumanlar):
    # Sadece gercek device-id kullanilir; yoksa 56 karakter hex uretilir
    global _CIHAZ_KIMLIK
    harita = _cerez_haritasi(argumanlar)
    deger = harita.get("device-id") or harita.get("deviceId") or ""
    if len(deger) >= 40:
        return deger
    if not _CIHAZ_KIMLIK:
        _CIHAZ_KIMLIK = "".join(random.choice("0123456789abcdef") for _ in range(56))
    return _CIHAZ_KIMLIK


def giris_var(argumanlar):
    return "session-token" in (argumanlar.get("cerez") or "")


def basliklar(argumanlar, konak=WEB):
    # Prime istekleri masaustu tarayici gibi gorunmeli
    return {
        "User-Agent": argumanlar.get("ua") or MASAUSTU_UA,
        "Cookie": argumanlar.get("cerez") or "",
        "Accept": "application/json, text/plain, */*",
        "Accept-Language": "tr-TR,tr;q=0.9,en-US;q=0.8,en;q=0.7",
        "Origin": konak,
        "Referer": konak + "/",
        "Sec-Fetch-Dest": "empty",
        "Sec-Fetch-Mode": "cors",
        "Sec-Fetch-Site": "same-origin",
    }


def istek(adres, argumanlar, params=None, post=False):
    konak = "/".join(adres.split("/")[:3])
    bas = basliklar(argumanlar, konak)
    try:
        if post:
            bas["Content-Type"] = "application/x-www-form-urlencoded"
            yanit = requests.post(
                adres, headers=bas, data=params, timeout=ZAMAN_ASIMI, allow_redirects=True
            )
        else:
            yanit = requests.get(
                adres, headers=bas, params=params, timeout=ZAMAN_ASIMI, allow_redirects=True
            )
        return yanit.status_code, yanit.text
    except Exception as hata:
        return 0, str(hata)


def parametreler(cihaz, ek, argumanlar):
    # Calisan istegin ortak parametreleri
    ortak = {
        "deviceTypeID": cihaz,
        "deviceID": cihaz_kimlik(argumanlar),
        "firmware": "1",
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
        kod, govde = istek(konak + yol, argumanlar, parametreler(cihaz, params, argumanlar))
        if kod == 200 and govde:
            return kod, govde

    adaylar = []
    for konak in KONAKLAR:
        for yol in yollar[:2]:
            adaylar.append((konak, yol, CIHAZLAR[0]))
    adaylar.append((WEB, yollar[0], CIHAZLAR[1]))

    denemeler = []
    for konak, yol, cihaz in adaylar[:DENEME_SINIRI]:
        gonder = parametreler(cihaz, params, argumanlar)
        kod, govde = istek(konak + yol, argumanlar, gonder)
        if kod == 400:
            kod, govde = istek(konak + yol, argumanlar, gonder, post=True)
        denemeler.append("%s%s=%s" % (konak.replace("https://", ""), yol, kod))
        if kod == 200 and govde:
            _CALISAN = (konak, yol, cihaz)
            return kod, govde
        if kod in (401, 403):
            return kod, ""

    _CALISAN = None
    return 404, " | ".join(denemeler)


def gomulu_cek(argumanlar, yollar):
    son_kod = 0
    for konak in KONAKLAR:
        for yol in yollar:
            kod, govde = istek(konak + yol, argumanlar)
            son_kod = kod
            if kod == 200 and "titleId" in govde:
                return kod, govde
    return son_kod, ""


def nesne_kes(metin, bas):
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


def _adres(deger):
    # Deger duz metin, nesne ya da liste olabilir; ilk gecerli adres alinir
    if isinstance(deger, str):
        return deger if deger.startswith("http") else ""
    if isinstance(deger, list):
        for oge in deger:
            bulunan = _adres(oge)
            if bulunan:
                return bulunan
        return ""
    if isinstance(deger, dict):
        for anahtar in ("url", "manifestUrl", "licenseUrl", "value", "src"):
            bulunan = _adres(deger.get(anahtar))
            if bulunan:
                return bulunan
        for anahtar in ("urlSet", "urls", "playbackUrls", "licenseUrls", "urlSets"):
            bulunan = _adres(deger.get(anahtar))
            if bulunan:
                return bulunan
    return ""


def _hata_metni(veri):
    # Yanit 200 gelse de icinde hata listesi olabilir; sebep kaybolmasin
    hatalar = veri.get("errors") if isinstance(veri, dict) else None
    if not isinstance(hatalar, list) or not hatalar:
        return ""
    parcalar = []
    for hata in hatalar[:3]:
        if isinstance(hata, dict):
            metin = hata.get("message") or hata.get("code") or ""
            if metin:
                parcalar.append(str(metin))
        elif isinstance(hata, str):
            parcalar.append(hata)
    return " | ".join(parcalar)


def _kaynak_coz(veri):
    # Derinligi bilinmeyen yanitta manifest, lisans, pssh, ses ve altyazi toplanir
    sonuc = {
        "mpd": "", "pssh": "", "lisans": "", "kidler": "",
        "sesler": [], "altyazilar": [],
    }
    yigin = [veri]

    while yigin:
        dugum = yigin.pop()
        if isinstance(dugum, list):
            yigin.extend(dugum)
            continue
        if not isinstance(dugum, dict):
            continue

        for anahtar, deger in dugum.items():
            anahtar = str(anahtar).lower()

            if anahtar in MANIFEST_ANAHTARLARI:
                adres = _adres(deger)
                if adres:
                    if not sonuc["mpd"]:
                        sonuc["mpd"] = adres
                    elif ".mpd" in adres and ".mpd" not in sonuc["mpd"]:
                        sonuc["mpd"] = adres

            elif anahtar in LISANS_ANAHTARLARI:
                adres = _adres(deger)
                if adres and not sonuc["lisans"]:
                    sonuc["lisans"] = adres

            elif "pssh" in anahtar and isinstance(deger, str) and deger and not sonuc["pssh"]:
                sonuc["pssh"] = deger

            elif anahtar in ("audiotracks", "audiotracklist") and isinstance(deger, list):
                for ses in deger:
                    if isinstance(ses, dict):
                        sonuc["sesler"].append({
                            "id": str(ses.get("audioTrackId") or ""),
                            "dil": str(ses.get("languageCode") or ""),
                            "ad": str(ses.get("displayName") or ""),
                        })

            elif anahtar in ("subtitleurls", "subtitletracks") and isinstance(deger, list):
                for alt in deger:
                    if not isinstance(alt, dict):
                        continue
                    adres = ""
                    for ic in (alt.get("timedTextUrls") or []):
                        adres = _adres(ic)
                        if adres:
                            break
                    if not adres:
                        adres = _adres(alt)
                    sonuc["altyazilar"].append({
                        "dil": str(alt.get("languageCode") or ""),
                        "ad": str(alt.get("displayName") or ""),
                        "url": adres,
                    })

            yigin.append(deger)

    return sonuc


def _kaynak(yazici, argumanlar):
    # Oynatma ve indirme icin MPD, lisans adresi, PSSH, KID, ses ve altyazi
    kimlik = argumanlar.get("kimlik") or ""
    if not kimlik:
        olay(yazici, "hata", mesaj="Kimlik boş")
        return
    if not giris_var(argumanlar):
        olay(yazici, "oturum_bitti")
        return

    ses = (argumanlar.get("ses") or "all").strip() or "all"
    tur = (argumanlar.get("tur") or "").strip().lower()
    malzeme = "Episode" if tur in ("episode", "bolum", "bölüm") else "Feature"

    # Calisan istek ornegiyle ayni parametre seti
    temel = {
        "asin": kimlik,
        "consumptionType": "Streaming",
        "resourceUsage": "ImmediateConsumption",
        "deviceStreamingTechnologyOverride": "DASH",
        "deviceProtocolOverride": "Https",
        "deviceDrmOverride": "CENC",
        "deviceBitrateAdaptationsOverride": "CVBR,CBR",
        "videoMaterialType": malzeme,
        "supportedDRMKeyScheme": "DUAL_KEY",
        "subtitleFormat": "TTMLv2",
        "audioTrackId": ses,
        "languageFeature": "MLFv2",
        "desiredResources": "PlaybackUrls,SubtitleUrls,ForcedNarratives,TransitionTimecodes",
    }

    sonuc = None
    denemeler = []

    for cihaz in CIHAZLAR:
        params = parametreler(cihaz, temel, argumanlar)

        kod = 0
        govde = ""
        for konak in KONAKLAR:
            kod, govde = istek(konak + "/cdp/catalog/GetPlaybackResources", argumanlar, params)
            if kod == 400:
                kod, govde = istek(
                    konak + "/cdp/catalog/GetPlaybackResources", argumanlar, params, post=True
                )
            if kod == 200 and govde:
                break
            if kod in (401, 403):
                break

        if kod in (401, 403):
            olay(yazici, "oturum_bitti")
            return
        if kod != 200 or not govde:
            denemeler.append("%s=kod %s" % (cihaz, kod))
            continue

        try:
            veri = json.loads(govde)
        except Exception:
            denemeler.append("%s=okunamadi" % cihaz)
            continue

        cozum = _kaynak_coz(veri)
        if cozum["mpd"]:
            sonuc = cozum
            break

        denemeler.append(
            "%s=%s" % (cihaz, _hata_metni(veri) or ("govde: " + govde[:300]))
        )

    if sonuc is None:
        ayrinti = "; ".join(denemeler) or "yanit bos"
        olay(yazici, "hata", mesaj="MPD adresi yanıtta yok (%s)" % ayrinti)
        return

    # PSSH ve KID yanitta yoksa manifestin icinden okunur
    mpd_metni = ""
    if not sonuc["pssh"] or not sonuc["lisans"] or not sonuc["kidler"]:
        kod2, mpd_metni = istek(sonuc["mpd"], argumanlar)
        if kod2 != 200:
            mpd_metni = ""

    if mpd_metni:
        if not sonuc["pssh"]:
            eslesme = re.search(r"<cenc:pssh[^>]*>([^<]+)</cenc:pssh>", mpd_metni)
            if eslesme:
                sonuc["pssh"] = eslesme.group(1).strip()
        if not sonuc["kidler"]:
            kidler = []
            for eslesme in re.finditer(r'default_KID="([0-9a-fA-F\-]{32,36})"', mpd_metni):
                deger = eslesme.group(1).replace("-", "").lower()
                if deger not in kidler:
                    kidler.append(deger)
            sonuc["kidler"] = ",".join(kidler)

    if not sonuc["lisans"] and "ContentProtection" in mpd_metni:
        olay(yazici, "hata", mesaj="Manifest şifreli ama lisans adresi yanıtta yok")
        return

    olay(yazici, "bitti", veri=sonuc)


def _lisans(yazici, argumanlar):
    # pywidevine ile meydan okuma üretir, lisans sunucusuna gönderir, anahtarları döndürür
    pssh = argumanlar.get("pssh") or ""
    adres = argumanlar.get("lisans") or ""
    cdm_yolu = argumanlar.get("cdm") or ""

    if not pssh or not adres or not cdm_yolu:
        olay(yazici, "hata", mesaj="PSSH, lisans adresi ya da CDM yolu eksik")
        return
    if not giris_var(argumanlar):
        olay(yazici, "oturum_bitti")
        return

    try:
        from pywidevine.cdm import Cdm as WidevineCdm
        from pywidevine.device import Device
        from pywidevine.pssh import PSSH
    except Exception as hata:
        olay(yazici, "hata", mesaj="pywidevine yüklenemedi: %s" % hata)
        return

    try:
        cihaz = Device.load(cdm_yolu)
        cdm = WidevineCdm.from_device(cihaz)
        oturum = cdm.open()
    except Exception as hata:
        olay(yazici, "hata", mesaj="CDM açılamadı: %s" % hata)
        return

    anahtarlar = []
    try:
        meydan = cdm.get_license_challenge(oturum, PSSH(pssh))
        basliklar_lisans = basliklar(argumanlar, WEB)
        basliklar_lisans["Content-Type"] = "application/octet-stream"

        yanit = requests.post(adres, data=meydan, headers=basliklar_lisans, timeout=ZAMAN_ASIMI)
        if yanit.status_code != 200:
            olay(yazici, "hata", mesaj="Lisans isteği reddedildi (kod %s)" % yanit.status_code)
            return

        cdm.parse_license(oturum, base64.b64encode(yanit.content).decode())
        for anahtar in cdm.get_keys(oturum):
            if anahtar.type == "SIGNING":
                continue
            anahtarlar.append({
                "kid": anahtar.kid.hex,
                "anahtar": anahtar.key.hex(),
                "tur": anahtar.type,
            })
    except Exception as hata:
        olay(yazici, "hata", mesaj="Lisans çözülemedi: %s" % hata)
        return
    finally:
        try:
            cdm.close(oturum)
        except Exception:
            pass

    if not anahtarlar:
        olay(yazici, "hata", mesaj="Lisans anahtar döndürmedi")
        return

    olay(yazici, "bitti", veri={
        "anahtarlar": anahtarlar,
        "kidler": [anahtar["kid"] for anahtar in anahtarlar],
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
    elif gorev == "kaynak":
        _kaynak(yazici, argumanlar)
    elif gorev == "lisans":
        _lisans(yazici, argumanlar)
    else:
        olay(yazici, "hata", mesaj="Bilinmeyen görev: " + gorev)


def run(yazici, bayrak, argumanlar_json):
    """Kotlin tarafından çağrılan giriş noktası."""
    try:
        _calistir(yazici, bayrak, argumanlar_json)
    except Exception as hata:
        olay(yazici, "hata", mesaj="Beklenmeyen hata: %s" % hata)
