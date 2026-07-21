# Default: MatsuriDayo/sing-box (matches libcore replace + nekoutils APIs)
export SING_BOX_REPO="${SING_BOX_REPO:-https://github.com/MatsuriDayo/sing-box.git}"
export COMMIT_SING_BOX="${COMMIT_SING_BOX:-aed32ee3066cdbc7d471e3e0415c5134088962df}"
export COMMIT_LIBNEKO="${COMMIT_LIBNEKO:-1c47a3af71990a7b2192e03292b4d246c308ef0b}"

# XHTTP: do NOT swap the whole sing-box tree to Magnetkopf/sx.
# sx (go 1.24+) breaks libcore (nekoutils / module graph → "go mod tidy" needed).
# Instead keep MatsuriDayo/sing-box and apply patches/xhttp via apply_xhttp.sh.
# Enable with: USE_XHTTP_CORE=1 ./run lib core
#
# Escape hatch (unsupported): force a different repo/commit yourself:
#   SING_BOX_REPO=... COMMIT_SING_BOX=... USE_XHTTP_CORE=0 ./run lib core
export APPLY_XHTTP_PATCH="${APPLY_XHTTP_PATCH:-${USE_XHTTP_CORE:-0}}"
