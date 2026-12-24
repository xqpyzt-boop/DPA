#!/usr/bin/env bash
# ينشر نتيجة الفحص ولقطات الشاشات وآخر ملف APK في فرع ci-report، ويستبدل التقرير السابق.
set -euo pipefail

remote="https://x-access-token:${GITHUB_TOKEN}@${GITHUB_SERVER_URL#https://}/$GITHUB_REPOSITORY.git"
mkdir -p report

# ما لم يُنتجه هذا التشغيل يبقى من التقرير السابق: اللقطات تأتي من طلب الدمج، والـAPK من main
if git clone -q --depth 1 --branch ci-report "$remote" previous 2>/dev/null; then
  for kept in screens pos-screens; do
    [ -d "report/$kept" ] || cp -r "previous/$kept" report/ 2>/dev/null || true
  done
  [ -f report/Pharmacy-trial.apk ] || cp previous/Pharmacy-trial.apk report/ 2>/dev/null || true
fi

if [ -f build.log ]; then
  grep -nE '^(e|w): |error:|FAILED|FAILURE|What went wrong|Execution failed|BUILD ' build.log | head -200 > report/build-summary.txt || true
  tail -n 300 build.log > report/build-tail.txt
fi
find app/build/test-results -name '*.xml' -exec cp {} report/ \; 2>/dev/null || true
ls -l app/build/outputs/apk/trial/*.apk > report/apk-size.txt 2>/dev/null || true

cat > report/README.md <<MD
# تقرير آخر فحص

يُنشأ هذا الفرع تلقائياً من GitHub Actions، ولا يُعدَّل يدوياً.

- النسخة: $GITHUB_SHA
- التشغيل: $GITHUB_SERVER_URL/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID
MD

cd report
git init -q -b ci-report
git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
git add -A
git commit -q -m "تقرير الفحص"
git push -q --force "$remote" ci-report
