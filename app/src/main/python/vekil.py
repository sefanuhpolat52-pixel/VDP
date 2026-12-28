# Yerel lisans vekili: 127.0.0.1 üzerinde dinler, isteği çerezle Prime'a iletir
# Oynatıcı lisans adresi olarak burayı verir; çerez başlığı böylece eklenir
import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

import requests

ZAMAN_ASIMI = 20
BASLANGIC_PORT = 8791

_oturum = requests.Session()
_cerez = ""
_ua = "Mozilla/5.0"


def olay(yazici, tur, **alanlar):
    alanlar["tur"] = tur
    yazici.yaz(json.dumps(alanlar, ensure_ascii=False))


class Isleyici(BaseHTTPRequestHandler):

    def log_message(self, bicim, *argumanlar):
        # Konsol gürültüsü istemiyoruz
        return

    def _basliklar(self):
        return {
            "User-Agent": _ua,
            "Cookie": _cerez,
            "Content-Type": "application/octet-stream",
            "Accept": "*/*",
        }

    def do_GET(self):
        if self.path.startswith("/saglik"):
            self.send_response(200)
            self.send_header("Content-Length", "2")
            self.end_headers()
            self.wfile.write(b"ok")
            return
        self.send_response(404)
        self.end_headers()

    def do_POST(self):
        uzunluk = int(self.headers.get("Content-Length") or 0)
        govde = self.rfile.read(uzunluk) if uzunluk else b""

        parca = urlparse(self.path)
        hedef = (parse_qs(parca.query).get("hedef") or [""])[0]
        if not hedef.startswith("http"):
            self.send_response(400)
            self.end_headers()
            return

        try:
            yanit = _oturum.post(
                hedef,
                data=govde,
                headers=self._basliklar(),
                timeout=ZAMAN_ASIMI,
            )
        except Exception as hata:
            self.send_response(502)
            govde = str(hata).encode("utf-8")
            self.send_header("Content-Length", str(len(govde)))
            self.end_headers()
            self.wfile.write(govde)
            return

        icerik = yanit.content or b""
        self.send_response(yanit.status_code)
        self.send_header("Content-Type", "application/octet-stream")
        self.send_header("Content-Length", str(len(icerik)))
        self.end_headers()
        self.wfile.write(icerik)


def _sunucu(baslangic):
    # Port doluysa sıradakini dene
    for port in range(baslangic, baslangic + 20):
        try:
            return ThreadingHTTPServer(("127.0.0.1", port), Isleyici), port
        except OSError:
            continue
    raise RuntimeError("Boş port bulunamadı")


def basla(yazici, bayrak, argumanlar):
    global _cerez, _ua
    _cerez = argumanlar.get("cerez") or ""
    _ua = argumanlar.get("ua") or "Mozilla/5.0"

    try:
        sunucu, port = _sunucu(BASLANGIC_PORT)
    except Exception as hata:
        olay(yazici, "hata", mesaj=str(hata))
        return

    sunucu.timeout = 0.4
    olay(yazici, "hazir", port=port)

    # Durdurulana kadar istekleri tek tek işle
    while not bayrak.durduruldu():
        sunucu.handle_request()

    try:
        sunucu.server_close()
    except Exception:
        pass
    olay(yazici, "bitti", veri={"port": port})


def run(yazici, bayrak, argumanlar_json):
    """Kotlin tarafından çağrılan giriş noktası."""
    try:
        argumanlar = json.loads(argumanlar_json or "{}")
    except Exception:
        olay(yazici, "hata", mesaj="Argüman okunamadı")
        return

    if (argumanlar.get("gorev") or "") == "basla":
        try:
            basla(yazici, bayrak, argumanlar)
        except Exception as hata:
            olay(yazici, "hata", mesaj="Vekil hatası: %s" % hata)
    else:
        olay(yazici, "hata", mesaj="Bilinmeyen görev")
