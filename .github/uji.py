"""Uji singkat di emulator: pasang APK, catat satu pengeluaran, tutup paksa, pastikan catatannya masih ada."""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = 'id.benkemad.bukukas'
os.makedirs('layar', exist_ok=True)


def adb(*a, **k):
    return subprocess.run(['adb', *a], capture_output=True, timeout=90, **k).stdout


def nodes():
    adb('shell', 'uiautomator', 'dump', '/sdcard/ui.xml')
    raw = adb('exec-out', 'cat', '/sdcard/ui.xml')
    try:
        root = ET.fromstring(raw)
    except ET.ParseError:
        return []
    out = []
    for n in root.iter('node'):
        text = (n.get('text') or n.get('content-desc') or '').replace('\u00a0', ' ').strip()
        box = [int(x) for x in re.findall(r'-?\d+', n.get('bounds', ''))]
        if text and len(box) == 4:
            out.append((text, box))
    return out


def shot(name):
    with open(f'layar/{name}.png', 'wb') as f:
        f.write(adb('exec-out', 'screencap', '-p'))


def fail(msg):
    shot('gagal')
    print('::error::' + msg + ' | terlihat: ' + ' / '.join(t for t, _ in nodes())[:700])
    crash = adb('logcat', '-d', '-b', 'crash').decode(errors='replace')[-1500:]
    log = adb('logcat', '-d', '-s', 'BukuKas', 'chromium', 'AndroidRuntime').decode(errors='replace')[-1500:]
    print('::error::' + (crash + log).replace('%', '%25').replace('\n', '%0A'))
    sys.exit(1)


def wait(pattern, what, tries=15):
    for _ in range(tries):
        for text, box in nodes():
            if re.fullmatch(pattern, text):
                return box
        time.sleep(2)
    fail(f'{what} tidak muncul')


def tap(pattern, what):
    x1, y1, x2, y2 = wait(pattern, what)
    adb('shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(1)


def start():
    adb('shell', 'am', 'start', '-W', '-n', f'{PKG}/.MainActivity')


res = subprocess.run(['adb', 'install', '-r', sys.argv[1]], capture_output=True, text=True)
if 'Success' not in res.stdout:
    print('::error::Pemasangan gagal: ' + (res.stdout + res.stderr).replace('\n', ' '))
    sys.exit(1)
start()
wait('Saldo sekarang', 'Beranda')
shot('1-beranda-kosong')
tap('Catat', 'Tombol Catat')
tap('2', 'Angka 2')
tap('5', 'Angka 5')
tap('000', 'Angka 000')
tap('Makan', 'Kategori Makan')
shot('2-catat')
tap('Simpan pengeluaran', 'Tombol simpan')
wait(r'−Rp 25\.000', 'Catatan 25.000')
shot('3-tersimpan')
adb('shell', 'am', 'force-stop', PKG)
time.sleep(2)
start()
wait(r'−Rp 25\.000', 'Catatan setelah aplikasi ditutup')
tap('Rekap', 'Menu Rekap')
wait('Paling banyak keluar buat Makan', 'Judul rekap')
shot('4-rekap')
tap('Atur', 'Menu Atur')
wait('Saldo awal', 'Menu Atur')
shot('5-atur')
tap('Transaksi', 'Menu bawah di layar Atur')
wait('1 catatan, .*', 'Daftar transaksi')
adb('shell', 'input', 'keyevent', 'BACK')
wait('Saldo sekarang', 'Beranda setelah tombol kembali')
adb('shell', 'cmd', 'uimode', 'night', 'yes')
time.sleep(4)
wait('Saldo sekarang', 'Beranda mode gelap')
shot('6-gelap')
perms = adb('shell', 'dumpsys', 'package', PKG).decode(errors='replace')
if 'android.permission.INTERNET' in perms:
    fail('Aplikasi punya izin internet')
print('::notice::Uji lulus: terpasang, simpan, tutup paksa, rekap, tombol kembali, mode gelap, tanpa izin internet.')
