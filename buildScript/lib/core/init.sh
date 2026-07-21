#!/usr/bin/env bash

source "buildScript/init/env.sh"

# fetch source
bash buildScript/lib/core/get_source.sh

# XHTTP: patch MatsuriDayo/sing-box with transport/xhttp (see patches/xhttp)
if [ "${APPLY_XHTTP_PATCH:-${USE_XHTTP_CORE:-0}}" = "1" ]; then
  bash buildScript/lib/core/apply_xhttp.sh || exit 1
fi

[ -f libcore/go.mod ] || exit 1
cd libcore

./init.sh || exit 1
