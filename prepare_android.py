#!/usr/bin/env python3
"""Se ejecuta después de `npx cap add android`: copia los plugins, registra todo y ajusta el manifiesto."""
import json, os, re, shutil, sys

cfg = json.load(open('capacitor.config.json'))
pkg = cfg['appId']
root = 'android/app/src/main'
jdir = os.path.join(root, 'java', *pkg.split('.'))
os.makedirs(jdir, exist_ok=True)

# 1) web
os.makedirs('www', exist_ok=True)
shutil.copy('index.html', 'www/index.html')

# 2) plugins (con el package real del proyecto)
for f in ['MediaLibraryPlugin.java', 'AudioKeepAliveService.java', 'AudioKeepAlivePlugin.java']:
    src = open(f, encoding='utf-8').read().replace('__PACKAGE__', pkg)
    open(os.path.join(jdir, f), 'w', encoding='utf-8').write(src)

# 3) MainActivity
open(os.path.join(jdir, 'MainActivity.java'), 'w', encoding='utf-8').write(f'''package {pkg};

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {{
    @Override
    public void onCreate(Bundle savedInstanceState) {{
        registerPlugin(MediaLibraryPlugin.class);
        registerPlugin(AudioKeepAlivePlugin.class);
        super.onCreate(savedInstanceState);
    }}
}}
''')

# 4) AndroidManifest: permisos + servicio
mp = os.path.join(root, 'AndroidManifest.xml')
m = open(mp, encoding='utf-8').read()
perms = '''    <uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" />
    <uses-permission android:name="android.permission.READ_MEDIA_AUDIO" />
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />
'''
if 'READ_MEDIA_AUDIO' not in m:
    m = m.replace('</manifest>', perms + '</manifest>')
svc = '        <service android:name=".AudioKeepAliveService" android:exported="false" android:foregroundServiceType="mediaPlayback" />\n'
if 'AudioKeepAliveService' not in m:
    m = m.replace('</application>', svc + '    </application>')
open(mp, 'w', encoding='utf-8').write(m)
# 5) ícono de la app (icons.zip trae los mipmap ya generados)
if os.path.exists('icons.zip'):
    import zipfile
    resd = os.path.join(root, 'res')
    zipfile.ZipFile('icons.zip').extractall(resd)
    vd = os.path.join(resd, 'values'); os.makedirs(vd, exist_ok=True)
    open(os.path.join(vd, 'ic_launcher_background.xml'), 'w', encoding='utf-8').write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_background">#2A1640</color>\n</resources>\n')
    print('Ícono instalado')
print('Proyecto Android preparado para', pkg)
