#!/usr/bin/env bash
# Apply XHTTP transport support onto MatsuriDayo/sing-box checkout.
# Runs from repo root after get_source.sh has checked out ../../sing-box.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
SING_BOX="${ROOT}/../sing-box"
PATCH_DIR="${ROOT}/patches/xhttp"

if [ ! -d "$SING_BOX" ]; then
  echo "apply_xhttp: sing-box not found at $SING_BOX" >&2
  exit 1
fi

if [ ! -d "$PATCH_DIR/transport/xhttp" ]; then
  echo "apply_xhttp: missing $PATCH_DIR/transport/xhttp" >&2
  exit 1
fi

echo ">> apply_xhttp: patching $SING_BOX"

# 1) constant
CONST="$SING_BOX/constant/v2ray.go"
if ! grep -q 'V2RayTransportTypeXHTTP' "$CONST"; then
  # insert before closing paren of const block
  if grep -q 'V2RayTransportTypeHTTPUpgrade' "$CONST"; then
    # portable insert after HTTPUpgrade line
    awk '
      /V2RayTransportTypeHTTPUpgrade/ && !done {
        print
        print "\tV2RayTransportTypeXHTTP       = \"xhttp\""
        done=1
        next
      }
      { print }
    ' "$CONST" > "$CONST.tmp" && mv "$CONST.tmp" "$CONST"
  else
    echo "apply_xhttp: unexpected constant/v2ray.go" >&2
    exit 1
  fi
  echo "   + constant V2RayTransportTypeXHTTP"
else
  echo "   = constant already has XHTTP"
fi

# 2) option/v2ray_transport.go — inject XHTTP options if missing
OPT="$SING_BOX/option/v2ray_transport.go"
if ! grep -q 'V2RayXHTTPOptions' "$OPT"; then
  python3 - <<'PY' "$OPT"
import sys
from pathlib import Path
path = Path(sys.argv[1])
text = path.read_text()

# Add field to _V2RayTransportOptions
old = """\tHTTPUpgradeOptions V2RayHTTPUpgradeOptions `json:\"-\"`
}"""
new = """\tHTTPUpgradeOptions V2RayHTTPUpgradeOptions `json:\"-\"`
\tXHTTPOptions       V2RayXHTTPOptions       `json:\"-\"`
}"""
if old not in text:
    # try without tab variance
    raise SystemExit("apply_xhttp: cannot find _V2RayTransportOptions end")
text = text.replace(old, new, 1)

# Marshal switch
old = """\tcase C.V2RayTransportTypeHTTPUpgrade:
\t\tv = o.HTTPUpgradeOptions
\tcase \"\":
"""
new = """\tcase C.V2RayTransportTypeHTTPUpgrade:
\t\tv = o.HTTPUpgradeOptions
\tcase C.V2RayTransportTypeXHTTP:
\t\tv = o.XHTTPOptions
\tcase \"\":
"""
if old not in text:
    raise SystemExit("apply_xhttp: cannot find MarshalJSON switch")
text = text.replace(old, new, 1)

# Unmarshal switch
old = """\tcase C.V2RayTransportTypeHTTPUpgrade:
\t\tv = &o.HTTPUpgradeOptions
\tdefault:
"""
new = """\tcase C.V2RayTransportTypeHTTPUpgrade:
\t\tv = &o.HTTPUpgradeOptions
\tcase C.V2RayTransportTypeXHTTP:
\t\tv = &o.XHTTPOptions
\tdefault:
"""
if old not in text:
    raise SystemExit("apply_xhttp: cannot find UnmarshalJSON switch")
text = text.replace(old, new, 1)

# Append structs before end of file
structs = '''
type V2RayXHTTPOptions struct {
\tHost        string                  `json:"host,omitempty"`
\tPath        string                  `json:"path,omitempty"`
\tHeaders     badoption.HTTPHeader    `json:"headers,omitempty"`
\tMode        string                  `json:"mode,omitempty"`
\tExtra       *V2RayXHTTPExtraOptions `json:"extra,omitempty"`
\tIdleTimeout badoption.Duration      `json:"idle_timeout,omitempty"`
\tPingTimeout badoption.Duration      `json:"ping_timeout,omitempty"`
}

type V2RayXHTTPExtraOptions struct {
\tScMaxEachPostBytes   string                 `json:"sc_max_each_post_bytes,omitempty"`
\tScMinPostsIntervalMs string                 `json:"sc_min_posts_interval_ms,omitempty"`
\tScMaxBufferedPosts   int                    `json:"sc_max_buffered_posts,omitempty"`
\tNoSSEHeader          bool                   `json:"no_sse_header,omitempty"`
\tXmux                 *V2RayXHTTPXmuxOptions `json:"xmux,omitempty"`
}

type V2RayXHTTPXmuxOptions struct {
\tMaxConcurrency   string `json:"max_concurrency,omitempty"`
\tMaxConnections   string `json:"max_connections,omitempty"`
\tCMaxReuseTimes   string `json:"c_max_reuse_times,omitempty"`
\tHMaxRequestTimes string `json:"h_max_request_times,omitempty"`
\tHMaxReusableSecs string `json:"h_max_reusable_secs,omitempty"`
}
'''
if not text.endswith('\n'):
    text += '\n'
text += structs
path.write_text(text)
print("   + option V2RayXHTTPOptions")
PY
else
  echo "   = option already has V2RayXHTTPOptions"
fi

# 3) transport/v2ray/transport.go — register client
TR="$SING_BOX/transport/v2ray/transport.go"
if ! grep -q 'transport/xhttp' "$TR"; then
  python3 - <<'PY' "$TR"
import sys
from pathlib import Path
path = Path(sys.argv[1])
text = path.read_text()

# add import
old = '''\t"github.com/sagernet/sing-box/transport/v2rayhttpupgrade"
\t"github.com/sagernet/sing-box/transport/v2raywebsocket"
'''
new = '''\t"github.com/sagernet/sing-box/transport/v2rayhttpupgrade"
\t"github.com/sagernet/sing-box/transport/v2raywebsocket"
\t"github.com/sagernet/sing-box/transport/xhttp"
'''
if old not in text:
    raise SystemExit("apply_xhttp: cannot find import block")
text = text.replace(old, new, 1)

# add client case before default in NewClientTransport
old = '''\tcase C.V2RayTransportTypeHTTPUpgrade:
\t\treturn v2rayhttpupgrade.NewClient(ctx, dialer, serverAddr, options.HTTPUpgradeOptions, tlsConfig)
\tdefault:
\t\treturn nil, E.New("unknown transport type: " + options.Type)
\t}
}
'''
new = '''\tcase C.V2RayTransportTypeHTTPUpgrade:
\t\treturn v2rayhttpupgrade.NewClient(ctx, dialer, serverAddr, options.HTTPUpgradeOptions, tlsConfig)
\tcase C.V2RayTransportTypeXHTTP:
\t\treturn xhttp.NewClient(ctx, dialer, serverAddr, options.XHTTPOptions, tlsConfig)
\tdefault:
\t\treturn nil, E.New("unknown transport type: " + options.Type)
\t}
}
'''
if old not in text:
    raise SystemExit("apply_xhttp: cannot find NewClientTransport switch")
text = text.replace(old, new, 1)
path.write_text(text)
print("   + transport client XHTTP")
PY
else
  echo "   = transport already imports xhttp"
fi

# 4) copy transport/xhttp package
mkdir -p "$SING_BOX/transport/xhttp"
cp -f "$PATCH_DIR"/transport/xhttp/*.go "$SING_BOX/transport/xhttp/"
echo "   + transport/xhttp sources"

echo ">> apply_xhttp: done"
