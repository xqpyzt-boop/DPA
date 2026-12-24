#!/usr/bin/env python3
"""يجرّب نظام البيع في متصفح حقيقي كما يستعمله الصيدلي، ويحاكي قارئ الباركود بسرعته الحقيقية.

python3 scripts/try_pos.py الملف.html [مجلد اللقطات]
"""
import io
import json
import pathlib
import subprocess
import sys
import time

from playwright.sync_api import sync_playwright

PAGE = pathlib.Path(sys.argv[1]).resolve().as_uri()
OUT = pathlib.Path(sys.argv[2]) if len(sys.argv) > 2 else None
TESTS = pathlib.Path(__file__).resolve().parent.parent / "pos" / "test"
PARACETAMOL, AMOXICILLIN, SYRUP, AMLODIPINE, STATIN = (f"20000000100{n}" for n in ("14", "38", "45", "52", "69"))


class Till:
    def __init__(self, page):
        self.page = page
        self.errors = []
        self.count = 0
        self.keys = page.context.new_cdp_session(page)
        page.on("pageerror", lambda e: self.errors.append(str(e)))

    def open(self):
        self.page.goto(PAGE)
        self.page.wait_for_selector("[data-ready]", state="attached", timeout=8000)

    def scan(self, code):
        """القارئ يرسل حرفاً كل 4 ميلي ثانية ثم Enter. نرسل مع كل حرف وقته كما يفعل نظام التشغيل، فلا يؤثر بطء الجهاز."""
        start = time.time()
        for index, char in enumerate([*code, "\r"]):
            key = {
                "key": "Enter" if char == "\r" else char,
                "code": "Enter" if char == "\r" else f"Digit{char}" if char.isdigit() else f"Key{char.upper()}",
                "windowsVirtualKeyCode": ord(char.upper()),
                "modifiers": 8 if char.isupper() else 0,
                "timestamp": start + index * 0.004,
            }
            self.keys.send("Input.dispatchKeyEvent", {"type": "keyDown", "text": char, **key})
            self.keys.send("Input.dispatchKeyEvent", {"type": "keyUp", **key})
        self.page.wait_for_timeout(200)

    def click(self, text, inside="body"):
        self.page.locator(f"{inside} button:visible, {inside} label.button:visible").filter(has_text=text).first.click()
        self.page.wait_for_timeout(120)

    def total(self):
        return int(self.page.inner_text("#total").replace(",", ""))

    def toast(self):
        return self.page.inner_text("#toast")

    def shot(self, name):
        if OUT:
            self.count += 1
            self.page.wait_for_timeout(750)
            self.page.screenshot(path=str(OUT / f"{self.count:02d}-{name}.png"))


def selling(till):
    page = till.page
    till.shot("sale-empty")
    till.scan(PARACETAMOL)
    till.scan(AMOXICILLIN)
    till.scan(PARACETAMOL)
    assert page.locator(".lines li").count() == 2
    assert till.total() == 8000
    # المؤشر في حقل المبلغ والقارئ يمسح: الحقل يبقى كما هو ويُضاف الدواء
    page.fill("#paid", "10,000")
    page.focus("#paid")
    till.scan(AMLODIPINE)
    assert till.total() == 12000, till.total()
    assert page.input_value("#paid") == "10,000"
    assert "ينقص" in page.inner_text("#change")
    # شريط بدل العلبة، ثم خصم
    page.locator(".lines li").nth(2).get_by_text("شريط", exact=True).click()
    assert till.total() == 9500
    page.fill("#discount", "10")
    till.click("%", "#pay")
    assert till.total() == 8500, till.total()
    assert "1,500" in page.inner_text("#change")
    till.shot("sale")
    # البحث بأول حرفين
    page.fill("#scan", "ام")
    page.wait_for_timeout(100)
    names = page.locator("#suggest b").all_inner_texts()
    assert any("أملوديبين" in n for n in names) and any("أموكسيسيلين" in n for n in names), names
    till.shot("suggestions")
    page.fill("#scan", "")
    # انقطعت الكهرباء
    till.open()
    assert till.total() == 8500 and page.locator(".lines li").count() == 3
    page.fill("#paid", "10000")
    page.evaluate("window.print = () => { window.printed = document.querySelector('#paper').innerText }")
    page.keyboard.press("F9")
    page.wait_for_timeout(300)
    paper = page.evaluate("window.printed")
    assert "8,500" in paper and "1,500" in paper and "شريط واحد" in paper, paper
    assert "تم البيع" in till.toast()
    assert page.locator(".lines li").count() == 0


def limits(till):
    page = till.page
    # أكثر من الموجود، ومنتهي الصلاحية، وعلبة منتهية ممسوحة برمز DataMatrix
    page.fill("#scan", "لوسارتان")
    page.keyboard.press("Enter")
    page.locator(".stepper input").fill("9")
    page.locator(".stepper input").press("Enter")
    page.wait_for_timeout(150)
    assert "الموجود" in till.toast(), till.toast()
    assert page.input_value(".stepper input") == "1"
    till.click("إفراغ")
    till.scan(f"010{PARACETAMOL}1720013110LOT")
    assert "انتهت صلاحيتها 2020-01-31" in till.toast(), till.toast()
    page.fill("#scan", "حديد")
    assert page.locator("#suggest button").first.is_disabled()
    page.fill("#scan", "")


def unknown(till):
    page = till.page
    till.scan("6281007043216")
    assert "باركود غير معروف" in page.inner_text("#dialog")
    till.shot("unknown")
    till.click("إضافة دواء جديد")
    page.fill("#itemForm [name=name]", "بنادول إكسترا")
    page.fill("#itemForm [name=price]", "2,500")
    page.fill("#itemForm [name=strips]", "٢")
    page.locator("#batches [name^=full]").fill("10")
    page.locator("#batches [name^=expiry]").fill("5/2028")
    page.locator("#batches [name^=cost]").fill("1750")
    till.shot("new-item")
    till.click("حفظ", "#dialog")
    assert till.total() == 2500
    assert "يبقى 10 علب" in page.inner_text(".lines")
    till.click("تعليق")
    assert till.total() == 0
    till.scan(PARACETAMOL)
    page.locator(".held button").first.click()
    page.wait_for_timeout(150)
    assert till.total() == 2500
    page.keyboard.press("F8")
    page.wait_for_timeout(200)
    page.locator(".held button").first.click()
    page.wait_for_timeout(150)
    assert till.total() == 1500
    till.click("إفراغ")


def scripts(till):
    page = till.page
    till.click("الوصفات", "nav")
    till.shot("scripts")
    page.locator("article").filter(has_text="يوسف كريم").get_by_text("ابدأ الصرف").click()
    till.scan(AMOXICILLIN)
    assert "التركيز مختلف" in page.inner_text("#dialog")
    till.shot("mismatch")
    till.click("لا تضفه")
    till.scan(STATIN)
    assert "ليس في الوصفة" in page.inner_text("#dialog")
    till.click("لا تضفه")
    till.scan(SYRUP)
    assert page.locator("#script li.ok").count() == 1
    page.fill("#scan", "باراسيتامول شراب")
    page.keyboard.press("Enter")
    page.wait_for_timeout(150)
    assert page.locator("#script li.ok").count() == 2
    till.shot("dispense")
    page.keyboard.press("F8")
    page.wait_for_timeout(250)
    till.click("الوصفات", "nav")
    assert page.locator("article").count() == 1
    assert "يوسف كريم" in page.inner_text(".rows")


def stock(till):
    page = till.page
    till.click("المخزن", "nav")
    till.shot("stock")
    till.click("ينتهي قريباً")
    assert 0 < page.locator("#stock tbody tr").count() < 6
    till.click("الكل")
    page.fill("#find", "اموكسسيلين")
    assert page.locator("#stock tbody tr").count() == 2
    page.fill("#find", "")
    # استلام بضاعة: الرمز يحمل تاريخ الانتهاء
    till.click("استلام بضاعة")
    till.scan(f"010{AMOXICILLIN}1728093010B7")
    assert page.input_value("#receiveForm [name=expiry]") == "09/2028"
    page.fill("#receiveForm [name=amount]", "20")
    till.shot("receive")
    till.click("إضافة إلى المخزن")
    assert "38 علبة" in till.toast() or "37 علبة" in till.toast(), till.toast()
    page.keyboard.press("Escape")
    # تعديل دواء بمسحه
    till.scan(AMLODIPINE)
    page.fill("#itemForm [name=price]", "4,250")
    till.click("حفظ", "#dialog")
    assert "4,250" in page.locator("#stock tr").filter(has_text="أملوديبين").inner_text()
    till.click("قائمة النواقص")
    assert "حديد وحمض الفوليك (30 حبة): نفد" in page.input_value("#shortText")
    page.keyboard.press("Escape")


def excel(till):
    page = till.page
    data = subprocess.run(["node", TESTS / "sample-xlsx.js"], capture_output=True, check=True).stdout
    till.click("استيراد من Excel")
    page.set_input_files("#dialog input[type=file]", {"name": "drugs.xlsx", "mimeType": "", "buffer": data})
    page.wait_for_selector("#importForm")
    assert page.eval_on_selector("[name=code]", "e => e.selectedOptions[0].text") == "الباركود"
    till.shot("import")
    till.click("استيراد", "#dialog footer")
    page.wait_for_timeout(200)
    assert "أُضيف دواءان" in till.toast(), till.toast()
    page.fill("#find", "6281234567890")
    assert "17 علبة" in page.inner_text("#stock"), page.inner_text("#stock")
    assert "وتُرك سطر واحد بلا اسم" in till.toast()
    page.fill("#find", "")
    with page.expect_download() as got:
        till.click("تصدير")
    try:
        import openpyxl
    except ImportError:
        return
    rows = list(openpyxl.load_workbook(io.BytesIO(pathlib.Path(got.value.path()).read_bytes())).active.iter_rows(values_only=True))
    assert rows[0][0] == "اسم الدواء" and any(r[2] == PARACETAMOL for r in rows), rows[:3]


def history(till):
    page = till.page
    till.click("المبيعات", "nav")
    till.shot("sales")
    page.locator("#invoices li").filter(has_text="أملوديبين").first.click()
    page.wait_for_timeout(100)
    till.shot("invoice")
    page.locator("#refundForm input").first.fill("1")
    till.click("إرجاع المحدد")
    assert "أعد إلى الزبون" in till.toast(), till.toast()
    assert "أُعيد" in page.inner_text("#invoices")
    page.fill("#salesFind", "أموكسيسيلين")
    assert page.locator("#invoices li").count() >= 1


def settings(till):
    page = till.page
    till.click("الإعدادات", "nav")
    till.shot("settings")
    with page.expect_download() as got:
        till.click("حفظ نسخة")
    copy = pathlib.Path(got.value.path()).read_bytes()
    count = len(json.loads(copy)["items"])
    page.wait_for_timeout(200)
    till.click("امسح الأمثلة وابدأ")
    page.fill("#startForm [name=name]", "صيدلية النور")
    till.click("ابدأ", "#dialog footer")
    page.wait_for_timeout(300)
    assert "المخزن فارغ" in page.inner_text("#stock") and "صيدلية النور" in page.inner_text("#top")
    till.shot("fresh-start")
    till.click("الإعدادات", "nav")
    page.set_input_files("main input[type=file]", {"name": "copy.json", "mimeType": "application/json", "buffer": copy})
    page.wait_for_timeout(400)
    till.click("المخزن", "nav")
    assert page.locator("#stock tbody tr").count() == count


def main():
    if OUT:
        OUT.mkdir(parents=True, exist_ok=True)
    with sync_playwright() as p:
        browser = p.chromium.launch(channel="chrome", args=["--no-sandbox", "--disable-background-networking", "--disable-component-update"])
        context = browser.new_context(viewport={"width": 1366, "height": 768}, locale="ar-IQ", timezone_id="Asia/Baghdad", accept_downloads=True)
        till = Till(context.new_page())
        till.open()
        for step in (selling, limits, unknown, scripts, stock, excel, history, settings):
            step(till)
            print("نجح:", step.__name__)
        # الهاتف والوضع الداكن
        phone = browser.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=2, is_mobile=True, has_touch=True, timezone_id="Asia/Baghdad")
        small = Till(phone.new_page())
        small.count = till.count
        small.open()
        small.shot("phone-empty")
        small.page.locator(".carton").first.click()
        small.page.wait_for_timeout(200)
        small.page.fill("#scan", "املو")
        small.page.keyboard.press("Enter")
        small.shot("phone-sale")
        for name, label in (("phone-scripts", "الوصفات"), ("phone-stock", "المخزن"), ("phone-sales", "المبيعات")):
            small.click(label, "nav")
            small.shot(name)
            wide = small.page.evaluate("document.documentElement.scrollWidth - innerWidth")
            assert wide <= 0, f"{name}: الصفحة أعرض من الشاشة بـ {wide}"
            assert small.page.locator("#quick").is_hidden()
        night = Till(browser.new_context(viewport={"width": 1366, "height": 768}, color_scheme="dark", timezone_id="Asia/Baghdad").new_page())
        night.count = small.count
        night.open()
        night.scan(PARACETAMOL)
        night.scan(AMLODIPINE)
        night.shot("dark-sale")
        night.click("المبيعات", "nav")
        night.shot("dark-sales")
        problems = till.errors + small.errors + night.errors
        browser.close()
    if problems:
        sys.exit("أخطاء في الصفحة:\n" + "\n".join(problems))
    print("نجحت تجربة نظام البيع")


if __name__ == "__main__":
    main()
