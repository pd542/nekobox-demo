# Default: MatsuriDayo/sing-box (upstream NekoBox, no native xhttp transport)
export SING_BOX_REPO="${SING_BOX_REPO:-https://github.com/MatsuriDayo/sing-box.git}"
export COMMIT_SING_BOX="${COMMIT_SING_BOX:-aed32ee3066cdbc7d471e3e0415c5134088962df}"
export COMMIT_LIBNEKO="${COMMIT_LIBNEKO:-1c47a3af71990a7b2192e03292b4d246c308ef0b}"

# XHTTP-capable core: Magnetkopf/sx (sing-box + xhttp transport)
# Enable with: USE_XHTTP_CORE=1 ./run lib core
# Or set SING_BOX_REPO / COMMIT_SING_BOX yourself.
if [ "${USE_XHTTP_CORE:-0}" = "1" ]; then
  export SING_BOX_REPO="${SING_BOX_REPO_XHTTP:-https://github.com/Magnetkopf/sx.git}"
  export COMMIT_SING_BOX="${COMMIT_SING_BOX_XHTTP:-1bae1a216b3e3ba33ceef81d84fbf2e763dfa487}"
fi
