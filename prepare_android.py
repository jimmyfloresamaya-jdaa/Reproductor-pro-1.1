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
for f in ['MediaLibraryPlugin.java', 'AudioKeepAliveService.java', 'AudioKeepAlivePlugin.java', 'BluetoothAutoReceiver.java']:
    src = open(f, encoding='utf-8').read().replace('__PACKAGE__', pkg)
    open(os.path.join(jdir, f), 'w', encoding='utf-8').write(src)

# 2b) widget de pantalla de inicio
if os.path.isdir('widget'):
    w = open('widget/PlayerWidget.java', encoding='utf-8').read().replace('__PACKAGE__', pkg)
    open(os.path.join(jdir, 'PlayerWidget.java'), 'w', encoding='utf-8').write(w)
    for sub, fn in [('layout', 'widget_player.xml'), ('drawable', 'widget_bg.xml'), ('xml', 'reproductor_widget.xml')]:
        d = os.path.join(root, 'res', sub); os.makedirs(d, exist_ok=True)
        shutil.copy(os.path.join('widget', fn), os.path.join(d, fn))
    print('Widget instalado')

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
    <uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
    <uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />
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
rcv = '        <receiver android:name=".BluetoothAutoReceiver" android:exported="true"><intent-filter><action android:name="android.bluetooth.device.action.ACL_CONNECTED" /></intent-filter></receiver>\n'
wdg = '        <receiver android:name=".PlayerWidget" android:exported="true"><intent-filter><action android:name="android.appwidget.action.APPWIDGET_UPDATE" /></intent-filter><meta-data android:name="android.appwidget.provider" android:resource="@xml/reproductor_widget" /></receiver>\n'
if os.path.isdir('widget') and 'PlayerWidget' not in m:
    m = m.replace('</application>', wdg + '    </application>')
if 'BluetoothAutoReceiver' not in m:
    m = m.replace('</application>', rcv + '    </application>')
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

# 6) firma fija + número de versión (para que cada APK nueva se instale SOBRE la anterior sin borrar los datos)
gp = os.path.join('android', 'app', 'build.gradle')
if os.path.exists(gp) and os.path.exists('reproductor.keystore'):
    g = open(gp, encoding='utf-8').read()
    if 'signingConfigs.fixed' not in g:
        sign = """android {
    signingConfigs {
        fixed {
            storeFile file('../../reproductor.keystore')
            storePassword 'reproductor-pass'
            keyAlias 'reproductor'
            keyPassword 'reproductor-pass'
        }
    }
"""
        g = g.replace('android {', sign, 1)
        if re.search(r'buildTypes\s*\{', g):
            g = re.sub(r'buildTypes\s*\{', 'buildTypes {\n        debug { signingConfig signingConfigs.fixed }', g, count=1)
            g = re.sub(r'(release\s*\{)', r'\1\n            signingConfig signingConfigs.fixed', g, count=1)
    code = int(os.environ.get('VERSION_CODE', '1') or 1)
    g = re.sub(r'versionCode\s+\d+', 'versionCode %d' % code, g)
    g = re.sub(r'versionName\s+"[^"]*"', 'versionName "1.%d"' % code, g)
    open(gp, 'w', encoding='utf-8').write(g)
    print('Firma fija y versión', code)
print('Proyecto Android preparado para', pkg)
