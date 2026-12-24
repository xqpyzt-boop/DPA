#!/usr/bin/env python3
"""يجمع نظام البيع كله، ومعه الخط، في ملف HTML واحد يعمل بلا إنترنت.

pip install fonttools
python3 scripts/build_pos.py الناتج.html [مجلد خط IBM Plex Sans Arabic]

بلا مجلد ينزّل الخط من مستودع Google Fonts، ويتحقق من بصمة كل ملف.
"""
import base64
import hashlib
import io
import pathlib
import re
import sys
import urllib.request

from fontTools import subset

ROOT = pathlib.Path(__file__).resolve().parent.parent
SOURCE = ROOT / "pos"
MODULES = ["core", "sheet", "data", "store", "ui", "scanner", "views"]  # كل ملف بعد ما يعتمد عليه

# النسخة نفسها التي يستعملها التطبيق في app/build.gradle.kts
FONT_SOURCE = "https://raw.githubusercontent.com/google/fonts/702964cf46bd1bf33d0745d24bbaac33edf8b8af/ofl/ibmplexsansarabic"
FONT_LICENSE = ROOT / "app/src/main/assets/licenses/1-ibm-plex-sans-arabic.txt"
FONT_NAME = "Pharmacy Arabic"  # ترخيص الخط يشترط اسماً آخر لأي نسخة معدّلة، ومنها المصغّرة
FONTS = {
    400: ("Regular", "e779068718b9801b809605b2bf3067121cce524c"),
    600: ("SemiBold", "f7a7fc87747a9ddabb3557d4a3f4140a7a1460b0"),
    700: ("Bold", "211ff62d8d1778bff69a1b3a906b2ad1686564bc"),
}
# حروف العربية والكردية والفارسية، واللاتينية، والأرقام، وعلامات الترقيم
LETTERS = (
    "20-7E,A0,AB,B0,B1,B7,BB,D7,60C,61B,61F,621-63A,640-655,660-66D,670,671,67E,686,695,698,6A4,6A9,6AF,6B5,"
    "6BE,6C0-6C3,6C6,6CC,6CE,6D4,6D5,6F0-6F9,2013,2014,2018,2019,201C,201D,2022,2026,2039,203A,2212"
)


def font_face(weight, folder):
    style, fingerprint = FONTS[weight]
    name = f"IBMPlexSansArabic-{style}.ttf"
    data = (folder / name).read_bytes() if folder else urllib.request.urlopen(f"{FONT_SOURCE}/{name}", timeout=60).read()
    if hashlib.sha1(b"blob %d\0" % len(data) + data).hexdigest() != fingerprint:
        sys.exit(f"بصمة {name} لا تطابق النسخة المعتمدة")
    options = subset.Options(flavor="woff", name_IDs=["*"], notdef_outline=True)
    options.drop_tables += ["meta"]
    font = subset.load_font(io.BytesIO(data), options)
    subsetter = subset.Subsetter(options)
    subsetter.populate(unicodes=subset.parse_unicodes(LETTERS))
    subsetter.subset(font)
    names = {1: FONT_NAME, 2: style, 3: f"{FONT_NAME} {style} subset", 4: f"{FONT_NAME} {style}", 6: f"PharmacyArabic-{style}"}
    for record in font["name"].names:
        if record.nameID in names:
            record.string = names[record.nameID]
    small = io.BytesIO()
    subset.save_font(font, small, options)
    encoded = base64.b64encode(small.getvalue()).decode()
    return (
        f"@font-face{{font-family:'{FONT_NAME}';font-weight:{weight};font-display:swap;"
        f"src:url(data:font/woff;base64,{encoded}) format('woff')}}\n"
    )


def imports(code):
    """import { a } from './core.js'  ←  const { a } = core_js"""
    code = re.sub(r"^import \* as (\w+) from '\./(\w+)\.js'$", r"const \1 = \2_js", code, flags=re.M)
    return re.sub(r"^import (\{[^}]*\}) from '\./(\w+)\.js'$", r"const \1 = \2_js", code, flags=re.M)


def module(name):
    code = (SOURCE / f"{name}.js").read_text(encoding="utf-8")
    exported = re.findall(r"^export (?:async )?(?:const|function|class) ([\w$]+)", code, flags=re.M)
    code = imports(re.sub(r"^export ", "", code, flags=re.M))
    return f"// ————— {name}.js —————\nconst {name}_js = (() => {{\n{code}\nreturn {{ {', '.join(exported)} }}\n}})()\n"


def build(fonts):
    page = (SOURCE / "index.html").read_text(encoding="utf-8")
    app = imports((SOURCE / "app.js").read_text(encoding="utf-8"))
    script = "\n".join([module(name) for name in MODULES] + ["// ————— app.js —————", app])
    leftover = re.findall(r"^(?:import|export) .*", script, flags=re.M)
    if leftover:
        sys.exit(f"أسطر لم تُحوَّل: {leftover}")
    script = script.replace("</script", "<\\/script")
    license_text = FONT_LICENSE.read_text(encoding="utf-8").replace("*/", "* /")
    faces = f"/*\n{license_text}*/\n" + "".join(font_face(weight, fonts) for weight in FONTS)
    style = (SOURCE / "style.css").read_text(encoding="utf-8")
    parts = {
        '<link rel="stylesheet" href="style.css">': f"<style>\n{faces}</style>\n<style>\n{style}</style>",
        '<script type="module" src="app.js"></script>': f'<script type="module">\n{script}</script>',
    }
    for mark, content in parts.items():
        if page.count(mark) != 1:
            sys.exit(f"لم نجد {mark} في index.html")
        page = page.replace(mark, content)
    return page


if __name__ == "__main__":
    target = pathlib.Path(sys.argv[1])
    folder = pathlib.Path(sys.argv[2]) if len(sys.argv) > 2 else None
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(build(folder), encoding="utf-8")
    print(f"{target}: {target.stat().st_size / 1024:.0f} KB")
