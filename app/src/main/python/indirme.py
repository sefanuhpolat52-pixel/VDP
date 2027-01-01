# Bölüm indirme hattı: kaynak tazeleme, segment indirme, çözme ve mkv muxing
# Lisans planı prime.py'de tek yerde durur, burada yalnızca sürülür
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

import prime

ZAMAN_ASIMI = 25
DENEME = 3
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


def _sure(deger):
    eslesme = re.match(r"P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:([\d.]+)S)?", deger or "")
    if not eslesme:
        return 0.0
    gun, saat, dakika, saniye = eslesme.groups()
    return int(gun or 0) * 86400 + int(saat or 0) * 3600 + int(dakika or 0) * 60 + float(saniye or 0)


def _doldur(sablon, degerler):
    sonuc = sablon
    for anahtar, deger in degerler.items():
        sonuc = sonuc.replace("$" + anahtar + "$", str(deger))
    return sonuc


def _zaman_cizelgesi(dugum):
    cizelge = _cocuk(dugum, "SegmentTimeline")
    if cizelge is None:
        return None
    zamanlar = []
    zaman = 0
    for s in cizelge:
        if _etiket(s) != "S":
            continue
        zaman = int(_ozellik(s, "t", zaman) or zaman)
        adim = int(_ozellik(s, "d", "0") or 0)
        tekrar = int(_ozellik(s, "r", "0") or 0)
        for _ in range(tekrar + 1):
            zamanlar.append(zaman)
            zaman += adim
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

    sure = 0.0
    for anahtar in ("mediaPresentationDuration", "maxSegmentDuration"):
        deger = _ozellik(kok, anahtar, "")
        if deger:
            sure = _sure(deger)
            break
    if sure <= 0:
        for donem in _bul(kok, "Period"):
            sure = _sure(_ozellik(donem, "duration", ""))
            break

    kanallar = []
    sifreli = False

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

        adapt_taban = _taban(adaptasyon, taban)
        dil = _ozellik(adaptasyon, "lang", "")
        zorla = False
        for rol in _bul(adaptasyon, "Role"):
            if _ozellik(rol, "value", "") == "forced":
                zorla = True

        kid = ""
        for koruma in _bul(adaptasyon, "ContentProtection"):
            if _ozellik(koruma, "schemeIdUri", "").find("widevine") >= 0:
                sifreli = True
            if not kid:
                kid = _ozellik(koruma, "default_KID", "").replace("-", "").lower()
        if kid:
            sifreli = True

        for temsil in _bul(adaptasyon, "Representation"):
            temsil_taban = _taban(temsil, adapt_taban)
            temsil_kid = _ozellik(temsil, "default_KID", "").replace("-", "").lower() or kid
            sablon = _cocuk(temsil, "SegmentTemplate") or _cocuk(adaptasyon, "SegmentTemplate")

            degerler = {
                "RepresentationID": _ozellik(temsil, "id", ""),
                "Bandwidth": _ozellik(temsil, "bandwidth", "0"),
            }
            yukseklik = int(_ozellik(temsil, "height", "0") or 0)
            bant = int(_ozellik(temsil, "bandwidth", "0") or 0)

            if sablon is None:
                if tur == "altyazi":
                    kanallar.append({
                        "tur": tur, "kimlik": _ozellik(temsil, "id", ""), "yukseklik": 0,
                        "bant": 0, "dil": dil, "kid": "", "zorla": zorla,
                        "baslat": "", "parcalar": [temsil_taban],
                    })
                continue

            baslangic = int(_ozellik(sablon, "startNumber", "1") or 1)
            zamanlar = _zaman_cizelgesi(sablon)
            if zamanlar is not None:
                adet = len(zamanlar)
            else:
                adim = float(_ozellik(sablon, "duration", "0") or 0)
                adet = int(math.ceil(sure / adim)) if adim > 0 and sure > 0 else 0
                if adet == 0:
                    continue
                zamanlar = None

            medya = _ozellik(sablon, "media", "")
            baslat = _ozellik(sablon, "initialization", "")
            if not medya:
                continue

            parcalar = []
            for sira in range(adet):
                degerler["Number"] = baslangic + sira
                if zamanlar is not None:
                    degerler["Time"] = zamanlar[sira]
                parcalar.append(temsil_taban + _doldur(medya, degerler))

            kanallar.append({
                "tur": tur, "kimlik": _ozellik(temsil, "id", ""), "yukseklik": yukseklik,
                "bant": bant, "dil": dil, "kid": temsil_kid, "zorla": zorla,
                "baslat": temsil_taban + _doldur(baslat, degerler) if baslat else "",
                "parcalar": parcalar,
            })

    return kanallar, sure, sifreli


def _anahtarlar(argumanlar, kaynak):
    # Lisans planı prime.py'de tek yerde durur, burada yalnızca sürülür
    from pywidevine.cdm import Cdm as WidevineCdm
    from pywidevine.pssh import PSSH

    cdm_yolu = argumanlar.get("cdm") or ""
    pssh = kaynak.get("pssh") or ""
    tid = kaynak.get("baslik") or argumanlar.get("kimlik") or ""
    if not pssh or not cdm_yolu:
        raise RuntimeError("PSSH ya da CDM yolu eksik")

    kayit = []
    for kip in ("chrome", "ham"):
        try:
            cihaz, _ = prime._cihaz_yukle(cdm_yolu, kip)
        except Exception as hata:
            kayit.append("%s: %s" % (kip, hata))
            continue
        for gizli in (True, False):
            cdm = WidevineCdm.from_device(cihaz)
            oturum = cdm.open()
            try:
                meydan = prime._meydan(cdm, oturum, pssh, PSSH, gizli)
                if not prime._meydan_gecerli(meydan):
                    kayit.append("%s: meydan bozuk" % kip)
                    continue
                adresler = prime._lisans_adresleri(
                    argumanlar, tid, kaynak.get("musteri") or "", kaynak.get("hd")
                )
                ham = prime._lisans_istek(
                    argumanlar, adresler, meydan, base64.b64encode(meydan).decode(),
                    tid, kaynak.get("zarf") or "", kayit,
                )
                if not ham:
                    continue
                cdm.parse_license(oturum, base64.b64encode(ham).decode())
                sonuc = {}
                for anahtar in cdm.get_keys(oturum):
                    if anahtar.type == "SIGNING":
                        continue
                    sonuc[anahtar.kid.hex] = anahtar.key.hex()
                if sonuc:
                    return sonuc
            except Exception as hata:
                kayit.append("%s: %s" % (kip, hata))
            finally:
                try:
                    cdm.close(oturum)
                except Exception:
                    pass
    raise RuntimeError("Lisans çözülemedi: %s" % " · ".join(kayit[-6:]))


def _parca_indir(oturum, adres, hedef, basliklar, bayrak, kilit, sayac):
    if os.path.exists(hedef) and os.path.getsize(hedef) > 0:
        with kilit:
            sayac[0] += os.path.getsize(hedef)
        return
    gecici = hedef + ".parca"
    son = None
    for _ in range(DENEME):
        if bayrak.durduruldu():
            raise RuntimeError("iptal")
        try:
            with oturum.get(adres, headers=basliklar, timeout=ZAMAN_ASIMI, stream=True) as yanit:
                yanit.raise_for_status()
                with open(gecici, "wb") as dosya:
                    for blok in yanit.iter_content(BLOK):
                        if bayrak.durduruldu():
                            raise RuntimeError("iptal")
                        if blok:
                            dosya.write(blok)
            os.replace(gecici, hedef)
            with kilit:
                sayac[0] += os.path.getsize(hedef)
            return
        except RuntimeError:
            raise
        except Exception as hata:
            son = hata
    raise RuntimeError("Parça indirilemedi: %s" % son)


def _ffmpeg(ffmpeg_yolu, argumanlar):
    islem = subprocess.run(
        [ffmpeg_yolu] + argumanlar,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
    )
    return islem.returncode, (islem.stdout or b"").decode("utf-8", "replace")[-2000:]


def _birlestir(ffmpeg_yolu, parcalar, cikti, anahtarlar):
    # Parçalar tek dosyada birleştirilir; çözme mp4 demuxer'ında yapılır
    # Çift anahtar şeması için bütün anahtarlar verilir, ffmpeg KID'e göre eşler
    ham = cikti + ".ham"
    try:
        with open(ham, "wb") as hedef:
            for parca in parcalar:
                with open(parca, "rb") as kaynak:
                    shutil.copyfileobj(kaynak, hedef)
    except Exception as hata:
        return False, "Parçalar birleştirilemedi: %s" % hata

    argumanlar = [
        "-y", "-f", "mp4",
        "-allowed_extensions", "ALL",
        "-protocol_whitelist", "file,crypto,data",
    ]
    for anahtar in anahtarlar:
        argumanlar += ["-decryption_key", anahtar]
    argumanlar += ["-i", ham, "-c", "copy", "-f", "mp4", cikti]

    kod, metin = _ffmpeg(ffmpeg_yolu, argumanlar)
    if kod != 0 or not os.path.exists(cikti):
        return False, metin
    os.remove(ham)
    return True, metin


def _muxle(ffmpeg_yolu, video, sesler, altyazilar, cikti, varsayilan_ses):
    argumanlar = ["-y", "-i", video]
    for dosya, _ in sesler:
        argumanlar += ["-i", dosya]
    for dosya, _, _ in altyazilar:
        argumanlar += ["-i", dosya]

    argumanlar += ["-map", "0:v:0"]
    for sira in range(len(sesler)):
        argumanlar += ["-map", "%d:a:0" % (sira + 1)]
    for sira in range(len(altyazilar)):
        argumanlar += ["-map", "%d:s:0" % (len(sesler) + sira + 1)]

    for sira, (_, dil) in enumerate(sesler):
        argumanlar += ["-metadata:s:a:%d" % sira, "language=" + (dil or "und")]
        argumanlar += ["-disposition:a:%d" % sira, "default" if dil == varsayilan_ses else "0"]
    for sira, (_, dil, zorla) in enumerate(altyazilar):
        argumanlar += ["-metadata:s:s:%d" % sira, "language=" + (dil or "und")]
        argumanlar += ["-disposition:s:%d" % sira, "forced" if zorla else "0"]

    argumanlar += ["-c", "copy", "-f", "matroska", cikti]
    kod, metin = _ffmpeg(ffmpeg_yolu, argumanlar)
    return kod == 0 and os.path.exists(cikti), metin


def _altyazi(ffmpeg_yolu, kaynak, hedef):
    kod, _ = _ffmpeg(ffmpeg_yolu, ["-y", "-i", kaynak, "-f", "srt", hedef])
    return kod == 0 and os.path.exists(hedef)


def _kaynak_tazele(argumanlar, basliklar):
    # MPD ve lisans her zaman yeniden çözülür; tazeleme patlarsa kayıttaki değerlere düşülür
    kimlik = argumanlar.get("kimlik") or ""
    hd = (argumanlar.get("hd") or "0") == "1"
    if not kimlik:
        return {
            "mpd": argumanlar.get("mpd") or "",
            "lisans": argumanlar.get("lisans") or "",
            "pssh": argumanlar.get("pssh") or "",
            "altyazilar": [],
            "sesler": [],
            "musteri": "",
            "zarf": "",
            "kidler": "",
            "hd": hd,
            "baslik": kimlik,
        }
    try:
        return prime.kaynak_coz(
            {
                "cerez": argumanlar.get("cerez") or "",
                "ua": argumanlar.get("ua") or "",
                "cihaz": argumanlar.get("cihaz") or "",
                "tur": argumanlar.get("tur") or "",
            },
            kimlik,
            argumanlar.get("tur") or "",
            hd,
        )
    except Exception:
        if not (argumanlar.get("mpd") and argumanlar.get("pssh")):
            raise
        return {
            "mpd": argumanlar.get("mpd") or "",
            "lisans": argumanlar.get("lisans") or "",
            "pssh": argumanlar.get("pssh") or "",
            "sesler": [],
            "altyazilar": [],
            "musteri": "",
            "zarf": "",
            "kidler": "",
            "hd": hd,
            "baslik": kimlik,
        }


def indir(yazici, bayrak, argumanlar):
    cdm_yolu = argumanlar.get("cdm") or ""
    ffmpeg_yolu = argumanlar.get("ffmpeg") or ""
    gecici = argumanlar.get("gecici") or ""
    hedef = argumanlar.get("hedef") or ""
    yukseklik = int(argumanlar.get("yukseklik") or 480)
    istenen_ses = [d for d in (argumanlar.get("sesler") or "").split(",") if d]
    istenen_alt = [d for d in (argumanlar.get("altyazilar") or "").split(",") if d]
    varsayilan_ses = argumanlar.get("varsayilan_ses") or "tr"
    eszamanli = max(1, min(8, int(argumanlar.get("eszamanli") or 5)))

    if not ffmpeg_yolu or not gecici or not hedef:
        olay(yazici, "hata", mesaj="Eksik argüman")
        return

    basliklar = {
        "User-Agent": argumanlar.get("ua") or "Mozilla/5.0",
        "Cookie": argumanlar.get("cerez") or "",
        "Origin": "https://www.primevideo.com",
        "Referer": "https://www.primevideo.com/",
    }

    oturum = requests.Session()

    # 1) Kaynak tazelenir
    try:
        kaynak = _kaynak_tazele(argumanlar, basliklar)
    except Exception as hata:
        olay(yazici, "hata", mesaj="Kaynak çözülemedi: %s" % hata)
        return

    mpd = kaynak.get("mpd") or ""
    lisans = kaynak.get("lisans") or ""
    pssh = kaynak.get("pssh") or ""

    # 2) Manifest
    try:
        yanit = oturum.get(mpd, headers=basliklar, timeout=ZAMAN_ASIMI)
        yanit.raise_for_status()
        kanallar, sure, sifreli = _coz(yanit.text, mpd)
    except Exception as hata:
        olay(yazici, "hata", mesaj="Manifest okunamadı: %s" % hata)
        return

    videolar = [k for k in kanallar if k["tur"] == "video"]
    if not videolar:
        olay(yazici, "hata", mesaj="Video parçası yok")
        return

    # 3) Parça seçimi: kalite tavanına en yakın
    uygun = [k for k in videolar if k["yukseklik"] <= yukseklik] or videolar
    uygun.sort(key=lambda k: (k["yukseklik"], k["bant"]))
    video = uygun[-1]

    sesler = []
    for kanal in kanallar:
        if kanal["tur"] != "ses":
            continue
        if istenen_ses and not any(kanal["dil"].startswith(d) for d in istenen_ses):
            continue
        sesler.append(kanal)
    if not sesler:
        sesler = [k for k in kanallar if k["tur"] == "ses"][:1]
    sesler = sesler[:6]

    altyazilar = [
        k for k in kanallar
        if k["tur"] == "altyazi" and (not istenen_alt or any(k["dil"].startswith(d) for d in istenen_alt))
    ][:8]

    # 4) Anahtarlar
    anahtar_haritasi = {}
    if sifreli:
        if not lisans or not pssh or not cdm_yolu:
            olay(yazici, "hata", mesaj="Şifreli içerik ama lisans bilgisi eksik")
            return
        try:
            anahtar_haritasi = _anahtarlar(argumanlar, kaynak)
        except Exception as hata:
            olay(yazici, "hata", mesaj="Lisans alınamadı: %s" % hata)
            return
        if not anahtar_haritasi:
            olay(yazici, "hata", mesaj="Lisans anahtar döndürmedi")
            return

    # 5) Boyut tahmini
    toplam_bant = video["bant"] + sum(k["bant"] for k in sesler)
    tahmin = int(toplam_bant / 8 * sure) if sure > 0 else 0
    olay(yazici, "boyut", bayt=tahmin)

    # 6) Segment indirme
    os.makedirs(gecici, exist_ok=True)
    isler = []
    for sira, kanal in enumerate([video] + sesler):
        klasor = os.path.join(gecici, "k%d" % sira)
        os.makedirs(klasor, exist_ok=True)
        parcalar = []
        if kanal["baslat"]:
            yol = os.path.join(klasor, "00000.init")
            isler.append((kanal["baslat"], yol))
            parcalar.append(yol)
        for numara, adres in enumerate(kanal["parcalar"]):
            yol = os.path.join(klasor, "%05d.m4s" % (numara + 1))
            isler.append((adres, yol))
            parcalar.append(yol)
        kanal["yerel"] = parcalar

    toplam_parca = max(1, len(isler))
    sayac = [0]
    kilit = threading.Lock()
    biten = [0]

    def isle(ikili):
        adres, yol = ikili
        _parca_indir(oturum, adres, yol, basliklar, bayrak, kilit, sayac)
        with kilit:
            biten[0] += 1
            yuzde = int(biten[0] * 85 / toplam_parca)
        olay(yazici, "ilerleme", yuzde=yuzde)

    try:
        with ThreadPoolExecutor(max_workers=eszamanli) as havuz:
            list(havuz.map(isle, isler))
    except RuntimeError as hata:
        olay(yazici, "hata", mesaj=str(hata))
        return

    if bayrak.durduruldu():
        olay(yazici, "hata", mesaj="iptal")
        return

    olay(yazici, "ilerleme", yuzde=88)

    # 7) Çözme ve birleştirme
    cozulen = []
    for sira, kanal in enumerate([video] + sesler):
        anahtar = anahtar_haritasi.get(kanal["kid"], "")
        if sifreli and not anahtar:
            olay(yazici, "hata", mesaj="Parçanın anahtarı yok (kid: %s)" % (kanal["kid"] or "-"))
            return
        cikti = os.path.join(gecici, "c%d.mp4" % sira)
        tamam, metin = _birlestir(
            ffmpeg_yolu, kanal["yerel"], cikti, list(anahtar_haritasi.values())
        )
        if not tamam:
            olay(yazici, "hata", mesaj="Çözme başarısız (parça %d): %s" % (sira, metin[-300:]))
            return
        cozulen.append(cikti)

    olay(yazici, "ilerleme", yuzde=92)

    # 8) Altyazılar: MPD kanalları ve PRS URL'leri birlikte
    adresler = {}
    for alt in kaynak.get("altyazilar") or []:
        dil = (alt.get("dil") or "")[:2]
        if dil and dil not in adresler:
            adresler[dil] = alt.get("url") or ""

    alt_dosyalar = []
    sira = 0
    for kanal in altyazilar:
        dil = kanal["dil"][:2]
        adres = adresler.get(dil) or (kanal["parcalar"][0] if kanal["parcalar"] else "")
        if not adres:
            continue
        ham = os.path.join(gecici, "a%d.ttml" % sira)
        try:
            yanit = oturum.get(adres, headers=basliklar, timeout=ZAMAN_ASIMI)
            yanit.raise_for_status()
            with open(ham, "wb") as dosya:
                dosya.write(yanit.content)
        except Exception:
            sira += 1
            continue
        srt = os.path.join(gecici, "a%d.srt" % sira)
        if _altyazi(ffmpeg_yolu, ham, srt):
            alt_dosyalar.append((srt, kanal["dil"], kanal["zorla"]))
        sira += 1

    # 9) Muxing
    ses_dosyalar = [(cozulen[sira + 1], sesler[sira]["dil"]) for sira in range(len(sesler))]
    tamam, metin = _muxle(
        ffmpeg_yolu, cozulen[0], ses_dosyalar, alt_dosyalar, hedef, varsayilan_ses
    )
    if not tamam:
        olay(yazici, "hata", mesaj="Birleştirme başarısız: %s" % metin[-300:])
        return

    olay(yazici, "ilerleme", yuzde=100)
    olay(yazici, "bitti", veri={
        "boyut": os.path.getsize(hedef),
        "ses": len(ses_dosyalar),
        "altyazi": len(alt_dosyalar),
    })


def run(yazici, bayrak, argumanlar_json):
    """Kotlin tarafından çağrılan giriş noktası."""
    try:
        argumanlar = json.loads(argumanlar_json or "{}")
    except Exception:
        olay(yazici, "hata", mesaj="Argüman okunamadı")
        return

    if (argumanlar.get("gorev") or "") == "indir":
        try:
            indir(yazici, bayrak, argumanlar)
        except Exception as hata:
            olay(yazici, "hata", mesaj="Beklenmeyen hata: %s" % hata)
    else:
        olay(yazici, "hata", mesaj="Bilinmeyen görev")
