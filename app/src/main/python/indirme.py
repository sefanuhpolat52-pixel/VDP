# Bölüm indirme hattı: MPD çözümü, segment indirme, çözme ve mkv muxing
# Kotlin tarafı "indir" görevini çağırır; ilerleme JSON satırlarıyla akar
import base64
import json
import math
import os
import re
import shutil
import subprocess
import threading
import xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor

import requests

ZAMAN_ASIMI = 20
PARALEL = 6
BLOK = 262144


def olay(yazici, tur, **alanlar):
    alanlar["tur"] = tur
    yazici.yaz(json.dumps(alanlar, ensure_ascii=False))


def _etiket(dugum):
    return dugum.tag.split("}")[-1]


def _bul(kok, ad):
    for dugum in kok.iter():
        if _etiket(dugum) == ad:
            yield dugum


def _cocuk(dugum, ad):
    for cocuk in list(dugum):
        if _etiket(cocuk) == ad:
            return cocuk
    return None


def _ozellik(dugum, ad, varsayilan=""):
    for anahtar, deger in dugum.attrib.items():
        if anahtar.split("}")[-1] == ad:
            return deger
    return varsayilan


def _taban(dugum, ust):
    kendi = _cocuk(dugum, "BaseURL")
    if kendi is not None and (kendi.text or "").strip():
        adres = kendi.text.strip()
        return adres if adres.startswith("http") else ust + adres
    return ust


def _sure_yaz(saniye):
    # MPD süresi ISO 8601 biçiminde gelir
    eslesme = re.match(r"P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:([\d.]+)S)?", saniye or "")
    if not eslesme:
        return 0.0
    gun, saat, dakika, saniye_k = eslesme.groups()
    return (
        int(gun or 0) * 86400
        + int(saat or 0) * 3600
        + int(dakika or 0) * 60
        + float(saniye_k or 0)
    )


def _doldur(sablon, degerler):
    sonuc = sablon
    for anahtar, deger in degerler.items():
        sonuc = sonuc.replace("$" + anahtar + "$", str(deger))
        sonuc = sonuc.replace("$" + anahtar + "%05d$" % len(str(deger)), str(deger))
    return sonuc


def _parcalar(sablon, baslangic, adet, zamanlar, degerler):
    adresler = []
    for sira in range(adet):
        degerler["Number"] = baslangic + sira
        if zamanlar is not None:
            degerler["Time"] = zamanlar[sira]
        adresler.append(_doldur(sablon, degerler))
    return adresler


def _zaman_cizelgesi(dugum):
    # SegmentTimeline: S düğümlerindeki d ve r ile zaman listesi kurulur
    cizelge = _cocuk(dugum, "SegmentTimeline")
    if cizelge is None:
        return None
    zamanlar = []
    zaman = 0
    for s in cizelge:
        if _etiket(s) != "S":
            continue
        zaman = int(_ozellik(s, "t", zaman) or zaman)
        sure = int(_ozellik(s, "d", "0") or 0)
        tekrar = int(_ozellik(s, "r", "0") or 0)
        for _ in range(tekrar + 1):
            zamanlar.append(zaman)
            zaman += sure
        if len(zamanlar) > 20000:
            break
    return zamanlar


def _coz(metin, mpd_adresi):
    kok = ET.fromstring(metin)
    taban = mpd_adresi
    for dugum in _bul(kok, "BaseURL"):
        adres = (dugum.text or "").strip()
        if adres:
            taban = adres if adres.startswith("http") else taban + adres
            break

    kanallar = []
    for adaptasyon in _bul(kok, "AdaptationSet"):
        tur = _ozellik(adaptasyon, "contentType", "")
        mime = _ozellik(adaptasyon, "mimeType", "")
        if not tur:
            if mime.startswith("video"):
                tur = "video"
            elif mime.startswith("audio"):
                tur = "ses"
            elif mime.startswith("text") or mime.startswith("application/ttml"):
                tur = "altyazi"
        if tur not in ("video", "ses", "altyazi"):
            continue

        adapt_taban = _taban(adaptasyon, taban)
        dil = _ozellik(adaptasyon, "lang", "") or _ozellik(adaptasyon, "lang", "")
        kid = ""
        pssh = ""
        for koruma in _bul(adaptasyon, "ContentProtection"):
            if not kid:
                kid = _ozellik(koruma, "default_KID", "").replace("-", "").lower()
            if not pssh:
                for ic in koruma:
                    if _etiket(ic) == "pssh" and (ic.text or "").strip():
                        pssh = ic.text.strip()

        for temsil in _bul(adaptasyon, "Representation"):
            temsil_taban = _taban(temsil, adapt_taban)
            temsil_kid = _ozellik(temsil, "default_KID", "").replace("-", "").lower() or kid
            sablon = _cocuk(temsil, "SegmentTemplate") or _cocuk(adaptasyon, "SegmentTemplate")
            if sablon is None:
                continue

            degerler = {
                "RepresentationID": _ozellik(temsil, "id", ""),
                "Bandwidth": _ozellik(temsil, "bandwidth", "0"),
            }
            baslangic = int(_ozellik(sablon, "startNumber", "1") or 1)
            zamanlar = _zaman_cizelgesi(sablon)
            if zamanlar is not None:
                adet = len(zamanlar)
            else:
                adim = float(_ozellik(sablon, "duration", "0") or 0)
                sure = _sure_yaz(_ozellik(_bul(kok, "Period").__next__(), "duration", "") if False else "")
                sure = 0.0
                for donem in _bul(kok, "Period"):
                    sure = _sure_yaz(_ozellik(donem, "duration", ""))
                    break
                adet = int(math.ceil(sure / adim)) if adim > 0 and sure > 0 else 0
                if adet == 0:
                    continue
                zamanlar = None

            medya = _ozellik(sablon, "media", "")
            baslat = _ozellik(sablon, "initialization", "")
            if not medya:
                continue

            kanallar.append({
                "tur": tur,
                "kimlik": _ozellik(temsil, "id", ""),
                "yukseklik": int(_ozellik(temsil, "height", "0") or 0),
                "bant": int(_ozellik(temsil, "bandwidth", "0") or 0),
                "dil": dil,
                "kid": temsil_kid,
                "pssh": pssh,
                "baslat": temsil_taban + _doldur(baslat, degerler) if baslat else "",
                "parcalar": [
                    temsil_taban + adres
                    for adres in _parcalar(medya, baslangic, adet, zamanlar, degerler)
                ],
            })

    return kanallar
