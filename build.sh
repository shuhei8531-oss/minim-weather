set -e
cd "$(dirname "$0")"
AJ=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf out && mkdir -p out/gen out/classes
aapt package -f -m -J out/gen -M AndroidManifest.xml -S res -A assets -I $AJ -F out/unsigned.apk
javac -source 8 -target 8 -nowarn -bootclasspath $AJ -d out/classes $(find src out/gen -name '*.java') 2>&1 | grep -v "warning" || true
dalvik-exchange --dex --output=out/classes.dex out/classes
cd out && aapt add unsigned.apk classes.dex >/dev/null && cd ..
zipalign -f 4 out/unsigned.apk out/aligned.apk
# 署名: 環境変数 KEYSTORE と KEYPASS を指定（鍵はリポジトリに入れない）
: "${KEYSTORE:?KEYSTORE に署名鍵のパスを指定してください}"
: "${KEYPASS:?KEYPASS に署名鍵のパスワードを指定してください}"
apksigner sign --ks "$KEYSTORE" --ks-pass env:KEYPASS --key-pass env:KEYPASS --out out/MiniM-Weather.apk out/aligned.apk
apksigner verify out/MiniM-Weather.apk && ls -la out/MiniM-Weather.apk
