# Prime Video katalog ve oynatma hattı
# Oynatma Amazon'un PRS ucuyla yapılır: envelope -> PlaybackResources -> lisans
# PSSH manifestte yoksa init segmentinin içinden okunur
import base64
import hashlib
import html as html_mod
import json
import random
import re
import time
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
ZAMAN_ASIMI = 15

ZARF_TTL = 300
_zarf_bellek = {}
_cihaz_bellek = ""
_calisan_atv = ""

WIDEVINE_SISTEM = bytes.fromhex("edef8ba979d64acea3c827dcd51d21ed")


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


def cihaz_kimlik(argumanlar):
    # Kotlin'den gelen kalıcı kimlik, sonra çerezdeki device-id, sonra rastgele
    global _cihaz_bellek
    verilen = (argumanlar.get("cihaz") or "").strip()
    if len(verilen) >= 20:
        return verilen
    harita = _harita(argumanlar)
    deger = harita.get("device-id") or harita.get("deviceId") or ""
    if len(deger) >= 20:
        return deger
    if not _cihaz_bellek:
        _cihaz_bellek = "".join(random.choice("0123456789abcdef") for _ in range(56))
    return _cihaz_bellek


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
    # Init segmenti gibi küçük ikili parçalar için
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
    # Sayfa verisi <script type="application/json"> bloklarında durur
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
    # Hidrasyon yoksa gömülü JSON parçaları için son çare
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
    # playbackEnvelope taşıyan eylem; önce tam eşleşen, sonra fragman olmayan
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

    # 1) Hafif uç: enrichItemMetadata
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

    # 2) Detay sayfasının kendisi
    for yol in ("/detail/", "/gp/video/detail/"):
        kod, govde = _sayfa(WEB + yol + quote(asin), argumanlar)
        if kod == 200 and govde:
            zarf, tid = _zarf_bul(_hydration(govde), asin)
            if zarf:
                _zarf_bellek[asin] = (ZARF_TTL, zarf, tid)
                return zarf, tid

    return "", ""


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

    # Özet eşleşen nesnede yoksa sayfadaki ilk özet kullanılır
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

    # Aynı bölüm birden çok kez gelebilir
    tekil = {}
    for bolum in bolumler:
        tekil[(bolum["sezon"], bolum["no"])] = bolum
    bolumler = sorted(tekil.values(), key=lambda b: (b["sezon"], b["no"]))

    # Sezonlar bölümlerden de türetilir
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
        # Yazılımsal CDM'de Amazon HD lisansı vermiyor; SD istenir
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
        "deviceTypeID": "AOAGZA014O5RE",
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


def _kaynak_coz(veri, argumanlar, tid):
    # MPD ve altyazı adresleri tüm yanıttan toplanır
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

    # Altyazılar timedTextUrls altında dil bilgisiyle gelir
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

    lisans = "%s/playback/drm-vod/GetWidevineLicense?%s" % (
        _calisan_atv or ATV[0],
        "&".join(
            "%s=%s" % (k, v)
            for k, v in {
                "deviceID": cihaz_kimlik(argumanlar),
                "deviceTypeID": "AOAGZA014O5RE",
                "gascEnabled": "true",
                "marketplaceID": PAZAR,
                "uxLocale": UX,
                "firmware": "1",
                "titleId": tid,
            }.items()
        ),
    )

    return {"mpd": mpd, "lisans": lisans, "pssh": "", "sesler": sesler, "altyazilar": altyazilar}


# ---- PSSH ----

def _pssh_kutu_ara(veri):
    # Init segmentinin içinde pssh kutusu aranır; iç içe de olabilir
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
    # Amazon pssh'si provider ve içerik kimliği taşır; KID tek başına yetmez
    kid = bytes.fromhex(kid_hex)
    ic = hashlib.sha1((icerik or kid_hex).encode()).digest()[:16]
    veri = b"\x0a\x06amazon" + b"\x12\x10" + ic + b"\x22\x10" + kid
    boy = 4 + 4 + 16 + 4 + len(veri)
    kutu = (
        boy.to_bytes(4, "big") + b"pssh" + b"\x00\x00\x00\x00"
        + WIDEVINE_SISTEM + len(veri).to_bytes(4, "big") + veri
    )
    return base64.b64encode(kutu).decode()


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
    """Kotlin ve indirme hattı için ortak kaynak çözücü."""
    zarf, tid = _zarf(argumanlar, kimlik)
    if not zarf:
        raise RuntimeError("Oynatma zarfı bulunamadı (kimlik: %s)" % kimlik)

    denemeler = []
    for hd_dene in ([True, False] if hd else [False]):
        try:
            veri = _prs(argumanlar, zarf, tid, hd_dene)
            sonuc = _kaynak_coz(veri, argumanlar, tid)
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
        sonuc["hd"] = hd_dene
        sonuc["baslik"] = tid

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


# ---- meydan ----

def _meydan(cdm, oturum, pssh_degeri, PSSH):
    # Gizlilik modu VMP dosyası ister; blobda yoksa meydan bozuk çıkar
    son = None
    for gizli in (False, True):
        try:
            return cdm.get_license_challenge(oturum, PSSH(pssh_degeri), privacy_mode=gizli)
        except TypeError:
            return cdm.get_license_challenge(oturum, PSSH(pssh_degeri))
        except Exception as hata:
            son = hata
    raise son


def _meydan_gecerli(meydan):
    try:
        from pywidevine.license_protocol_pb2 import SignedMessage
        SignedMessage.FromString(meydan)
        return True
    except Exception:
        return False


# ---- sertifika sağlığı ----

def _cdm_saglik(yazici, argumanlar):
    # Widevine'in test sunucusu; Amazon'a hiç bulaşmadan sertifikayı yoklar
    cdm_yolu = argumanlar.get("cdm") or ""
    if not cdm_yolu:
        olay(yazici, "hata", mesaj="CDM yolu yok")
        return

    try:
        from pywidevine.cdm import Cdm as WidevineCdm
        from pywidevine.device import Device
        from pywidevine.pssh import PSSH
    except Exception as hata:
        olay(yazici, "hata", mesaj="pywidevine yüklenemedi: %s" % hata)
        return

    kid = "".join(random.choice("0123456789abcdef") for _ in range(32))
    pssh = _pssh_kur(kid, "vdp-saglik")

    duzey = "bilinmiyor"
    vmp = False
    try:
        cihaz = Device.load(cdm_yolu)
        duzey = str(getattr(cihaz, "security_level", "") or "bilinmiyor")
        vmp = bool(getattr(cihaz, "vmp", None))
        cdm = WidevineCdm.from_device(cihaz)
        oturum = cdm.open()
        try:
            meydan = _meydan(cdm, oturum, pssh, PSSH)
        finally:
            try:
                cdm.close(oturum)
            except Exception:
                pass
    except Exception as hata:
        olay(yazici, "hata", mesaj="Meydan üretilemedi: %s" % hata)
        return

    gecerli = _meydan_gecerli(meydan)
    bilgi = "düzey %s, vmp %s, meydan %d bayt, ayrıştırma %s" % (
        duzey, "var" if vmp else "yok", len(meydan), "ok" if gecerli else "bozuk"
    )
    if not gecerli:
        olay(yazici, "hata", mesaj="Meydan bozuk: %s" % bilgi)
        return

    try:
        yanit = requests.post(
            TEST_LISANS,
            data=meydan,
            headers={"Content-Type": "application/octet-stream", "Accept": "*/*"},
            timeout=ZAMAN_ASIMI,
        )
    except Exception as hata:
        olay(yazici, "hata", mesaj="Test sunucusuna ulaşılamadı: %s · %s" % (hata, bilgi))
        return

    olay(yazici, "bitti", veri={
        "kod": yanit.status_code,
        "boyut": len(yanit.content),
        "duzey": duzey,
        "vmp": vmp,
        "gecerli": gecerli,
        "metin": (yanit.text or "")[:200],
    })


# ---- lisans ----

def _lisans_istek(argumanlar, adres, meydan, meydan_b64, tid):
    # Host, gövde biçimi ve referer sırayla denenir
    temel = basliklar(argumanlar, json_istegi=False)
    temel["Accept"] = "*/*"
    temel["Accept-Encoding"] = "identity"
    temel["Connection"] = "close"

    detay_referer = dict(temel, **{"Referer": "%s/detail/%s" % (WEB, tid)})

    adresler = [adres]
    for konak in ATV:
        if konak not in adres:
            adresler.append(adres.replace(adres.split("/")[2], konak.split("//")[1], 1))

    denemeler = [
        ("ham", dict(temel, **{"Content-Type": "application/octet-stream"}), meydan),
        ("ham-detay", dict(detay_referer, **{"Content-Type": "application/octet-stream"}), meydan),
        (
            "form",
            dict(temel, **{"Content-Type": "application/x-www-form-urlencoded"}),
            {"widevine2Challenge": meydan_b64, "includeHdcpTestKeyInLicense": "true"},
        ),
        ("b64", dict(temel, **{"Content-Type": "application/octet-stream"}), meydan_b64.encode()),
    ]

    son = "yanıt yok"
    for sira, adres_dene in enumerate(adresler):
        for ad, bas, govde in denemeler:
            etiket = ad if sira == 0 else "%d-%s" % (sira, ad)
            for _ in range(2):
                try:
                    yanit = requests.post(adres_dene, data=govde, headers=bas, timeout=ZAMAN_ASIMI)
                except Exception as hata:
                    son = "%s: %s" % (etiket, hata.__class__.__name__)
                    time.sleep(1)
                    continue
                if yanit.status_code == 200 and yanit.content:
                    return yanit.content
                govde_metni = (yanit.text or "").strip().replace("\n", " ")[:400]
                son = "%s: kod %s %s" % (etiket, yanit.status_code, govde_metni)
                if yanit.status_code in (400, 403):
                    break
    raise RuntimeError(son)


def _lisans(yazici, argumanlar):
    pssh = argumanlar.get("pssh") or ""
    adres = argumanlar.get("lisans") or ""
    cdm_yolu = argumanlar.get("cdm") or ""
    kimlik = argumanlar.get("kimlik") or ""
    pssh_kaynak = argumanlar.get("pssh_kaynak") or "?"

    if not pssh or not adres or not cdm_yolu:
        olay(yazici, "hata", mesaj="PSSH, lisans adresi ya da CDM yolu eksik")
        return

    try:
        from pywidevine.cdm import Cdm as WidevineCdm
        from pywidevine.device import Device
        from pywidevine.pssh import PSSH
    except Exception as hata:
        olay(yazici, "hata", mesaj="pywidevine yüklenemedi: %s" % hata)
        return

    def dene(pssh_deger, lisans_adresi, tid):
        cihaz = Device.load(cdm_yolu)
        cdm = WidevineCdm.from_device(cihaz)
        oturum = cdm.open()
        try:
            meydan = _meydan(cdm, oturum, pssh_deger, PSSH)
            if not _meydan_gecerli(meydan):
                raise RuntimeError("meydan bozuk")
            ham = _lisans_istek(
                argumanlar, lisans_adresi, meydan, base64.b64encode(meydan).decode(), tid
            )
            cdm.parse_license(oturum, base64.b64encode(ham).decode())
            anahtarlar = []
            for anahtar in cdm.get_keys(oturum):
                if anahtar.type == "SIGNING":
                    continue
                anahtarlar.append({
                    "kid": anahtar.kid.hex,
                    "anahtar": anahtar.key.hex(),
                    "tur": anahtar.type,
                })
            return anahtarlar
        finally:
            try:
                cdm.close(oturum)
            except Exception:
                pass

    try:
        anahtarlar = dene(pssh, adres, kimlik or "")
    except Exception as hata:
        anahtarlar = []
        son = "pssh=%s · %s" % (pssh_kaynak, hata)
        # HD lisansı boş döndüyse SD'ye inilir
        if kimlik:
            try:
                yeni = kaynak_coz(argumanlar, kimlik, "", False)
                anahtarlar = dene(yeni["pssh"], yeni["lisans"], yeni.get("baslik") or kimlik)
                if anahtarlar:
                    olay(yazici, "bitti", veri={
                        "anahtarlar": anahtarlar,
                        "kidler": [a["kid"] for a in anahtarlar],
                        "kaynak": yeni,
                    })
                    return
            except Exception as hata2:
                son = "%s · SD: %s" % (son, hata2)
        if not anahtarlar:
            olay(yazici, "hata", mesaj="Lisans çözülemedi: %s" % son)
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
        _kaynak(yazici, argumanlar)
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
