#!/usr/bin/env bash
#
# build-stockfish.sh — builds the Stockfish the app carries: app/src/main/jniLibs/arm64-v8a/libstockfish.so
#
#   ANDROID_NDK=<the NDK, r27c or later> ./scripts/build-stockfish.sh [tag]
#
# It is Stockfish's own Android build - arm64-universal, profile-guided, as its release workflow makes it - but for one
# thing: the network, which is all but 2 MB of that program, is left out. The app downloads it instead (EngineNetwork).
# Android runs no program an app downloads, so the program itself has to stay in the app.
#
# The result must search exactly as Stockfish does: its bench is checked against the one Stockfish's commit names, with
# the network read from a file as in the app.
#
# Requirements: git, make, curl, llvm-objcopy, and qemu-aarch64 (Debian's qemu-user), to run ARM code here.

set -euo pipefail

TAG="${1:-sf_19}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
NDK_BIN="${ANDROID_NDK:?ANDROID_NDK is not set}/toolchains/llvm/prebuilt/linux-x86_64/bin"
OUT="${ROOT}/app/src/main/jniLibs/arm64-v8a/libstockfish.so"
WORK="${WORK:-$(mktemp -d)}"

command -v qemu-aarch64 >/dev/null || { echo "✗ Required tool not found: qemu-aarch64"; exit 1; }
export PATH="${NDK_BIN}:${PATH}"
export LDFLAGS="-static -Wno-unused-command-line-argument"

[[ -d "${WORK}/Stockfish" ]] || git clone --quiet --depth 1 --branch "$TAG" https://github.com/official-stockfish/Stockfish.git "${WORK}/Stockfish"
cd "${WORK}/Stockfish/src"
NETWORK="$(grep -oE 'nn-[a-z0-9]{12}\.nnue' evaluate.h)"
BENCH="$(git log -1 --format=%B | grep -oiE '^bench:? +[0-9]+' | grep -oE '[0-9]+' | tail -n 1)"

# An empty network in place of the whole one. The run that profiles it finds the real one beside it, as a file.
printf 'extern const unsigned char gEmbeddedNNUEData[1] = {0};\nextern const unsigned int gEmbeddedNNUESize = 1;\n' > universal/nnue_embed.cpp
make net
mkdir -p "${WORK}/bin"
cat > "${WORK}/bin/run-arm" <<RUN
#!/bin/sh
ln -sf "${PWD}/${NETWORK}" .
exec qemu-aarch64 "\$@"
RUN
chmod +x "${WORK}/bin/run-arm"
make -j"${JOBS:-$(nproc)}" profile-build ARCH=arm64-universal COMP=ndk RUN_PREFIX="${WORK}/bin/run-arm"
llvm-strip stockfish

for cpu in cortex-a53 max; do # without and with the dot product instructions
    found="$(printf 'setoption name EvalFile value %s\nbench\nquit\n' "${PWD}/${NETWORK}" \
        | qemu-aarch64 -cpu "$cpu" ./stockfish 2>&1 | sed -n 's/^Nodes searched *: *//p')"
    [[ -n "$BENCH" && "$found" == "$BENCH" ]] || { echo "✗ ${cpu}: bench ${found:-missing}, not ${BENCH:-known}"; exit 1; }
    echo "✓ ${cpu}: bench ${found}"
done

install -D -m 755 stockfish "$OUT"
echo "✓ ${TAG} without ${NETWORK}: $(du -h "$OUT" | cut -f1) at ${OUT#"$ROOT"/}"
