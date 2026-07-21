#!/bin/bash
set -e

source "buildScript/init/env.sh"
ENV_NB4A=1
source "buildScript/lib/core/get_source_env.sh"
pushd ..

####

SING_BOX_REPO="${SING_BOX_REPO:-https://github.com/MatsuriDayo/sing-box.git}"
if [ ! -d "sing-box" ]; then
  git clone --no-checkout "$SING_BOX_REPO" sing-box
else
  # ensure remote matches when switching to xhttp fork
  pushd sing-box
  git remote set-url origin "$SING_BOX_REPO" 2>/dev/null || true
  git fetch --depth 1 origin "$COMMIT_SING_BOX" 2>/dev/null \
    || git fetch origin 2>/dev/null || true
  popd
fi
pushd sing-box
git checkout "$COMMIT_SING_BOX" || {
  git fetch --depth 1 origin "$COMMIT_SING_BOX"
  git checkout "$COMMIT_SING_BOX"
}
popd

####

if [ ! -d "libneko" ]; then
  git clone --no-checkout https://github.com/MatsuriDayo/libneko.git
fi
pushd libneko
git checkout "$COMMIT_LIBNEKO"
popd

####

popd
