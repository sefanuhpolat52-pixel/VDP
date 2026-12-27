# İndirme menüsü için kalite, ses ve altyazı seçenekleri
# MPD okunur, yaklaşık boyutlar bant genişliğinden hesaplanır
import json
import math
import re
import xml.etree.ElementTree as ET

import requests

ZAMAN_ASIMI = 15


def olay(yazici, tur, **alanlar):
    alanlar["tur"] = tur
    yazici.yaz(json.dumps(alanlar, ensure_ascii=False))


def _etiket(dugum):
    return dugum.tag.split("}")[-1]


def _bul(kok, ad):
    for dugum in kok.iter():
        if _etiket(dugum) == ad:
            yield dugum


def _ozellik(dugum, ad, varsayilan=""):
    for anahtar, deger in dugum.attrib.items():
        if anahtar.split("}")[-1] == ad:
            return deger
    return varsayilan


def _sure(deger):
    # ISO 8601 süresi saniyeye çevrilir
    eslesme = re.match(r"P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:([\d.]+)S)?", deger or "")
    if not eslesme:
        return 0.0
    gun, saat, dakika, saniye = eslesme.groups()
    return (
        int(gun or 0) * 86400
        + int(saat or 0) * 3600
        + int(dakika or 0) * 60
        + float(saniye or 0)
    )


def _boyut(bant, sure):
    if bant <= 0 or sure <= 0:
        return 0
    return int(bant / 8 * sure)


def _coz(metin):
    kok = ET.fromstring(metin)

    sure = 0.0
    for donem in _bul(kok, "Period"):
        sure = _sure(_ozellik(donem, "duration", ""))
        break

    videolar = {}
    sesler = []
    altyazilar = []

    for adaptasyon in _bul(kok, "AdaptationSet"):
        tur = _ozellik(adaptasyon, "contentType", "")
        mime = _ozellik(adaptasyon, "mimeType", "")
        if not tur:
            if mime.startswith("video"):
                tur = "video"
            elif mime.startswith("audio"):
                tur = "ses"
            elif mime.startswith("text") or "ttml" in mime:
                tur = "altyazi"
        if tur not in ("video", "ses", "altyazi"):
            continue

        dil = _ozellik(adaptasyon, "lang", "")
        ad = _ozellik(adaptasyon, "label", "") or dil

        if tur == "video":
            for temsil in _bul(adaptasyon, "Representation"):
                yukseklik = int(_ozellik(temsil, "height", "0") or 0)
                bant = int(_ozellik(temsil, "bandwidth", "0") or 0)
                if yukseklik <= 0:
                    continue
                eski = videolar.get(yukseklik)
                if eski is None or bant > eski:
                    videolar[yukseklik] = bant
        elif tur == "ses":
            if dil and all(oge["dil"] != dil for oge in sesler):
                sesler.append({"dil": dil, "ad": ad})
        elif tur == "altyazi":
            if dil and all(oge["dil"] != dil for oge in altyazilar):
                altyazilar.append({"dil": dil, "ad": ad})

    return {
        "video": [
            {"yukseklik": yukseklik, "bayt": _boyut(bant, sure)}
            for yukseklik, bant in sorted(videolar.items(), reverse=True)
        ],
        "sesler": sesler,
        "altyazilar": altyazilar,
    }


def _kaliteler(yazici, argumanlar):
    adres = argumanlar.get("mpd") or ""
    if not adres:
        olay(yazici, "hata", mesaj="Manifest adresi yok")
        return

    basliklar = {
        "User-Agent": argumanlar.get("ua") or "Mozilla/5.0",
        "Cookie": argumanlar.get("cerez") or "",
    }

    try:
        yanit = requests.get(adres, headers=basliklar, timeout=ZAMAN_ASIMI)
    except Exception as hata:
        olay(yazici, "hata", mesaj="Manifest alınamadı: %s" % hata)
        return

    if yanit.status_code != 200:
        olay(yazici, "hata", mesaj="Manifest reddedildi (kod %s)" % yanit.status_code)
        return

    try:
        veri = _coz(yanit.text)
    except Exception as hata:
        olay(yazici, "hata", mesaj="Manifest okunamadı: %s" % hata)
        return

    if not veri["video"]:
        olay(yazici, "hata", mesaj="Manifestte video parçası yok")
        return

    olay(yazici, "bitti", veri=veri)


def run(yazici, bayrak, argumanlar_json):
    """Kotlin tarafından çağrılan giriş noktası."""
    try:
        argumanlar = json.loads(argumanlar_json or "{}")
    except Exception:
        olay(yazici, "hata", mesaj="Argüman okunamadı")
        return

    gorev = argumanlar.get("gorev") or ""
    if gorev == "kaliteler":
        _kaliteler(yazici, argumanlar)
    else:
        olay(yazici, "hata", mesaj="Bilinmeyen görev: " + gorev)
