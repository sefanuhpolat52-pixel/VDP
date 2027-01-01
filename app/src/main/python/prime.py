# Prime Video katalog ve oynatma hattı
# Oynatma Amazon'un PRS ucuyla yapılır: envelope -> PlaybackResources -> lisans
# PSSH manifestte yoksa init segmentinin içinden okunur, o da yoksa KID'den kurulur
import base64
import hashlib
import html as html_mod
import json
import random
import re
import time
import uuid
from urllib.parse import quote

import requests

MASAUSTU_UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/138.0.0.0 Safari/537.36"
)

WEB = "https://www.primevideo.com"
ATV = ["https://atv-ps-eu.primevideo.com", "https://atv-ps.primevideo.com"]
TEST_LISANS = "https://proxy.uat.widevine.com/proxy?provider=widevine_test"

PAZAR = "A3K6Y4MI8GDYMT"
UX = "tr_TR"
CIHAZ_TURU = "AOAGZA014O5RE"
ZAMAN_ASIMI = 15

ZARF_TTL = 300
_zarf_bellek = {}
_cihaz_bellek = ""
_calisan_atv = ""
_musteri_bellek = ""

WIDEVINE_SISTEM = bytes.fromhex("edef8ba979d64acea3c827dcd51d21ed")

AMAZON_SERTIFIKA = (
    "CAUSwgUKvAIIAxIQCuQRtZRasVgFt7DIvVtVHBi17OSpBSKOAjCCAQoCggEBAKU2UrYVOSDlcXajWhpEgGhqGraJtFdUPgu6plJGy9ViaRn5mhyXON5PXm"
    "w1krQdi0SLxf00FfIgnYFLpDfvNeItGn9rcx0RNPwP39PW7aW0Fbqi6VCaKWlR24kRpd7NQ4woyMXr7xlBWPwPNxK4xmR/6UuvKyYWEkroyeIjWHAqgCjC"
    "mpfIpVcPsyrnMuPFGl82MMVnAhTweTKnEPOqJpxQ1bdQvVNCvkba5gjOTbEnJ7aXegwhmCdRQzXjTeEV2dO8oo5YfxW6pRBovzF6wYBMQYpSCJIA24ptAP"
    "/2TkneyJuqm4hJNFvtF8fsBgTQQ4TIhnX4bZ9imuhivYLa6HsCAwEAAToPYW1hem9uLmNvbS1wcm9kEoADETQD6R0H/h9fyg0Hw7mj0M7T4s0bcBf4fMhA"
    "Rpwk2X4HpvB49bJ5Yvc4t41mAnXGe/wiXbzsddKMiMffkSE1QWK1CFPBgziU23y1PjQToGiIv/sJIFRKRJ4qMBxIl95xlvSEzKdt68n7wqGa442+uAgk7C"
    "XU3uTfVofYY76CrPBnEKQfad/CVqTh48geNTb4qRH1TX30NzCsB9NWlcdvg10pCnWSm8cSHu1d9yH+2yQgsGe52QoHHCqHNzG/wAxMYWTevXQW7EPTBeFy"
    "SPY0xUN+2F2FhCf5/A7uFUHywd0zNTswh0QJc93LBTh46clRLO+d4RKBiBSj3rah6Y5iXMw9N9o58tCRc9gFHrjfMNubopWHjDOO3ATUgqXrTp+fKVCmsG"
    "uGl1ComHxXV9i1AqHwzzY2JY2vFqo73jR3IElr6oChPIwcNokmNc0D4TXtjE0BoYkbWKJfHvJJihzMOvDicWUsemVHvua9/FBtpbHgpbgwijFPjtQF9Ldb"
    "8Swf"
)

YENI_KIMLIK = {
    "company_name": "Google",
    "model_name": "Chrome",
    "product_name": "Chrome",
    "architecture": "x86_64",
    "build_info": "Chrome 138.0.0.0",
    "widevine_cdm_version": "19.0.0",
    "oem_crypto_build_information": "15.0.0",
}


def olay(yazici, tur, **alanlar):
    alanlar["tur"] = tur
    yazici.yaz(json.dumps(alanlar, ensure_ascii=False))


def _harita(argumanlar):
    sonuc = {}
    for parca in (argumanlar.get("cerez") or "").split(";"):
        parca = parca.strip()
        if "=" not in parca:
            continue
        anahtar, deger = parca.split("=", 1)
        sonuc[anahtar.strip()] = deger.strip()
    return sonuc


def cihaz_kimlik(argumanlar, uuid_kip=False):
    global _cihaz_bellek
    verilen = (argumanlar.get("cihaz") or "").strip()
    harita = _harita(argumanlar)
    taban = verilen or harita.get("device-id") or harita.get("deviceId") or ""
    if not taban:
        if not _cihaz_bellek:
            ua = argumanlar.get("ua") or MASAUSTU_UA
            _cihaz_bellek = hashlib.sha224(("CustomerID" + ua).encode()).hexdigest()
        taban = _cihaz_bellek
    if uuid_kip:
        return str(uuid.uuid5(uuid.NAMESPACE_URL, taban))
    return taban


def giris_var(argumanlar):
    return "session-token" in (argumanlar.get("cerez") or "")


def basliklar(argumanlar, json_istegi=True):
    harita = _harita(argumanlar)
    sonuc = {
        "User-Agent": argumanlar.get("ua") or MASAUSTU_UA,
        "Cookie": argumanlar.get("cerez") or "",
        "Accept-Language": "tr-TR,tr;q=0.9,en-US;q=0.8,en;q=0.7",
        "Origin": WEB,
        "Referer": WEB + "/",
    }
    if json_istegi:
        sonuc["Accept"] = "application/json, text/plain, */*"
    else:
        sonuc["Accept"] = (
            "text/html,application/xhtml+xml,application/xml;q=0.9,"
            "image/avif,image/webp,*/*;q=0.8"
        )
    if harita.get("session-id"):
        sonuc["x-amzn-sessionid"] = harita["session-id"]
    if harita.get("device-id"):
        sonuc["x-amzn-device-id"] = harita["device-id"]
    return sonuc


def istek(adres, argumanlar, params=None, veri=None, ek_baslik=None, ham=False):
    bas = basliklar(argumanlar, json_istegi=ham is False)
    if ek_baslik:
        bas.update(ek_baslik)
    try:
        if veri is not None:
            yanit = requests.post(
                adres, headers=bas, params=params, data=veri,
                timeout=ZAMAN_ASIMI, allow_redirects=True
            )
        else:
            yanit = requests.get(
                adres, headers=bas, params=params,
                timeout=ZAMAN_ASIMI, allow_redirects=True
            )
        return yanit.status_code, yanit.text
    except Exception as hata:
        return 0, str(hata)


def ikili(adres, argumanlar, ust_sinir=131072):
    bas = basliklar(argumanlar, json_istegi=False)
    bas["Accept"] = "*/*"
    bas["Range"] = "bytes=0-%d" % (ust_sinir - 1)
    try:
        yanit = requests.get(adres, headers=bas, timeout=ZAMAN_ASIMI)
        return yanit.status_code, yanit.content
    except Exception:
        return 0, b""


# ---- hidrasyon JSON'u ----

def _hydration(govde):
    sonuc = []
    for eslesme in re.finditer(
        r'<script[^>]*type="application/json"[^>]*>(.*?)</script>', govde, re.S
    ):
        parca = html_mod.unescape(eslesme.group(1).strip())
        try:
            veri = json.loads(parca)
        except Exception:
            continue
        if isinstance(veri, dict):
            sonuc.append(veri)
    return sonuc


def _yuru(dugum, toplayici, derinlik=0):
    if derinlik > 24:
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
    ad = dugum.get("title") or dugum.get("displayTitle") or dugum.get("name") or ""
    if not kimlik or not ad:
        return None
    return {
        "kimlik": str(kimlik),
        "ad": str(ad),
        "kapak": _kapak(dugum),
        "yil": str(dugum.get("releaseYear") or dugum.get("year") or ""),
        "tur": str(dugum.get("titleType") or dugum.get("contentType") or ""),
    }


def _raflar(kaynaklar):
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

    for kaynak in kaynaklar:
        _yuru(kaynak, topla)
    return raflar[:15]


def _ogeler(kaynaklar):
    liste = []
    kimlikler = set()

    def topla(dugum):
        oge = _oge(dugum)
        if oge and oge["kimlik"] not in kimlikler:
            kimlikler.add(oge["kimlik"])
            liste.append(oge)

    for kaynak in kaynaklar:
        _yuru(kaynak, topla)
    return liste


def _nesne_kes(metin, bas):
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


def _gomulu_nesneler(govde):
    metin = govde.replace('\\"', '"').replace("\\/", "/")
    sonuc = []
    for eslesme in re.finditer(r'\{"titleId"', metin):
        parca = _nesne_kes(metin, eslesme.start())
        if not parca:
            continue
        try:
            veri = json.loads(parca)
        except Exception:
            continue
        if isinstance(veri, dict):
            sonuc.append(veri)
        if len(sonuc) >= 300:
            break
    return sonuc


def _sayfa(adres, argumanlar):
    return istek(adres, argumanlar, ham=True)


# ---- envelope ----

def _zarf_bul(kaynaklar, asin):
    adaylar = []

    def topla(dugum):
        meta = dugum.get("playbackExperienceMetadata")
        zarf = ""
        if isinstance(meta, dict) and isinstance(meta.get("playbackEnvelope"), str):
            zarf = meta["playbackEnvelope"]
        elif isinstance(dugum.get("playbackEnvelope"), str):
            zarf = dugum["playbackEnvelope"]
        if not zarf:
            return
        tid = (
            dugum.get("playbackID") or dugum.get("titleId")
            or dugum.get("titleID") or dugum.get("legacyOfferASIN") or ""
        )
        if not tid:
            return
        if dugum.get("isTrailer") or str(dugum.get("videoMaterialType") or "").lower() == "trailer":
            puan = 5
        elif str(tid) == asin:
            puan = 0
        else:
            puan = 2
        adaylar.append((puan, zarf, str(tid)))

    for kaynak in kaynaklar:
        _yuru(kaynak, topla)

    if not adaylar:
        return "", ""
    adaylar.sort(key=lambda x: x[0])
    return adaylar[0][1], adaylar[0][2]


def _zarf(argumanlar, asin):
    global _zarf_bellek
    kayit = _zarf_bellek.get(asin)
    if kayit and kayit[0] > 0:
        return kayit[1], kayit[2]

    kod, govde = istek(
        WEB + "/api/enrichItemMetadata",
        argumanlar,
        params={
            "metadataToEnrich": json.dumps({"playback": True, "trailer": True}, separators=(",", ":")),
            "titleIDsToEnrich": json.dumps([asin], separators=(",", ":")),
        },
        ek_baslik={"X-Requested-With": "XMLHttpRequest"},
    )
    if kod == 200 and govde:
        try:
            zarf, tid = _zarf_bul([json.loads(govde)], asin)
        except Exception:
            zarf, tid = "", ""
        if zarf:
            _zarf_bellek[asin] = (ZARF_TTL, zarf, tid)
            return zarf, tid

    for yol in ("/detail/", "/gp/video/detail/"):
        kod, govde = _sayfa(WEB + yol + quote(asin), argumanlar)
        if kod == 200 and govde:
            zarf, tid = _zarf_bul(_hydration(govde), asin)
            if zarf:
                _zarf_bellek[asin] = (ZARF_TTL, zarf, tid)
                return zarf, tid

    return "", ""


# ---- müşteri kimliği ----

def _musteri_bul(veri):
    yigin = [veri]
    while yigin:
        dugum = yigin.pop()
        if isinstance(dugum, dict):
            for anahtar, deger in dugum.items():
                if anahtar in ("grantedByCustomerId", "customerId", "customerID"):
                    if isinstance(deger, str) and deger:
                        return deger
                if isinstance(deger, (dict, list)):
                    yigin.append(deger)
        elif isinstance(dugum, list):
            yigin.extend(dugum)
    return ""


def _musteri_getir(argumanlar, kimlik):
    global _musteri_bellek
    if _musteri_bellek:
        return _musteri_bellek

    desenler = (
        r'"customerId"\s*:\s*"([A-Z0-9]{8,24})"',
        r'"customerID"\s*:\s*"([A-Z0-9]{8,24})"',
        r'customerId=([A-Z0-9]{8,24})',
        r'"grantedByCustomerId"\s*:\s*"([A-Z0-9]{8,24})"',
    )

    adaylar = []
    if kimlik:
        adaylar.append(WEB + "/detail/" + quote(kimlik))
    adaylar.append(WEB + "/")
    adaylar.append(WEB + "/gp/deal/ajax/getNotifierResources.html")

    for adres in adaylar:
        kod, govde = istek(adres, argumanlar, ham=True)
        if kod != 200 or not govde:
            continue
        for desen in desenler:
            eslesme = re.search(desen, govde)
            if eslesme:
                _musteri_bellek = eslesme.group(1)
                return _musteri_bellek
        try:
            deger = _musteri_bul(json.loads(govde))
        except Exception:
            deger = ""
        if deger:
            _musteri_bellek = deger
            return _musteri_bellek
    return ""


# ---- görevler ----

def _dogrula(yazici, argumanlar):
    if not giris_var(argumanlar):
        olay(yazici, "oturum_bitti")
        return
    kod, govde = istek(WEB + "/gp/video/storefront", argumanlar)
    if kod in (401, 403) or "/ap/signin" in govde:
        olay(yazici, "oturum_bitti")
        return
    if kod != 200:
        olay(yazici, "hata", mesaj="Oturum doğrulanamadı (kod %s)" % kod)
        return
    olay(yazici, "bitti", veri={"gecerli": True})


def _ana_raflar(yazici, bayrak, argumanlar):
    if not giris_var(argumanlar):
        olay(yazici, "oturum_bitti")
        return

    kaynaklar = []
    for adres in (WEB + "/", WEB + "/gp/video/storefront"):
        kod, govde = _sayfa(adres, argumanlar)
        if bayrak.durduruldu():
            olay(yazici, "iptal")
            return
        if kod in (401, 403):
            olay(yazici, "oturum_bitti")
            return
        if kod == 200 and govde:
            kaynaklar.extend(_hydration(govde))
            if not _raflar(kaynaklar):
                kaynaklar.extend(_gomulu_nesneler(govde))
        if _raflar(kaynaklar):
            break

    raflar = _raflar(kaynaklar)
    if not raflar:
        olay(yazici, "hata", mesaj="Ana sayfa rafları okunamadı")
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

    kodlu = quote(terim)
    kaynaklar = []
    for adres in (
        WEB + "/search?phrase=" + kodlu,
        WEB + "/gp/video/search?phrase=" + kodlu,
    ):
        kod, govde = _sayfa(adres, argumanlar)
        if kod in (401, 403):
            olay(yazici, "oturum_bitti")
            return
        if kod == 200 and govde:
            kaynaklar.extend(_hydration(govde))
            if not _ogeler(kaynaklar):
                kaynaklar.extend(_gomulu_nesneler(govde))
        if _ogeler(kaynaklar):
            break

    ogeler = _ogeler(kaynaklar)
    if not ogeler:
        olay(yazici, "hata", mesaj="Sonuç bulunamadı")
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

    kaynaklar = []
    kod = 0
    for yol in ("/detail/", "/gp/video/detail/"):
        kod, govde = _sayfa(WEB + yol + quote(kimlik), argumanlar)
        if kod in (401, 403):
            olay(yazici, "oturum_bitti")
            return
        if kod == 200 and govde:
            kaynaklar.extend(_hydration(govde))
            if not _ogeler(kaynaklar):
                kaynaklar.extend(_gomulu_nesneler(govde))
        if _ogeler(kaynaklar):
            break

    if not kaynaklar:
        olay(yazici, "hata", mesaj="Detay sayfası okunamadı (kod %s)" % kod)
        return

    baslik = None
    ozet = ""
    sezonlar = {}
    bolumler = []

    def topla(dugum):
        nonlocal baslik, ozet
        tid = dugum.get("titleId") or dugum.get("asin")
        if tid and str(tid) == kimlik:
            if baslik is None:
                oge = _oge(dugum)
                if oge:
                    baslik = oge
            if not ozet:
                for anahtar in ("synopsis", "description", "plotSummary", "longSynopsis"):
                    deger = dugum.get(anahtar)
                    if isinstance(deger, str) and deger:
                        ozet = deger
                        break
        numara = dugum.get("seasonNumber")
        if numara is not None and not dugum.get("episodeNumber"):
            sid = dugum.get("titleId") or dugum.get("seasonId")
            if sid and int(numara) not in sezonlar:
                sezonlar[int(numara)] = {
                    "no": int(numara),
                    "kimlik": str(sid),
                    "ad": str(dugum.get("title") or ("Sezon %s" % numara)),
                }
        if dugum.get("episodeNumber") is not None and tid:
            bolumler.append({
                "kimlik": str(tid),
                "sezon": int(dugum.get("seasonNumber") or 1),
                "no": int(dugum.get("episodeNumber") or 0),
                "ad": str(dugum.get("title") or ("Bölüm %s" % dugum.get("episodeNumber"))),
                "sure": str(dugum.get("duration") or ""),
            })

    for kaynak in kaynaklar:
        _yuru(kaynak, topla)

    if baslik is None:
        for oge in _ogeler(kaynaklar):
            if oge["kimlik"] == kimlik:
                baslik = oge
                break
    if baslik is None:
        baslik = {
            "kimlik": kimlik,
            "ad": argumanlar.get("ad") or kimlik,
            "kapak": "",
            "yil": "",
            "tur": "",
        }

    if not ozet:
        def ozet_bul(dugum):
            nonlocal ozet
            if ozet:
                return
            for anahtar in ("synopsis", "longSynopsis", "plotSummary"):
                deger = dugum.get(anahtar)
                if isinstance(deger, str) and len(deger) > 20:
                    ozet = deger
                    return

        for kaynak in kaynaklar:
            _yuru(kaynak, ozet_bul)
            if ozet:
                break

    tekil = {}
    for bolum in bolumler:
        tekil[(bolum["sezon"], bolum["no"])] = bolum
    bolumler = sorted(tekil.values(), key=lambda b: (b["sezon"], b["no"]))

    for bolum in bolumler:
        sezonlar.setdefault(
            bolum["sezon"],
            {"no": bolum["sezon"], "kimlik": "", "ad": "Sezon %d" % bolum["sezon"]},
        )

    olay(yazici, "bitti", veri={
        "baslik": baslik,
        "ozet": ozet,
        "sezonlar": [sezonlar[k] for k in sorted(sezonlar)],
        "bolumler": bolumler,
    })


# ---- oynatma kaynağı ----

def _prs_govde(zarf, tid, hd):
    if hd:
        cozunurluk = "1080p"
        hdcp = "1.4"
        genislik, yukseklik = 1920, 1080
        ozel = {}
    else:
        cozunurluk = "576p"
        hdcp = "1.4"
        genislik, yukseklik = 1920, 1080
        ozel = {"capVideoDefinition": "SD"}

    dash = {
        "bitrateAdaptations": ["CBR", "CVBR"],
        "codecs": ["H264"],
        "drmKeyScheme": "DualKey",
        "drmType": "Widevine",
        "dynamicRangeFormats": ["None"],
        "edgeDeliveryAuthorizationSchemes": ["Transparent"],
        "fragmentRepresentations": ["ByteOffsetRange", "SeparateFile"],
        "frameRates": ["Standard", "High"],
        "segmentInfoType": "Base",
        "timedTextRepresentations": ["NotInManifestNorStream", "SeparateStreamInManifest"],
        "trickplayRepresentations": ["NotInManifestNorStream"],
        "variableAspectRatio": "supported",
    }

    return {
        "globalParameters": {
            "deviceCapabilityFamily": "WebPlayer",
            "playbackEnvelope": zarf,
            "capabilityDiscriminators": {
                "operatingSystem": {"name": "Windows", "version": "10.0"},
                "hfrControlMode": "Legacy",
                "displayResolution": {"height": yukseklik, "width": genislik},
                "middleware": {"name": "Chrome", "version": "138.0.0.0"},
                "nativeApplication": {"name": "Chrome", "version": "138.0.0.0"},
            },
        },
        "playbackDataRequest": {},
        "timedTextUrlsRequest": {"supportedTimedTextFormats": ["TTMLv2", "DFXP"]},
        "transitionTimecodesRequest": {},
        "vodPlaylistedPlaybackUrlsRequest": {
            "device": {
                "hdcpLevel": hdcp,
                "maxVideoResolution": cozunurluk,
                "supportedStreamingTechnologies": ["DASH"],
                "streamingTechnologies": {"DASH": dash},
                "displayWidth": genislik,
                "displayHeight": yukseklik,
            },
            "playbackCustomizations": ozel,
            "playbackSettingsRequest": {
                "firmware": "UNKNOWN",
                "playerType": "xp",
                "responseFormatVersion": "1.0.0",
                "titleId": tid,
            },
        },
    }


def _prs(argumanlar, zarf, tid, hd):
    global _calisan_atv
    govde = json.dumps(_prs_govde(zarf, tid, hd), separators=(",", ":"))
    params = {
        "deviceID": cihaz_kimlik(argumanlar),
        "deviceTypeID": CIHAZ_TURU,
        "gascEnabled": "true",
        "marketplaceID": PAZAR,
        "uxLocale": UX,
        "firmware": "1",
        "titleId": tid,
    }

    konaklar = ([_calisan_atv] if _calisan_atv else []) + ATV
    son = "yanıt yok"
    for konak in konaklar:
        kod, metin = istek(
            konak + "/playback/prs/GetVodPlaybackResources",
            argumanlar,
            params=params,
            veri=govde,
            ek_baslik={"Content-Type": "text/plain", "Accept": "*/*"},
        )
        if kod == 200 and metin:
            _calisan_atv = konak
            try:
                return json.loads(metin)
            except Exception:
                son = "yanıt okunamadı"
                continue
        son = "kod %s" % kod
        if kod in (401, 403):
            break
    raise RuntimeError("Oynatma kaynağı alınamadı (%s)" % son)


def _kaynak_coz(veri, argumanlar, tid, hd=False):
    mpd = ""
    adaylar = []

    def topla(dugum):
        nonlocal mpd
        for anahtar, deger in dugum.items():
            kucuk = str(anahtar).lower()
            if "url" in kucuk and isinstance(deger, str) and deger.startswith("http"):
                if ".mpd" in deger and not mpd:
                    mpd = deger
                elif ".mpd" in deger:
                    adaylar.append(deger)
            elif isinstance(deger, (dict, list)):
                yigin.append(deger)

    yigin = [veri]
    while yigin:
        dugum = yigin.pop()
        if isinstance(dugum, dict):
            topla(dugum)
        elif isinstance(dugum, list):
            yigin.extend(dugum)

    if not mpd and adaylar:
        mpd = adaylar[0]
    if not mpd:
        raise RuntimeError("Yanıtta MPD adresi yok")

    altyazilar = []
    sesler = []

    def gez(dugum):
        if isinstance(dugum, list):
            for oge in dugum:
                gez(oge)
            return
        if not isinstance(dugum, dict):
            return
        if "timedTextUrls" in dugum and isinstance(dugum["timedTextUrls"], list):
            adres = ""
            for ic in dugum["timedTextUrls"]:
                if isinstance(ic, dict) and isinstance(ic.get("url"), str):
                    adres = ic["url"]
                    break
                if isinstance(ic, str) and ic.startswith("http"):
                    adres = ic
                    break
            if adres:
                altyazilar.append({
                    "dil": str(dugum.get("languageCode") or ""),
                    "ad": str(dugum.get("displayName") or ""),
                    "url": adres,
                })
        if "audioTrackId" in dugum:
            kim = str(dugum.get("audioTrackId") or "")
            if kim and kim != "all" and all(s["id"] != kim for s in sesler):
                sesler.append({
                    "id": kim,
                    "dil": str(dugum.get("languageCode") or ""),
                    "ad": str(dugum.get("displayName") or ""),
                })
        for deger in dugum.values():
            if isinstance(deger, (dict, list)):
                gez(deger)

    gez(veri)

    return {
        "mpd": mpd,
        "lisans": "",
        "pssh": "",
        "sesler": sesler,
        "altyazilar": altyazilar,
        "musteri": _musteri_bul(veri),
        "baslik": tid,
        "hd": hd,
    }


# ---- PSSH ----

def _pssh_kutu_ara(veri):
    konum = veri.find(b"pssh")
    while konum != -1:
        bas = konum - 4
        if bas >= 0:
            boy = int.from_bytes(veri[bas:konum], "big")
            if 8 <= boy <= len(veri) - bas:
                return veri[bas:bas + boy]
        konum = veri.find(b"pssh", konum + 1)
    return b""


def _init_adresi(metin, taban):
    eslesme = re.search(r'initialization="([^"]+)"', metin)
    if not eslesme:
        return ""
    sablon = html_mod.unescape(eslesme.group(1))
    if "$" not in sablon:
        return sablon if sablon.startswith("http") else taban + sablon

    kim = re.search(r'<Representation[^>]*id="([^"]+)"', metin)
    bant = re.search(r'<Representation[^>]*bandwidth="(\d+)"', metin)
    adres = sablon.replace("$RepresentationID$", kim.group(1) if kim else "1")
    adres = adres.replace("$Bandwidth$", bant.group(1) if bant else "0")
    return adres if adres.startswith("http") else taban + adres


def _pssh_kur(kid_hex, icerik):
    kid = bytes.fromhex(kid_hex)
    ic = hashlib.sha1((icerik or kid_hex).encode()).digest()[:16]
    veri = b"\x08\x01" + b"\x12\x10" + kid + b"\x1a\x06amazon" + b"\x22\x10" + ic
    boy = 4 + 4 + 16 + 4 + len(veri)
    kutu = (
        boy.to_bytes(4, "big") + b"pssh" + b"\x00\x00\x00\x00"
        + WIDEVINE_SISTEM + len(veri).to_bytes(4, "big") + veri
    )
    return base64.b64encode(kutu).decode()


def _pssh_anahtar_sayisi(pssh_degeri):
    try:
        from pywidevine.license_protocol_pb2 import WidevinePsshData
        ham = base64.b64decode(pssh_degeri)
        if len(ham) < 32:
            return 0
        veri = ham[32:]
        if not veri:
            return 0
        pssh_veri = WidevinePsshData()
        pssh_veri.ParseFromString(veri)
        return len(pssh_veri.key_id)
    except Exception:
        return 0


def _pssh_bul(metin, mpd, argumanlar, kidler, tid):
    eslesme = re.search(r"<cenc:pssh[^>]*>([^<]+)</cenc:pssh>", metin)
    if eslesme:
        return eslesme.group(1).strip(), "manifest"

    taban = mpd.rsplit("/", 1)[0] + "/"
    init = _init_adresi(metin, taban)
    if init:
        kod, ikili_veri = ikili(init, argumanlar)
        if kod in (200, 206) and ikili_veri:
            kutu = _pssh_kutu_ara(ikili_veri)
            if kutu:
                return base64.b64encode(kutu).decode(), "init"

    if kidler:
        return _pssh_kur(kidler[0], tid), "kuruldu"

    return "", "yok"


def kaynak_coz(argumanlar, kimlik, tur="", hd=False):
    zarf, tid = _zarf(argumanlar, kimlik)
    if not zarf:
        raise RuntimeError("Oynatma zarfı bulunamadı (kimlik: %s)" % kimlik)

    denemeler = []
    for hd_dene in ([True, False] if hd else [False]):
        try:
            veri = _prs(argumanlar, zarf, tid, hd_dene)
            sonuc = _kaynak_coz(veri, argumanlar, tid, hd_dene)
        except Exception as hata:
            denemeler.append("%s: %s" % ("HD" if hd_dene else "SD", hata))
            continue

        kod, metin = istek(sonuc["mpd"], argumanlar, ham=True)
        if kod != 200:
            denemeler.append("MPD indirilemedi (kod %s)" % kod)
            continue

        kidler = []
        for eslesme in re.finditer(r'default_KID="([0-9a-fA-F\-]{32,36})"', metin):
            deger = eslesme.group(1).replace("-", "").lower()
            if deger not in kidler:
                kidler.append(deger)

        sonuc["pssh"], sonuc["pssh_kaynak"] = _pssh_bul(metin, sonuc["mpd"], argumanlar, kidler, tid)
        sonuc["kidler"] = ",".join(kidler)
        sonuc["zarf"] = zarf
        sonuc["tur"] = tur

        if not sonuc["musteri"]:
            sonuc["musteri"] = _musteri_getir(argumanlar, kimlik)
        sonuc["lisans"] = _lisans_adresleri(
            argumanlar, tid, sonuc["musteri"], hd_dene
        )[0][1]

        if not sonuc["pssh"]:
            denemeler.append("PSSH bulunamadı")
            continue
        return sonuc

    raise RuntimeError("; ".join(denemeler) or "Kaynak çözülemedi")


def _kaynak(yazici, argumanlar):
    kimlik = argumanlar.get("kimlik") or ""
    if not kimlik:
        olay(yazici, "hata", mesaj="Kimlik boş")
        return
    if not giris_var(argumanlar):
        olay(yazici, "oturum_bitti")
        return

    hd = (argumanlar.get("hd") or "0") == "1"
    try:
        veri = kaynak_coz(argumanlar, kimlik, argumanlar.get("tur") or "", hd)
    except RuntimeError as hata:
        olay(yazici, "hata", mesaj=str(hata))
        return

    olay(yazici, "bitti", veri=veri)


# ---- CDM ----

def _cihaz_yukle(yol, kip="chrome"):
    from pywidevine.device import Device

    cihaz = Device.load(yol)
    gunluk = {"tur": str(getattr(cihaz, "type", "") or "")}
    if kip == "ham":
        return cihaz, gunluk

    try:
        from pywidevine.license_protocol_pb2 import ClientIdentification

        kimlik = ClientIdentification()
        kimlik.ParseFromString(cihaz.client_id)
        gunluk["client_id"] = len(cihaz.client_id)
        gunluk["sertifika"] = len(bytes(kimlik.token.certificate or b""))
        for kayit in kimlik.client_info:
            gunluk[kayit.name] = kayit.value

        degisti = False
        if str(getattr(cihaz, "type", "")) != "CHROME":
            try:
                kimlik.type = Device.Types.CHROME.value
                cihaz.type = Device.Types.CHROME
                degisti = True
            except Exception:
                pass

        for ad, deger in YENI_KIMLIK.items():
            mevcut = next((k for k in kimlik.client_info if k.name == ad), None)
            if mevcut is None:
                yeni = kimlik.client_info.add()
                yeni.name = ad
                yeni.value = deger
                degisti = True
            elif mevcut.value != deger:
                mevcut.value = deger
                degisti = True

        if kip == "chrome":
            if bytes(kimlik.vmp_data or b""):
                kimlik.vmp_data = b""
                degisti = True
            try:
                cihaz.vmp = None
            except Exception:
                pass

        if degisti:
            cihaz.client_id = kimlik.SerializeToString()
            gunluk["yamalandi"] = True
    except Exception as hata:
        gunluk["yama_hatasi"] = str(hata)
    return cihaz, gunluk


def _anahtar_nesnesi(deger, derinlik=0):
    if deger is None or derinlik > 2:
        return None
    if isinstance(deger, (bytes, str)):
        try:
            from cryptography.hazmat.primitives import serialization
            ham = deger.encode() if isinstance(deger, str) else deger
            try:
                return serialization.load_pem_private_key(ham, None)
            except Exception:
                return serialization.load_der_private_key(ham, None)
        except Exception:
            return None
    if hasattr(deger, "public_key"):
        return deger
    try:
        alanlar = list(vars(deger).values())
    except Exception:
        alanlar = []
    for alt in alanlar:
        bulunan = _anahtar_nesnesi(alt, derinlik + 1)
        if bulunan is not None:
            return bulunan
    return None


def _anahtar_uyumu(cihaz):
    try:
        adaylar = [getattr(cihaz, "private_key", None)]
        try:
            adaylar.extend(list(vars(cihaz).values()))
        except Exception:
            pass
        for aday in adaylar:
            anahtar = _anahtar_nesnesi(aday)
            if anahtar is None:
                continue
            n = anahtar.public_key().public_numbers().n
            ham = n.to_bytes((n.bit_length() + 7) // 8, "big")
            return ham in bytes(cihaz.client_id)
        return None
    except Exception:
        return None


def _sertifika_ayarla(cdm, oturum):
    for ad in ("get_service_certificate", "set_service_certificate"):
        islev = getattr(cdm, ad, None)
        if islev is None:
            continue
        try:
            islev(oturum, base64.b64decode(AMAZON_SERTIFIKA))
            return True
        except Exception:
            continue
    return False


def _meydan(cdm, oturum, pssh_degeri, PSSH, gizli=True):
    # Sertifika yolu patlarsa sessizce düz meydana düşer
    if gizli and _sertifika_ayarla(cdm, oturum):
        try:
            return cdm.get_license_challenge(oturum, PSSH(pssh_degeri), privacy_mode=True)
        except Exception:
            pass
    try:
        return cdm.get_license_challenge(oturum, PSSH(pssh_degeri), privacy_mode=False)
    except TypeError:
        return cdm.get_license_challenge(oturum, PSSH(pssh_degeri))


def _meydan_gecerli(meydan):
    try:
        from pywidevine.license_protocol_pb2 import SignedMessage
        SignedMessage.FromString(meydan)
        return True
    except Exception:
        return False


# ---- sertifika sağlığı ----

def _cdm_saglik(yazici, argumanlar):
    cdm_yolu = argumanlar.get("cdm") or ""
    if not cdm_yolu:
        olay(yazici, "hata", mesaj="CDM yolu yok")
        return

    try:
        from pywidevine.cdm import Cdm as WidevineCdm
        from pywidevine.pssh import PSSH
    except Exception as hata:
        olay(yazici, "hata", mesaj="pywidevine yüklenemedi: %s" % hata)
        return

    try:
        cihaz, gunluk = _cihaz_yukle(cdm_yolu, "chrome")
    except Exception as hata:
        olay(yazici, "hata", mesaj="CDM yüklenemedi: %s" % hata)
        return

    uyum = _anahtar_uyumu(cihaz)
    duzey = str(getattr(cihaz, "security_level", "") or "bilinmiyor")
    vmp = bool(getattr(cihaz, "vmp", None))

    kid = "".join(random.choice("0123456789abcdef") for _ in range(32))
    pssh = _pssh_kur(kid, "vdp-saglik")
    anahtar_sayisi = _pssh_anahtar_sayisi(pssh)

    duz = None
    gizli = None
    try:
        cdm = WidevineCdm.from_device(cihaz)
        oturum = cdm.open()
        try:
            duz = cdm.get_license_challenge(oturum, PSSH(pssh), privacy_mode=False)
        except TypeError:
            duz = cdm.get_license_challenge(oturum, PSSH(pssh))
        except Exception as hata:
            duz = None
            gunluk["duz_hatasi"] = str(hata)
        try:
            if _sertifika_ayarla(cdm, oturum):
                gizli = cdm.get_license_challenge(oturum, PSSH(pssh), privacy_mode=True)
        except Exception as hata:
            gunluk["gizli_hatasi"] = str(hata)
        try:
            cdm.close(oturum)
        except Exception:
            pass
    except Exception as hata:
        olay(yazici, "hata", mesaj="Meydan üretilemedi: %s" % hata)
        return

    sonuc = {
        "uyum": uyum,
        "duzey": duzey,
        "vmp": vmp,
        "kimlik": gunluk,
        "anahtar": anahtar_sayisi,
        "pssh": pssh,
        "duz": bool(duz) and _meydan_gecerli(duz),
        "gizli": bool(gizli) and _meydan_gecerli(gizli),
        "kod": 0,
        "boyut": 0,
        "metin": "",
    }

    if anahtar_sayisi < 1:
        sonuc["yorum"] = "PSSH'te key_id yok"
    elif not sonuc["duz"]:
        sonuc["yorum"] = "Meydan üretilemedi"
    elif uyum is False:
        sonuc["yorum"] = "Anahtar çifti uyumsuz, blob bozuk"
    else:
        sonuc["yorum"] = ""

    if sonuc["duz"] and not sonuc["yorum"]:
        try:
            yanit = requests.post(
                TEST_LISANS,
                data=duz,
                headers={"Content-Type": "application/octet-stream", "Accept": "*/*"},
                timeout=ZAMAN_ASIMI,
            )
            sonuc["kod"] = yanit.status_code
            sonuc["boyut"] = len(yanit.content or b"")
            sonuc["metin"] = (yanit.text or "").replace("\n", " ")[:160]
        except Exception as hata:
            sonuc["metin"] = "Test sunucusuna ulaşılamadı: %s" % hata

    if not sonuc["yorum"]:
        if sonuc["kod"] == 200:
            sonuc["yorum"] = "Sertifika sağlam"
        elif sonuc["kod"] == 0:
            sonuc["yorum"] = "Test sunucusuna ulaşılamadı"
        else:
            sonuc["yorum"] = "Test sunucusu reddetti"

    ozet = [
        sonuc["yorum"],
        "anahtar %d" % anahtar_sayisi,
        "uyum %s" % {True: "evet", False: "HAYIR", None: "bilinmiyor"}[uyum],
        "gizli %s" % ("ok" if sonuc["gizli"] else "yok"),
        "düz %s" % ("ok" if sonuc["duz"] else "yok"),
        "düzey %s" % duzey,
        "vmp %s" % ("var" if vmp else "yok"),
    ]
    sonuc["metin"] = " | ".join(ozet) + (" · " + sonuc["metin"] if sonuc["metin"] else "")

    olay(yazici, "bitti", veri=sonuc)


# ---- lisans ----

def _lisans_hata(veri):
    for anahtar in ("errorsByResource", "error", "globalError"):
        kaynak = veri.get(anahtar)
        if isinstance(kaynak, dict):
            for dugum in kaynak.values():
                if isinstance(dugum, dict):
                    kod = dugum.get("errorCode") or dugum.get("type") or dugum.get("code") or ""
                    mesaj = dugum.get("message") or ""
                    if kod or mesaj:
                        return ("%s %s" % (kod, mesaj)).strip()
            kod = kaynak.get("code") or kaynak.get("type") or ""
            if kod:
                return str(kod)
    if isinstance(veri.get("message"), str) and veri["message"]:
        return veri["message"]
    return ""


def _lisans_coz(yanit):
    ham = yanit.content or b""
    if not ham:
        return None, "boş yanıt"
    tur = (yanit.headers.get("Content-Type") or "").lower()
    if "json" in tur or ham[:1] in (b"{", b"["):
        try:
            veri = yanit.json()
        except Exception:
            return None, (yanit.text or "")[:300]
        if isinstance(veri, dict):
            hata = _lisans_hata(veri)
            if hata:
                return None, hata
            for yol in (
                ("widevine2License", "license"),
                ("playReadyLicense", "encodedLicenseResponse"),
                ("license",),
            ):
                dugum = veri
                for anahtar in yol:
                    if isinstance(dugum, dict) and anahtar in dugum:
                        dugum = dugum[anahtar]
                    else:
                        dugum = None
                        break
                if isinstance(dugum, str) and dugum:
                    try:
                        return base64.b64decode(dugum), ""
                    except Exception:
                        continue
            return None, json.dumps(veri, ensure_ascii=False)[:300]
    return ham, ""


def _malzeme_turu(argumanlar):
    tur = (argumanlar.get("tur") or "").lower()
    if "trailer" in tur or "fragman" in tur:
        return "Trailer"
    if "episode" in tur or "bolum" in tur or "bölüm" in tur:
        return "Episode"
    return "Feature"


def _lisans_adresleri(argumanlar, tid, musteri, hd):
    # Çalışan yol cdp/catalog + Widevine2License; zarf istemez, meydan form gövdesinde gider
    taban = [
        ("asin", tid),
        ("consumptionType", "Streaming"),
        ("deviceTypeID", CIHAZ_TURU),
        ("firmware", "1"),
        ("format", "json"),
        ("version", "1"),
        ("marketplaceID", PAZAR),
        ("resourceUsage", "ImmediateConsumption"),
        ("deviceDrmOverride", "CENC"),
        ("deviceStreamingTechnologyOverride", "DASH"),
        ("deviceProtocolOverride", "Https"),
        ("deviceBitrateAdaptationsOverride", "CVBR,CBR"),
        ("supportedDRMKeyScheme", "DUAL_KEY"),
        ("subtitleFormat", "TTMLv2"),
        ("languageFeature", "MLFv2"),
        ("audioTrackId", "all"),
        ("videoMaterialType", _malzeme_turu(argumanlar)),
        ("deviceVideoQualityOverride", "HD" if hd else "SD"),
        ("deviceHdrFormatsOverride", "None"),
        ("uxLocale", UX),
        ("titleId", tid),
        ("operatingSystemName", "Windows"),
        ("operatingSystemVersion", "10.0"),
    ]
    if musteri:
        taban.append(("customerID", musteri))

    def kur(yol, ek, uuid_kip, kaynak):
        params = list(taban) + list(ek)
        params.append(("deviceID", cihaz_kimlik(argumanlar, uuid_kip)))
        konak = kaynak or _calisan_atv or ATV[0]
        return "%s%s?%s" % (
            konak, yol,
            "&".join("%s=%s" % (a, quote(str(b), safe="")) for a, b in params),
        )

    wv = [("desiredResources", "Widevine2License")]

    plan = []
    # 1) Toplulukta çalışan yol, bilinen konaklar sırayla
    for konak in ([_calisan_atv] if _calisan_atv else []) + ATV:
        plan.append((
            "cdp",
            kur("/cdp/catalog/GetPlaybackResources", wv + [("gascEnabled", "true")], False, konak),
            "form",
        ))
    plan.append((
        "cdp-uuid",
        kur("/cdp/catalog/GetPlaybackResources", wv + [("gascEnabled", "false")], True, ""),
        "form",
    ))
    # 2) Yeni oynatıcı yolu, zarf ile
    plan.append((
        "prs-wv",
        kur(
            "/playback/prs/GetVodPlaybackResources",
            wv + [("gascEnabled", "true"), ("playbackEnvelope", "__ZARF__")],
            False, "",
        ),
        "form",
    ))
    # 3) Eski drm uçları, son çare
    plan.append(("drm-wv", kur("/playback/drm/GetWidevineLicense", [], False, ""), "form"))
    plan.append(("drm-vod", kur("/playback/drm-vod/GetWidevineLicense", [], False, ""), "form"))
    return plan


def _lisans_istek(argumanlar, adresler, meydan, meydan_b64, tid, zarf, kayit):
    temel = basliklar(argumanlar, json_istegi=True)
    temel["Accept"] = "application/json, text/plain, */*"
    temel["Accept-Encoding"] = "identity"
    temel["Referer"] = "%s/detail/%s" % (WEB, tid)

    for etiket, adres, kip in adresler:
        adres = adres.replace("__ZARF__", quote(zarf, safe="") if zarf else "")
        if kip == "form":
            bas = dict(temel, **{"Content-Type": "application/x-www-form-urlencoded"})
            govde = {"widevine2Challenge": meydan_b64, "includeHdcpTestKeyInLicense": "true"}
        else:
            bas = dict(temel, **{"Content-Type": "application/octet-stream"})
            govde = meydan
        try:
            yanit = requests.post(adres, data=govde, headers=bas, timeout=ZAMAN_ASIMI)
        except Exception:
            kayit.append("%s: ağ" % etiket)
            continue
        lisans, hata = _lisans_coz(yanit)
        if lisans:
            return lisans
        kayit.append("%s: %s %s" % (etiket, yanit.status_code, hata))
    return None


def _lisans(yazici, argumanlar):
    pssh = argumanlar.get("pssh") or ""
    cdm_yolu = argumanlar.get("cdm") or ""
    kimlik = argumanlar.get("kimlik") or ""
    pssh_kaynak = argumanlar.get("pssh_kaynak") or "?"

    if not pssh or not cdm_yolu:
        olay(yazici, "hata", mesaj="PSSH ya da CDM yolu eksik")
        return

    try:
        from pywidevine.cdm import Cdm as WidevineCdm
        from pywidevine.pssh import PSSH
    except Exception as hata:
        olay(yazici, "hata", mesaj="pywidevine yüklenemedi: %s" % hata)
        return

    if _pssh_anahtar_sayisi(pssh) == 0:
        kidler = [k for k in (argumanlar.get("kidler") or "").split(",") if k]
        if kidler:
            pssh = _pssh_kur(kidler[0], argumanlar.get("baslik") or kimlik)
            pssh_kaynak = "kuruldu-yeniden"

    musteri = argumanlar.get("musteri") or ""
    if not musteri:
        musteri = _musteri_getir(argumanlar, kimlik)

    zarf = argumanlar.get("zarf") or ""
    if not zarf and kimlik:
        try:
            zarf, _ = _zarf(argumanlar, kimlik)
        except Exception:
            zarf = ""

    uyum = None
    try:
        kontrol, _ = _cihaz_yukle(cdm_yolu, "chrome")
        uyum = _anahtar_uyumu(kontrol)
    except Exception:
        pass

    kayit = []
    anahtarlar = []

    def dene(kaynak, tid, kip, onek, gizli):
        adresler = _lisans_adresleri(
            argumanlar, tid or kimlik, kaynak.get("musteri") or "", kaynak.get("hd")
        )
        cihaz, _ = _cihaz_yukle(cdm_yolu, kip)
        cdm = WidevineCdm.from_device(cihaz)
        oturum = cdm.open()
        try:
            meydan = _meydan(cdm, oturum, kaynak["pssh"], PSSH, gizli)
            if not _meydan_gecerli(meydan):
                kayit.append("%s: meydan bozuk" % onek)
                return []
            ham = _lisans_istek(
                argumanlar, adresler, meydan, base64.b64encode(meydan).decode(),
                tid or kimlik, kaynak.get("zarf") or "", kayit,
            )
            if not ham:
                return []
            cdm.parse_license(oturum, base64.b64encode(ham).decode())
            sonuc = []
            for anahtar in cdm.get_keys(oturum):
                if anahtar.type == "SIGNING":
                    continue
                sonuc.append({
                    "kid": anahtar.kid.hex,
                    "anahtar": anahtar.key.hex(),
                    "tur": anahtar.type,
                })
            return sonuc
        finally:
            try:
                cdm.close(oturum)
            except Exception:
                pass

    mevcut = {
        "pssh": pssh,
        "musteri": musteri,
        "hd": (argumanlar.get("hd") or "0") == "1",
        "zarf": zarf,
    }
    kim = "pssh=%s(%d) · musteri=%s · zarf=%d · uyum=%s" % (
        pssh_kaynak, len(pssh), "var" if musteri else "yok", len(zarf),
        {True: "evet", False: "HAYIR", None: "bilinmiyor"}[uyum],
    )

    # Kip ve gizlilik ikilileri sırayla; biri tutmazsa ötekine geçilir
    for kip in ("chrome", "ham"):
        for gizli in (True, False):
            onek = "%s/%s" % (kip, "gizli" if gizli else "duz")
            anahtarlar = dene(mevcut, argumanlar.get("baslik") or kimlik, kip, onek, gizli)
            if anahtarlar:
                break
        if anahtarlar:
            break

    if not anahtarlar and kimlik:
        try:
            yeni = kaynak_coz(argumanlar, kimlik, argumanlar.get("tur") or "", False)
            for kip in ("chrome", "ham"):
                for gizli in (True, False):
                    onek = "SD-%s/%s" % (kip, "gizli" if gizli else "duz")
                    anahtarlar = dene(yeni, yeni.get("baslik") or kimlik, kip, onek, gizli)
                    if anahtarlar:
                        break
                if anahtarlar:
                    break
        except Exception as hata2:
            kayit.append("SD: %s" % hata2)

    if not anahtarlar:
        olay(yazici, "hata", mesaj="Lisans çözülemedi: %s · %s" % (kim, " · ".join(kayit)))
        return

    olay(yazici, "bitti", veri={
        "anahtarlar": anahtarlar,
        "kidler": [a["kid"] for a in anahtarlar],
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
        _kaynak(yazici, bayrak, argumanlar)
    elif gorev == "cdm_saglik":
        _cdm_saglik(yazici, argumanlar)
    elif gorev == "lisans":
        _lisans(yazici, argumanlar)
    else:
        olay(yazici, "hata", mesaj="Bilinmeyen görev: " + gorev)


def run(yazici, bayrak, argumanlar_json):
    try:
        _calistir(yazici, bayrak, argumanlar_json)
    except Exception as hata:
        olay(yazici, "hata", mesaj="Beklenmeyen hata: %s" % hata)
