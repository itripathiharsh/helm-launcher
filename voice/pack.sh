#!/usr/bin/env bash
# Makes the "Hey Dashscape" downloads: one file for each kind of unit, with the engine and the model in it.
#   ./gradlew :app:voiceEngine && voice/pack.sh
# The app only accepts the exact files whose size and SHA-256 are in WakePack.kt. A new pack needs a new number.
set -e
cd "$(dirname "$0")/.."
number=1; out=dist/voice; mkdir -p "$out"
for abi in ${ABIS:-arm64-v8a armeabi-v7a}; do
  (
    t=$(mktemp -d); trap 'rm -rf "$t"' EXIT
    cp voice/model/* app/src/main/assets/licenses/Apache-2.0-sherpa-onnx.txt app/src/main/assets/licenses/NOTICE-hey-helm.txt "$t"
    cp "app/build/voice/jni/$abi/libsherpa-onnx-jni.so" "$t"
    (cd "$t" && jar --create --no-manifest --no-compress --date=2026-01-01T00:00:00Z --file pack.zip *.so *.onnx *.txt)
    # ARM code packs tighter with this filter. Eight megabytes of memory are enough to unpack it, also on a small unit.
    filter=; [ $abi = armeabi-v7a ] && filter=--armthumb
    xz -T1 --check=crc32 $filter --lzma2=preset=9e,dict=8MiB -c "$t/pack.zip" > "$out/hey-helm-$number-$abi.zip.xz"
    echo "$abi $(wc -c < "$out/hey-helm-$number-$abi.zip.xz") bytes, $(wc -c < "$t/pack.zip") unpacked, sha256 $(sha256sum "$out/hey-helm-$number-$abi.zip.xz" | cut -d' ' -f1)"
  ) &
done
wait
