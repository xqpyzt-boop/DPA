#!/usr/bin/env python3
"""يشغّل ملف APK على هاتف افتراضي، يتنقل بين الشاشات كالمستخدم، ويحفظ لقطة لكل شاشة.

يفشل الفحص إذا توقف التطبيق، أو لم يجد زراً يفترض أن يكون ظاهراً.
"""
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "iq.pharmacy.app.trial"
OUT = pathlib.Path("report/screens")


def adb(*args, binary=False, check=True):
    result = subprocess.run(["adb", *args], capture_output=True, timeout=120)
    if check and result.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)}: {result.stderr.decode(errors='replace')}")
    return result.stdout if binary else result.stdout.decode(errors="replace")


class Phone:
    def __init__(self):
        size = re.search(r"(\d+)x(\d+)", adb("shell", "wm", "size"))
        self.width, self.height = int(size[1]), int(size[2])
        self.count = 0

    def nodes(self):
        """كل ما يراه قارئ الشاشة: النص أو الوصف، ومكانه."""
        for _ in range(8):
            dumped = adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
            if "dumped" in dumped:
                raw = adb("exec-out", "cat", "/sdcard/ui.xml")
                try:
                    root = ET.fromstring(raw)
                except ET.ParseError:
                    time.sleep(0.5)
                    continue
                found = []
                for node in root.iter("node"):
                    label = node.get("text") or node.get("content-desc") or ""
                    box = [int(n) for n in re.findall(r"-?\d+", node.get("bounds", ""))]
                    if label and len(box) == 4 and box[2] > box[0] and box[3] > box[1]:
                        found.append((label, box))
                return found
            time.sleep(0.5)
        raise RuntimeError("uiautomator لم يستجب")

    def find(self, label, exact=True, last=False):
        # أزرار النظام تظهر أحياناً بأحرف كبيرة
        wanted = label.casefold()
        matches = [b for t, b in self.nodes() if (t.casefold() == wanted if exact else wanted in t.casefold())]
        return (matches[-1] if last else matches[0]) if matches else None

    def wait(self, label, exact=True, seconds=12, last=False):
        end = time.time() + seconds
        while time.time() < end:
            box = self.find(label, exact, last)
            if box:
                return box
            time.sleep(0.4)
        seen = " | ".join(t for t, _ in self.nodes())
        raise AssertionError(f"لم يظهر «{label}». الظاهر الآن: {seen}")

    def tap(self, label, exact=True, last=False):
        x1, y1, x2, y2 = self.wait(label, exact, last=last)
        adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
        time.sleep(0.9)

    def scroll(self, up=False):
        x = self.width // 2
        low, high = int(self.height * 0.72), int(self.height * 0.32)
        start, end = (high, low) if up else (low, high)
        adb("shell", "input", "swipe", str(x), str(start), str(x), str(end), "350")
        time.sleep(0.8)

    def tap_below(self, label, exact=True, last=False):
        """ينزل في الصفحة حتى يظهر الزر ثم يضغطه."""
        for _ in range(8):
            box = self.find(label, exact, last)
            if box and box[3] < self.height * 0.93:
                return self.tap(label, exact, last)
            self.scroll()
        return self.tap(label, exact, last)

    def fill(self, label, text):
        """يضغط الحقل نفسه وليس عنوانه: الحقل يأتي بعد العنوان في ترتيب الشاشة."""
        self.wait(label)
        self.tap_below(label, last=True)
        self.type(text)

    def tap_day(self, last=False):
        """أول يوم متاح في شريط الأيام، أو آخر يوم ظاهر فيه: عناصره تحمل اسم الشهر."""
        months = ("كانون", "شباط", "آذار", "نيسان", "أيار", "حزيران", "تموز", "آب", "أيلول", "تشرين")
        for _ in range(6):
            days = [b for t, b in self.nodes() if t.startswith(months) and " " not in t.replace("كانون ", "").replace("تشرين ", "")]
            if days and days[0][3] < self.height * 0.9:
                x1, y1, x2, y2 = days[-1 if last else 0]
                adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2 - 40))
                time.sleep(0.9)
                return
            self.scroll()
        raise AssertionError("لا يوجد يوم متاح للحجز")

    def tap_first_time(self):
        for _ in range(6):
            times = [t for t, b in self.nodes() if re.fullmatch(r"\d{1,2}:\d\d [صم]", t) and b[3] < self.height * 0.88]
            if times:
                self.tap(times[-1])
                return
            self.scroll()
        raise AssertionError("لا توجد ساعة متاحة للحجز")

    def type(self, text):
        adb("shell", "input", "text", text.replace(" ", "%s"))
        time.sleep(0.6)

    def back(self):
        adb("shell", "input", "keyevent", "4")
        time.sleep(0.8)

    def home(self):
        """يرجع إلى رئيسية المراجع من أي صفحة."""
        for _ in range(8):
            if self.find("ابحث عن دواء، طبيب، مختبر…"):
                return
            self.back()
        raise AssertionError("لم نصل إلى الصفحة الرئيسية")

    def shot(self, name):
        self.count += 1
        image = adb("exec-out", "screencap", "-p", binary=True)
        (OUT / f"{self.count:02d}-{name}.png").write_bytes(image)


def sign_up(phone):
    phone.wait("صحتك كلها في تطبيق واحد")
    phone.shot("welcome")
    phone.tap("مراجع")
    phone.fill("الاسم الكامل", "Ahmed Kareem")
    phone.fill("رقم الهاتف", "07701234567")
    phone.shot("sign-up")
    phone.tap("أرسل رمز التحقق")
    phone.wait("اكتب الرمز المرسل إلى الرقم")
    phone.type("1234")
    phone.wait("اطلب بالوصفة")
    phone.shot("home")
    phone.scroll()
    phone.shot("home-lower")
    phone.scroll(up=True)
    phone.scroll(up=True)


def emergency(phone):
    phone.tap("طوارئ")
    phone.wait("اتصل بالطوارئ 911")
    phone.tap("اسمح بالموقع")
    phone.tap("While using the app")
    adb("emu", "geo", "fix", "44.4009", "33.2989", check=False)
    phone.wait("الدقة نحو", exact=False, seconds=40)
    phone.shot("emergency")
    # يفتح لوحة الاتصال بالرقم فقط، ولا يتصل
    phone.tap("اتصل بالطوارئ 911")
    time.sleep(3)
    phone.shot("dialer")
    top = adb("shell", "dumpsys", "activity", "activities")
    if not re.search(r"(ResumedActivity|topResumedActivity).*dialer", top, re.IGNORECASE):
        raise AssertionError("لم تفتح لوحة الاتصال")
    open_app()
    phone.wait("اتصل بالطوارئ 911")
    phone.back()


def order(phone):
    phone.tap("ابحث عن دواء، طبيب، مختبر…")
    phone.wait("كل الأدوية")
    phone.type("paracetmol")
    phone.wait("باراسيتامول 500 ملغم")
    phone.shot("search")
    phone.tap("باراسيتامول 500 ملغم")
    phone.wait("السعر في", exact=False)
    phone.shot("medicine")
    phone.tap("أضف إلى السلة")
    phone.tap("السلة")
    phone.wait("طريقة الاستلام")
    phone.tap_below("أضف عنوان التوصيل")
    phone.fill("أقرب نقطة دالة والزقاق والدار", "Street 62, house 5")
    phone.shot("address")
    phone.tap("حفظ العنوان")
    phone.wait("طريقة الاستلام")
    phone.shot("cart")
    phone.tap("أرسل الطلب", exact=False)
    phone.wait("انقله إلى المرحلة التالية")
    for _ in range(4):
        phone.tap("انقله إلى المرحلة التالية")
    phone.wait("كيف كانت الخدمة؟")
    phone.tap("تقييم 5 من 5")
    phone.shot("order")
    phone.home()


def prescription(phone):
    """صورة من الكاميرا، ثم صورة من المعرض، ثم مقارنة عروض الأسعار."""
    adb("push", str(sorted(OUT.glob("*.png"))[0]), "/sdcard/Pictures/prescription.png")
    adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary", check=False)
    phone.tap("اطلب بالوصفة")
    phone.tap("التقط صورة")
    phone.tap("Shutter")
    phone.tap("Done")
    phone.wait("تغيير الصورة", seconds=20)
    phone.shot("camera-photo")
    phone.tap("تغيير الصورة")
    phone.tap("من المعرض")
    phone.tap("Photo taken", exact=False)
    phone.wait("تغيير الصورة", seconds=20)
    phone.shot("prescription")
    phone.tap("أرسل إلى الصيدليات القريبة")
    phone.wait("عروض الأسعار")
    phone.scroll()
    phone.shot("quotes")
    phone.tap_below("اختر هذه الصيدلية")
    phone.wait("انقله إلى المرحلة التالية")
    phone.home()


def book(phone):
    phone.tap("أطباء")
    phone.wait("الأعلى تقييماً")
    phone.shot("doctors")
    phone.tap_below("د. أحمد عبد الله")
    phone.wait("نبذة")
    phone.shot("doctor")
    phone.tap("احجز موعداً", exact=False)
    phone.wait("لمن الحجز؟")
    phone.tap_day(last=True)
    phone.tap_first_time()
    phone.shot("book")
    phone.tap("تأكيد الحجز")
    phone.wait("تفاصيل الحجز")
    phone.shot("booked")
    phone.home()


def tabs(phone):
    phone.tap("العروض")
    phone.wait("العروض والتخفيضات")
    phone.shot("offers")
    phone.tap("حجوزاتي")
    phone.wait("حجوزاتي وطلباتي")
    phone.shot("bookings")
    phone.tap("د. علي حسن")
    phone.wait("أظهر هذا الرمز في الاستقبال")
    phone.shot("attendance-code")
    phone.back()
    phone.tap("الطلبات")
    phone.shot("orders")
    phone.tap("حسابي")
    phone.wait("العناوين المحفوظة")
    phone.shot("account")
    phone.tap_below("تذكير المواعيد")
    phone.tap("Allow")
    phone.tap_below("داكن")
    phone.shot("account-dark")
    phone.tap("العروض")
    phone.tap_below("خصم على الفيتامينات والمكملات")
    phone.wait("الأدوية المتوفرة")
    phone.shot("pharmacy-dark")
    phone.back()
    phone.tap("الرئيسية")
    phone.wait("اطلب بالوصفة")
    phone.shot("home-dark")


def notifications(phone):
    """التذكير يصل والتطبيق مغلق، وموقع الطوارئ يبقى ظاهراً فوق لوحة الاتصال."""
    adb("shell", "input", "keyevent", "3")
    time.sleep(1)
    # إغلاق كما يفعل أندرويد عند نقص الذاكرة. أما am kill فيعدّه WorkManager إيقافاً من المستخدم ويعيد الجدولة
    adb("shell", f"su 0 kill -9 $(pidof {PACKAGE})")
    time.sleep(1)
    if adb("shell", "pidof", PACKAGE, check=False).strip():
        raise AssertionError("التطبيق ما زال يعمل")
    # يشغّل كل مهام WorkManager الآن بدل انتظار موعدها. أرقامها تبدأ من صفر، ولها مساحة خاصة منذ أندرويد 14
    run = f"cmd jobscheduler run -f -n androidx.work.systemjobscheduler {PACKAGE}"
    output = adb("shell", f"for i in $(seq 0 99); do {run} $i; done", check=False)
    if "Running job" not in output:
        jobs = adb("shell", "dumpsys", "jobscheduler", PACKAGE)
        raise AssertionError(f"لا يوجد تذكير مجدول: {output[:200]}\n{jobs[:3000]}")
    time.sleep(4)
    adb("shell", "cmd", "statusbar", "expand-notifications")
    phone.wait("د. أحمد عبد الله", exact=False)
    phone.shot("reminder")
    phone.tap("د. أحمد عبد الله", exact=False)
    phone.wait("ابحث عن دواء، طبيب، مختبر…")
    phone.tap("طوارئ")
    adb("emu", "geo", "fix", "44.4009", "33.2989", check=False)
    phone.wait("الدقة نحو", exact=False, seconds=40)
    phone.tap("اتصل بالطوارئ 911")
    time.sleep(3)
    adb("shell", "cmd", "statusbar", "expand-notifications")
    phone.wait("اقرأ موقعك للموظف")
    phone.shot("emergency-notice")
    adb("shell", "cmd", "statusbar", "collapse")
    open_app()
    phone.wait("اتصل بالطوارئ 911")
    phone.back()


def doctor(phone):
    phone.tap("حسابي")
    phone.tap_below("سجّل عيادتك أو صيدليتك")
    phone.wait("نوع الخدمة")
    phone.fill("الاسم الكامل", "Samer Ali")
    phone.tap_below("اختر")
    phone.tap("باطنية")
    phone.shot("provider-sign-up")
    phone.tap("التالي: إجازة العمل")
    phone.tap("تخطَّ في النسخة التجريبية")
    phone.tap("وافق على الطلب للتجربة")
    phone.wait("تم تفعيل حسابك")
    phone.shot("provider-ready")
    phone.tap("ابدأ العمل")
    phone.wait("إدخال رمز الحضور")
    phone.shot("doctor-home")
    phone.tap("إدخال رمز الحضور")
    phone.wait("رموز المراجعين المثال اليوم", exact=False)
    phone.type("3518")
    phone.wait("تم تسجيل حضور", exact=False)
    phone.shot("attended")
    phone.tap("تحديد الجلسة التالية")
    phone.tap_day()
    phone.tap_first_time()
    phone.shot("next-session")
    phone.tap("أرسل الموعد إلى المراجع")
    phone.wait("إدخال رمز الحضور")
    phone.tap("حسابي")
    phone.wait("الرصيد والباقات")
    phone.shot("doctor-account")
    phone.tap("الدوام والكشفية")
    phone.wait("أيام الدوام")
    phone.shot("clinic-settings")
    phone.back()
    phone.tap("الرصيد والباقات")
    phone.wait("طرق الدفع")
    phone.shot("billing")
    phone.back()


def both_sides(phone):
    """يحجز المراجع عند الطبيب المسجّل على الهاتف نفسه، ثم يؤكد الطبيب الحجز."""
    phone.tap_below("الانتقال إلى حساب المراجع")
    phone.wait("اطلب بالوصفة")
    phone.tap("أطباء")
    phone.tap_below("د. Samer Ali")
    phone.tap("احجز موعداً", exact=False)
    phone.tap_day()
    phone.tap_first_time()
    phone.tap("تأكيد الحجز")
    phone.wait("العيادة لم تؤكد الموعد بعد. يصلك إشعار عند التأكيد.")
    phone.back()
    phone.back()
    phone.back()
    phone.tap("حسابي")
    phone.tap_below("الانتقال إلى د. Samer Ali")
    phone.wait("إدخال رمز الحضور")
    phone.tap("الإشعارات")
    phone.wait("حجز جديد")
    phone.shot("provider-notices")
    phone.back()


def pharmacy(phone):
    phone.tap("حسابي")
    phone.tap_below("تسجيل الخروج")
    phone.wait("صحتك كلها في تطبيق واحد")
    phone.tap_below("مقدم خدمة")
    phone.wait("نوع الخدمة")
    phone.tap("صيدلية")
    phone.fill("اسم صاحب الإجازة", "Samer Ali")
    phone.fill("اسم الصيدلية", "Baghdad")
    phone.tap("التالي: إجازة العمل")
    phone.tap("تخطَّ في النسخة التجريبية")
    phone.tap("وافق على الطلب للتجربة")
    phone.tap("ابدأ العمل")
    phone.wait("وصفات تنتظر سعرك")
    phone.shot("pharmacy-home")
    phone.tap("الطلبات")
    phone.tap("قبول الطلب")
    phone.wait("بدء التجهيز")
    phone.shot("pharmacy-orders")
    phone.tap("أدويتي")
    phone.wait("أدويتي وأسعارها")
    phone.shot("pharmacy-stock")
    phone.tap("إضافة دواء")
    phone.wait("ابحث في قائمة الأدوية")
    phone.tap("أزيثرومايسين 500 ملغم")
    phone.wait("السعر بالدينار")
    phone.shot("price-dialog")
    phone.tap("حفظ")
    phone.back()


def large_text(phone):
    """من يكبّر خط هاتفه يجب أن يقرأ كل شيء بلا قص."""
    adb("shell", "settings", "put", "system", "font_scale", "1.3")
    try:
        time.sleep(2)
        phone.tap("الرئيسية")
        phone.shot("large-pharmacy-home")
        phone.tap("الطلبات")
        phone.shot("large-pharmacy-orders")
        phone.tap("حسابي")
        phone.tap_below("الانتقال إلى حساب المراجع")
        phone.wait("اطلب بالوصفة")
        phone.shot("large-home")
        phone.tap("حجوزاتي")
        phone.shot("large-bookings")
        phone.tap("الطلبات")
        phone.shot("large-orders")
        phone.tap("الرئيسية")
        phone.tap("أطباء")
        phone.tap_below("د. علي حسن")
        phone.wait("نبذة")
        phone.shot("large-doctor")
        phone.tap("احجز موعداً", exact=False)
        phone.tap_day()
        phone.shot("large-book")
        phone.home()
    finally:
        adb("shell", "settings", "put", "system", "font_scale", "1.0")
        time.sleep(2)


def sign_in_and_delete(phone):
    """الخروج ثم الدخول بالرقم نفسه، ثم حذف كل شيء من الهاتف."""
    phone.tap("حسابي")
    phone.tap_below("تسجيل الخروج")
    phone.tap_below("تسجيل الدخول")
    phone.fill("رقم الهاتف", "07701234567")
    phone.tap("أرسل رمز التحقق")
    phone.wait("اكتب الرمز المرسل إلى الرقم")
    phone.type("1234")
    phone.wait("بأي حساب تدخل؟")
    phone.shot("choose-account")
    phone.tap("Ahmed Kareem")
    phone.wait("اطلب بالوصفة")
    phone.tap("حسابي")
    phone.tap_below("حذف الحساب")
    phone.wait("حذف الحساب؟")
    phone.shot("delete-account")
    phone.tap("احذف كل شيء")
    phone.wait("صحتك كلها في تطبيق واحد")


def open_app():
    adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/iq.pharmacy.app.MainActivity")
    time.sleep(1)


def restart():
    """يبدأ من جديد، ويغلق أي تطبيق آخر فتحه تطبيقنا مثل الكاميرا."""
    adb("shell", "cmd", "statusbar", "collapse")
    adb("shell", "am", "force-stop", PACKAGE)
    new_task_and_clear = "0x10008000"
    adb("shell", "am", "start", "-W", "-f", new_task_and_clear, "-n", f"{PACKAGE}/iq.pharmacy.app.MainActivity")
    time.sleep(1)


def reopen(phone):
    """ما حفظه المستخدم يبقى بعد إغلاق التطبيق."""
    restart()
    phone.wait("الطلبات المفتوحة")
    phone.tap("أدويتي")
    phone.wait("أزيثرومايسين 500 ملغم")


SCENARIOS = [
    sign_up, emergency, order, prescription, book, tabs, notifications, doctor, both_sides, pharmacy, reopen, large_text,
    sign_in_and_delete,
]


def main():
    apk = sys.argv[1]
    OUT.mkdir(parents=True, exist_ok=True)
    adb("install", "-r", apk)
    adb("logcat", "-c", check=False)
    open_app()
    phone = Phone()
    problems = []
    for scenario in SCENARIOS:
        try:
            scenario(phone)
        except Exception as error:  # noqa: BLE001 - أي خطأ يعني فشل التجربة
            wanted = ["WM-WorkerWrapper:I", "WM-ForceStopRunnable:D", "WM-SystemJobService:D", "*:W"]
            log = adb("logcat", "-d", "-v", "brief", *wanted, check=False).splitlines()
            related = [line for line in log if "WM-" in line or PACKAGE in line or "AndroidRuntime" in line]
            problems.append(f"{scenario.__name__}: {error}\n" + "\n".join(related[-25:]))
            phone.shot(f"failed-{scenario.__name__}")
            restart()
    crashes = adb("logcat", "-d", "-b", "crash", check=False)
    log = OUT.parent / "app-log.txt"
    log.write_text(("\n\n".join(problems) or "نجحت التجربة") + "\n\n" + crashes, encoding="utf-8")
    if PACKAGE in crashes:
        problems.append("توقف التطبيق أثناء التجربة:\n" + crashes[-3000:])
    if problems:
        sys.exit("\n\n".join(problems))
    print(f"نجحت التجربة، {phone.count} لقطة")


if __name__ == "__main__":
    main()
