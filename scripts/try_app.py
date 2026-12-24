#!/usr/bin/env python3
"""يشغّل ملف APK على هاتف افتراضي، يتنقل بين الشاشات كالمستخدم، ويحفظ لقطة لكل شاشة.

يفشل الفحص إذا توقف التطبيق، أو لم يجد زراً يفترض أن يكون ظاهراً.
"""
import datetime
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "iq.pharmacy.app.trial"
PREVIOUS = pathlib.Path("previous-release/Pharmacy-trial.apk")
OUT = pathlib.Path("report/screens")
EPOCH = datetime.date(1970, 1, 1).toordinal()


def adb(*args, binary=False, check=True):
    result = subprocess.run(["adb", *args], capture_output=True, timeout=120)
    if check and result.returncode != 0:
        raise RuntimeError(f"adb {' '.join(args)}: {result.stderr.decode(errors='replace')}")
    return result.stdout if binary else result.stdout.decode(errors="replace")


def clock():
    """وقت الهاتف الآن بالثواني، وفرق منطقته الزمنية عن غرينتش."""
    seconds, zone = adb("shell", "date '+%s %z'").split()
    sign = -1 if zone[0] == "-" else 1
    return int(seconds), sign * (int(zone[1:3]) * 3600 + int(zone[3:5]) * 60)


def set_clock(days, hour, minute=0):
    """ينقل ساعة الهاتف إلى وقت محدد بعد عدد من الأيام، لنجرّب التذكير ومواعيد الدوام بلا انتظار."""
    now, offset = clock()
    midnight = (now + offset) // 86400 * 86400 - offset
    adb("shell", f"su 0 date @{midnight + days * 86400 + hour * 3600 + minute * 60}")
    time.sleep(3)


def weekday():
    """رقم اليوم بترقيم ISO: الاثنين 1 والأحد 7."""
    now, offset = clock()
    return datetime.date.fromordinal(EPOCH + (now + offset) // 86400).isoweekday()


def close_app():
    """إغلاق كما يفعل أندرويد عند نقص الذاكرة، وليس إيقافاً من المستخدم."""
    adb("shell", "input", "keyevent", "3")
    time.sleep(1)
    adb("shell", f"su 0 kill -9 $(pidof {PACKAGE})")
    time.sleep(1)
    if adb("shell", "pidof", PACKAGE, check=False).strip():
        raise AssertionError("التطبيق ما زال يعمل")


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

    def code(self):
        """رمز الحضور الظاهر في صفحة الحجز."""
        self.wait("أظهر هذا الرمز في الاستقبال")
        return next(t for t, _ in self.nodes() if re.fullmatch(r"\d{4}", t))

    def absent(self, label, exact=True):
        if self.find(label, exact):
            raise AssertionError(f"يجب ألا يظهر «{label}»")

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


def gps(longitude, latitude):
    adb("emu", "geo", "fix", str(longitude), str(latitude), check=False)


def locate(phone):
    """موقع المراجع بضغطة واحدة: إذن، ثم GPS، ثم اسم المحافظة والمنطقة."""
    gps(44.4245, 33.3005)
    phone.tap("حدد موقعي بالـGPS")
    phone.tap("While using the app")
    gps(44.4246, 33.3006)
    for _ in range(40):
        if not phone.find("أين أنت الآن؟"):
            break
        time.sleep(1)
    phone.absent("أين أنت الآن؟")
    phone.wait("بغداد ·", exact=False)
    phone.shot("located")


def pick_place(phone, name, longitude, latitude):
    """موقع العيادة أو الصيدلية بالـGPS."""
    gps(longitude, latitude)
    phone.tap_below("حدد الموقع بالـGPS")
    gps(longitude, latitude + 0.0001)
    phone.wait(f"حُدد موقع {name}", seconds=40)


def emergency(phone):
    phone.tap("طوارئ")
    phone.wait("اتصل بالطوارئ 911")
    gps(44.4009, 33.2989)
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
    phone.tap("Ahmed Kareem")
    phone.fill("حساسية من دواء (اختياري)", "penicillin")
    phone.shot("profile")
    phone.tap("حفظ")
    phone.tap_below("تذكير المواعيد والعلاج")
    phone.tap("Allow")
    phone.tap_below("السماح بالمنبهات")
    phone.tap("Allow setting alarms and reminders")
    phone.back()
    phone.wait("تذكير المواعيد والعلاج")
    phone.absent("السماح بالمنبهات")
    phone.scroll(up=True)
    phone.tap_below("داكن")
    phone.shot("account-dark")
    phone.tap("العروض")
    phone.tap_below("خصم على الفيتامينات والمكملات")
    phone.wait("الأدوية المتوفرة")
    phone.shot("pharmacy-dark")
    phone.back()
    phone.tap("علاجي")
    phone.tap("جرعات اليوم")
    phone.wait("علاجي الحالي")
    phone.shot("care-dark")
    phone.tap("الرئيسية")
    phone.wait("اطلب بالوصفة")
    phone.shot("home-dark")
    phone.tap("حسابي")
    phone.tap_below("فاتح")


def care(phone):
    """العلاج المثال: تسجيل جرعة، وتغيير وقتها، ثم المراجعة التي جاء منها."""
    phone.tap("علاجي")
    phone.wait("فاتت")
    phone.shot("care")
    phone.tap("أملوديبين 5 ملغم")
    phone.wait("أخذت كل جرعات اليوم")
    phone.tap("أملوديبين 5 ملغم", last=True)
    phone.wait("مواعيد الجرعات")
    phone.shot("treatment")
    phone.tap("8:00 ص")
    phone.tap("9:00 ص")
    phone.wait("9:00 ص")
    phone.back()
    phone.tap("مراجعاتي")
    phone.shot("my-visits")
    phone.tap("د. حيدر جاسم")
    phone.wait("ملاحظات الطبيب")
    phone.shot("visit")
    phone.back()


def register(phone, kind):
    """بعد كتابة البيانات: إجازة، ثم موافقة تجريبية، ثم فتح اللوحة."""
    phone.tap("التالي: إجازة العمل")
    phone.tap("تخطَّ في النسخة التجريبية")
    phone.tap("وافق على الطلب للتجربة")
    phone.wait("تم تفعيل حسابك")
    phone.shot(f"{kind}-ready")
    phone.tap("ابدأ العمل")


def doctor(phone):
    phone.tap("حسابي")
    phone.tap_below("سجّل عيادتك أو صيدليتك")
    phone.wait("نوع الخدمة")
    phone.fill("الاسم الكامل", "Samer Ali")
    phone.tap_below("اختر")
    phone.tap("باطنية")
    pick_place(phone, "العيادة", 44.4180, 33.3040)
    phone.shot("provider-sign-up")
    register(phone, "doctor")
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
    phone.wait("حددت الجلسة التالية لهذا المراجع.")
    prescribe(phone)
    phone.back()
    phone.back()
    phone.tap("المراجعات")
    phone.wait("ابحث باسم المراجع أو التشخيص")
    phone.shot("records")
    phone.tap("حسابي")
    phone.wait("موقع العيادة")
    phone.shot("doctor-account")
    phone.tap_below("الدوام والكشفية")
    phone.wait("أيام الدوام")
    phone.shot("clinic-settings")
    phone.back()
    phone.tap_below("الرصيد والباقات")
    phone.wait("طرق الدفع")
    phone.shot("billing")
    phone.back()


def prescribe(phone):
    """التشخيص يرتّب الاقتراحات، والحساسية تظهر عند الدواء الذي يخصها."""
    phone.tap("كتابة المراجعة")
    phone.wait("حساسية مسجّلة: البنسلين")
    phone.fill("ما التشخيص؟", "hyperten")
    phone.tap("ارتفاع ضغط الدم")
    phone.shot("visit-editor")
    phone.tap_below("إضافة علاج")
    phone.wait("إضافة علاج")
    phone.fill("اسم العلاج", "am")
    phone.wait("أملوديبين 5 ملغم")
    names = [t for t, _ in phone.nodes() if "ملغم" in t]
    if names[0] != "أملوديبين 5 ملغم":
        raise AssertionError(f"أول اقتراح لضغط الدم: {names}")
    phone.wait("حساسية")
    phone.shot("suggestions")
    phone.tap("أملوديبين 5 ملغم")
    phone.tap("حبة واحدة")
    phone.tap_below("مرة يومياً")
    phone.shot("medicine-editor")
    phone.tap_below("30 يوماً")
    phone.tap("أضف إلى الوصفة")
    phone.tap_below("اختر الصيدلية")
    phone.wait("للتجربة فقط: لا يوجد فيها من يستلم الوصفة.", exact=False)
    phone.shot("choose-pharmacy")
    phone.tap_below("صيدلية الشفاء")
    phone.wait("حفظ وإرسال الوصفة")
    phone.shot("visit-editor-ready")
    phone.tap("حفظ وإرسال الوصفة")
    phone.wait("بانتظار الصيدلية")
    phone.shot("record")
    phone.tap_below("اصرفها كأن الصيدلية فعلت")
    phone.wait("صُرف")
    # المراجع استلم العلاج، ثم غيّر الطبيب الجرعة
    phone.tap("تعديل التشخيص أو العلاج")
    phone.tap_below("تغيير الجرعة أو الدواء")
    phone.tap_below("حبتان")
    phone.shot("change-dose")
    phone.tap("حفظ التعديل")
    phone.wait("استلم المراجع علاجه.", exact=False)
    phone.shot("change-treatment")
    phone.tap("حفظ التعديل")
    phone.wait("تغييرات الطبيب على العلاج")
    phone.shot("treatment-changed")


def pharmacy(phone):
    """صيدلية لصاحب العيادة نفسه: وصفة طبيب مثال، ثم الطلبات والأدوية."""
    phone.tap_below("إضافة عيادة أو صيدلية")
    phone.wait("نوع الخدمة")
    phone.tap("صيدلية")
    phone.fill("اسم صاحب الإجازة", "Samer Ali")
    phone.fill("اسم الصيدلية", "Baghdad")
    register(phone, "pharmacy")
    phone.wait("وصفات أطباء تنتظر الصرف")
    phone.shot("pharmacy-home")
    phone.tap("حدد الموقع")
    pick_place(phone, "الصيدلية", 44.4300, 33.2990)
    phone.fill("أقرب نقطة دالة (اختياري)", "Opposite the bakery")
    phone.shot("pharmacy-place")
    phone.tap("حفظ الموقع")
    phone.wait("وصفات أطباء تنتظر الصرف")
    phone.absent("حدد الموقع")
    phone.tap_below("دقّق الوصفة")
    phone.wait("كتبها د. أحمد عبد الله", exact=False)
    phone.shot("dispense")
    phone.scroll()
    phone.shot("dispense-lower")
    phone.back()
    phone.tap("الطلبات")
    phone.tap("قبول الطلب")
    phone.wait("بدء التجهيز")
    phone.shot("pharmacy-orders")
    phone.tap("وصفات الأطباء")
    phone.wait("دقّق الوصفة")
    phone.tap("أدويتي")
    phone.wait("أدويتي وأسعارها")
    phone.shot("pharmacy-stock")
    phone.tap("إضافة دواء")
    phone.wait("ابحث في قائمة الأدوية")
    phone.tap("أزيثرومايسين 500 ملغم")
    phone.wait("سعر العلبة بالدينار")
    phone.fill("عدد العلب عندك (اختياري)", "12")
    phone.tap("الشهر والسنة كما على العلبة")
    phone.tap("6")
    phone.shot("stock-expiry")
    phone.tap("حفظ التاريخ")
    phone.shot("stock-item")
    phone.tap("حفظ")
    phone.wait("ابحث في قائمة الأدوية")
    phone.back()
    phone.tap("حسابي")
    phone.tap_below("نظام البيع على الحاسوب")
    phone.wait("بديل برنامج الصيدلية")
    phone.shot("pos-page")
    phone.back()


def switch(phone, name):
    phone.tap("حسابي")
    phone.tap_below(f"الانتقال إلى {name}")


def whole_loop(phone):
    """مراجع يحجز، وطبيب يشخّص ويصف، وصيدلية تصرف بعض العلاج، ثم تصل المواعيد إلى المراجع. كلها على هاتف واحد."""
    switch(phone, "حساب المراجع")
    phone.wait("اطلب بالوصفة")
    phone.tap("أطباء")
    phone.tap_below("د. Samer Ali")
    phone.wait("موقع العيادة")
    phone.shot("clinic-place")
    phone.tap("احجز موعداً", exact=False)
    phone.tap_day()
    phone.tap_first_time()
    phone.tap("تأكيد الحجز")
    phone.wait("العيادة لم تؤكد الموعد بعد. يصلك إشعار عند التأكيد.")
    phone.home()
    switch(phone, "د. Samer Ali")
    phone.wait("إدخال رمز الحضور")
    phone.tap("الإشعارات")
    phone.wait("حجز جديد")
    phone.shot("provider-notices")
    phone.back()
    phone.tap_below("Ahmed Kareem")
    phone.tap("تأكيد الموعد")
    phone.wait("إدخال رمز الحضور")
    phone.back()
    switch(phone, "حساب المراجع")
    phone.tap("حجوزاتي")
    phone.tap_below("د. Samer Ali")
    code = phone.code()
    phone.back()
    switch(phone, "د. Samer Ali")
    phone.tap("إدخال رمز الحضور")
    phone.wait("رمز الحضور", exact=False)
    phone.type(code)
    phone.wait("تم تسجيل حضور Ahmed Kareem")
    phone.tap("كتابة المراجعة")
    phone.wait("حساسية مسجّلة: penicillin")
    phone.fill("ما التشخيص؟", "migraine")
    phone.tap("صداع نصفي")
    for typed, medicine, dose, times in (
        ("para", "باراسيتامول 500 ملغم", "حبة واحدة", "3 مرات"),
        ("omep", "أوميبرازول 20 ملغم", "كبسولة واحدة", "مرة يومياً"),
    ):
        phone.tap_below("إضافة علاج", exact=False)
        phone.fill("اسم العلاج", typed)
        phone.tap(medicine)
        phone.tap(dose)
        phone.tap_below(times)
        phone.tap_below("5 أيام")
        phone.tap("أضف إلى الوصفة")
        phone.wait("اختر الصيدلية التي تصرف الوصفة")
    phone.tap_below("اختر الصيدلية")
    phone.wait("يتوفر 1 من 2")
    phone.shot("choose-my-pharmacy")
    # كما قد يفعل من يجرّب: يختار صيدلية مثال، ثم يبحث عن الوصفة في صيدليته
    phone.tap_below("صيدلية الشفاء")
    phone.tap("حفظ وإرسال الوصفة")
    phone.wait("بانتظار الصيدلية")
    phone.back()
    phone.back()
    switch(phone, "Baghdad")
    phone.wait("وهي صيدلية مثال", exact=False)
    phone.shot("prescription-elsewhere")
    phone.tap("انقلها إلى صيدليتي")
    phone.wait("وصفات أطباء تنتظر الصرف")
    phone.tap("Ahmed Kareem")
    phone.wait("كتبها د. Samer Ali", exact=False)
    # الصيدلية لا ترى التشخيص
    phone.absent("صداع نصفي", exact=False)
    phone.wait("ليس في قائمة أدويتك", exact=False)
    phone.shot("dispense-loop")
    phone.tap("تأكيد الصرف", exact=False)
    phone.shot("dispense-confirm")
    phone.tap("دققتها، اصرف")
    phone.wait("صُرفت هذه الوصفة، ووصلت مواعيد العلاج إلى المراجع.")
    phone.shot("dispensed")
    phone.back()
    switch(phone, "حساب المراجع")
    phone.wait("علاجك اليوم")
    phone.tap("علاجي")
    phone.wait("باراسيتامول 500 ملغم")
    phone.wait("2:00 م")
    phone.shot("doses")
    phone.tap("مراجعاتي")
    phone.tap("صداع نصفي")
    phone.wait("صُرف بعضها")
    phone.shot("visit-partly-dispensed")
    phone.tap_below("أرسل الباقي إلى صيدلية أخرى")
    phone.wait("اختر صيدلية أخرى")
    phone.shot("move-prescription")
    phone.tap("كل الأدوية متوفرة")
    phone.wait("مراجعتي")
    phone.tap_below("اصرفها كأن الصيدلية فعلت")
    phone.wait("صُرفت")
    phone.shot("visit-dispensed")
    phone.back()
    phone.tap("جرعات اليوم")
    phone.tap("الرئيسية")
    phone.scroll()
    phone.shot("home-with-doses")
    phone.scroll(up=True)


def notifications(phone):
    """تذكير الجرعة والموعد يصلان والتطبيق مغلق، وموقع الطوارئ يبقى ظاهراً فوق لوحة الاتصال."""
    close_app()
    set_clock(0, 14, 1)
    adb("shell", "cmd", "statusbar", "expand-notifications")
    phone.wait("موعد العلاج، 2:00 م", seconds=30)
    phone.shot("dose-reminder")
    phone.tap("أخذته")
    phone.absent("موعد العلاج، 2:00 م")
    adb("shell", "cmd", "statusbar", "collapse")
    close_app()
    set_clock(0, 20, 1)
    adb("shell", "cmd", "statusbar", "expand-notifications")
    phone.tap("موعد العلاج، 8:00 م")
    # الضغط على التذكير يفتح جرعات اليوم، وفيها جرعة الثانية مسجّلة من زر الإشعار
    phone.wait("جرعات اليوم: أخذت 2 من 3")
    phone.wait("حان وقتها")
    phone.shot("doses-from-reminder")

    phone.tap("حجوزاتي")
    phone.wait("حجوزاتي وطلباتي")
    phone.tap_below("د. أحمد عبد الله")
    phone.wait("تفاصيل الحجز")
    hour, minute = next(t for t, _ in phone.nodes() if re.fullmatch(r"\d{1,2}:\d\d م", t)).split()[0].split(":")
    close_app()
    for day in range(1, 23):
        set_clock(1, int(hour) % 12 + 12, int(minute) + 1)
        adb("shell", "cmd", "statusbar", "expand-notifications")
        time.sleep(1)
        if phone.find("موعدك غداً", exact=False):
            break
    else:
        raise AssertionError("لم يصل تذكير الموعد قبل يوم منه")
    phone.shot("visit-reminder")
    phone.tap("موعدك غداً", exact=False)
    phone.wait("تفاصيل الحجز")
    phone.home()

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


def large_text(phone):
    """من يكبّر خط هاتفه يجب أن يقرأ كل شيء بلا قص."""
    adb("shell", "settings", "put", "system", "font_scale", "1.3")
    try:
        time.sleep(2)
        phone.home()
        phone.shot("large-home")
        phone.tap("علاجي")
        phone.shot("large-care")
        phone.tap("مراجعاتي")
        phone.tap("صداع نصفي")
        phone.shot("large-visit")
        phone.back()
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
        switch(phone, "Baghdad")
        phone.wait("أهلاً بك")
        phone.shot("large-pharmacy-home")
        phone.tap("دقّق الوصفة")
        phone.shot("large-dispense")
        phone.back()
        phone.tap("أدويتي")
        phone.shot("large-stock")
        switch(phone, "حساب المراجع")
        phone.wait("اطلب بالوصفة")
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
    phone.wait("Baghdad")
    phone.wait("د. Samer Ali")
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
    phone.wait("اطلب بالوصفة")
    phone.tap("علاجي")
    phone.wait("باراسيتامول 500 ملغم")
    phone.tap("مراجعاتي")
    phone.wait("صداع نصفي")
    phone.tap("الرئيسية")


SCENARIOS = [
    sign_up, locate, emergency, order, prescription, book, care, tabs, doctor, pharmacy, whole_loop, notifications, reopen, large_text,
    sign_in_and_delete,
]


def upgrade(apk):
    """من عنده النسخة السابقة يثبّت الجديدة فوقها ويجد بياناته. يعيد النتيجة للتقرير، ثم يترك الهاتف بلا بيانات."""
    if not PREVIOUS.exists():
        return "لا توجد نسخة سابقة"
    adb("install", str(PREVIOUS))
    open_app()
    phone = Phone()
    phone.tap("مراجع")
    phone.fill("الاسم الكامل", "Old Version")
    phone.fill("رقم الهاتف", "07701234567")
    phone.tap("أرسل رمز التحقق")
    phone.wait("اكتب الرمز المرسل إلى الرقم")
    phone.type("1234")
    phone.wait("اطلب بالوصفة")
    try:
        adb("install", "-r", apk)
    except RuntimeError as error:
        adb("uninstall", PACKAGE)
        if "INSTALL_FAILED_UPDATE_INCOMPATIBLE" in str(error):
            return "مفتاح التوقيع مختلف، فلا تُثبَّت فوق النسخة السابقة"
        raise
    open_app()
    phone.wait("اطلب بالوصفة")
    phone.tap("حسابي")
    phone.wait("Old Version")
    adb("shell", "pm", "clear", PACKAGE)
    return "تُثبَّت فوق النسخة السابقة وتبقى البيانات"


def main():
    apk = sys.argv[1]
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT.parent / "upgrade.txt").write_text(upgrade(apk) + "\n", encoding="utf-8")
    adb("install", "-r", apk)
    adb("logcat", "-c", check=False)
    # يوم أحد في العاشرة صباحاً: العيادات تعمل مساءه، وجرعة الثامنة فات وقتها
    adb("shell", "settings", "put", "global", "auto_time", "0")
    set_clock((7 - weekday()) % 7 or 7, 10)
    open_app()
    phone = Phone()
    problems = []
    for scenario in SCENARIOS:
        try:
            scenario(phone)
        except Exception as error:  # noqa: BLE001 - أي خطأ يعني فشل التجربة
            log = adb("logcat", "-d", "-v", "brief", "*:W", check=False).splitlines()
            related = [line for line in log if PACKAGE in line or "AndroidRuntime" in line]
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
