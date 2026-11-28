"""Turns the Winlator source into the single-screen "The Forest" app.
Usage: python3 patch.py <winlator_source_root>"""
import os, re, shutil, sys

root = sys.argv[1] if len(sys.argv) > 1 else "."
here = os.path.dirname(os.path.abspath(__file__))
main = os.path.join(root, "app", "src", "main")

def read(p):
    with open(p, encoding="utf-8") as f: return f.read()
def write(p, s):
    with open(p, "w", encoding="utf-8") as f: f.write(s)

# 1) new launcher activity + music
java_dir = os.path.join(main, "java", "com", "winlator")
raw_dir = os.path.join(main, "res", "raw")
os.makedirs(raw_dir, exist_ok=True)
shutil.copy(os.path.join(here, "overlay", "ForestActivity.java"), java_dir)
shutil.copy(os.path.join(here, "overlay", "forest_theme.ogg"), raw_dir)

# 2) root fs installer must accept any AppCompatActivity
p = os.path.join(java_dir, "xenvironment", "RootFSInstaller.java")
s = read(p)
s = s.replace("install(final MainActivity activity)", "install(final AppCompatActivity activity)")
s = s.replace("installIfNeeded(final MainActivity activity)", "installIfNeeded(final AppCompatActivity activity)")
if "import androidx.appcompat.app.AppCompatActivity;" not in s:
    s = s.replace("import android.content.Context;", "import android.content.Context;\n\nimport androidx.appcompat.app.AppCompatActivity;", 1)
write(p, s)

# 3) manifest: ForestActivity becomes the only launcher
p = os.path.join(main, "AndroidManifest.xml")
s = read(p)
m = re.search(r'<activity\s+android:name="com\.winlator\.MainActivity".*?</activity>', s, re.S)
assert m, "MainActivity block not found in manifest"
block = m.group(0)
block = re.sub(r'<intent-filter>.*?</intent-filter>', '', block, flags=re.S)
block = block.replace('android:exported="true"', 'android:exported="false"')
forest = '''<activity android:name="com.winlator.ForestActivity"
            android:theme="@style/AppThemeFullscreenDark"
            android:exported="true"
            android:screenOrientation="sensorLandscape"
            android:configChanges="keyboard|keyboardHidden|orientation|screenSize|screenLayout|smallestScreenSize|density|navigation">
            <intent-filter>
                <action android:name="android.intent.action.MAIN"/>
                <category android:name="android.intent.category.LAUNCHER"/>
            </intent-filter>
        </activity>

        '''
s = s.replace(m.group(0), forest + block)
write(p, s)

# 4) app name
for dirpath, _, files in os.walk(os.path.join(main, "res")):
    for f in files:
        if f == "strings.xml":
            fp = os.path.join(dirpath, f)
            t = read(fp)
            t2 = re.sub(r'(<string name="app_name">)[^<]*(</string>)', r'\1The Forest\2', t)
            if t2 != t: write(fp, t2)
print("patched OK")
