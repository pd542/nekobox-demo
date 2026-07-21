# XHTTP support in NekoBoxForAndroid

This fork/layer adds **XHTTP** (Xray split-HTTP style) transport to NekoBox for Android.

## Architecture

| Layer | Role |
|-------|------|
| Android UI / Bean | `StandardV2RayBean.type = "xhttp"` + `xhttpMode` + `xhttpExtra` |
| Share links | `type=xhttp&mode=&extra=&host=&path=` (v2rayN / Xray ducksoft query) |
| Config builder | sing-box outbound `transport: { type: "xhttp", host, path, mode, extra }` |
| Core | libcore → sing-box **with xhttp transport** (not stock MatsuriDayo/sing-box) |

Stock [MatsuriDayo/sing-box](https://github.com/MatsuriDayo/sing-box) does **not** implement `transport.type=xhttp`.  
Runtime support comes from an XHTTP-capable fork, default:

- Repo: [Magnetkopf/sx](https://github.com/Magnetkopf/sx) (`dev-next`)
- Options shape: `option.V2RayXHTTPOptions` (`host`, `path`, `mode`, `extra`)

## User-facing fields

When Network = **xhttp**:

- **Host** / **Path** — HTTP host & path
- **Mode** — `auto` | `packet-up` | `stream-up` | `stream-one`
- **Extra** — raw JSON object (xmux / scMaxEachPostBytes / …), same idea as v2rayNG `xhttpExtra`

Example share link:

```text
vless://uuid@server:443?type=xhttp&security=reality&sni=example.com&pbk=KEY&sid=ID&fp=chrome&path=/xhttp&mode=auto&host=example.com#MyProxy
```

Example sing-box transport JSON produced by the app:

```json
{
  "type": "xhttp",
  "path": "/xhttp",
  "host": "example.com",
  "mode": "auto"
}
```

## Build libcore with XHTTP

`USE_XHTTP_CORE=1` keeps the default **MatsuriDayo/sing-box** pin and applies
local patches from `patches/xhttp/` (ported client transport from
[Magnetkopf/sx](https://github.com/Magnetkopf/sx) PR #1).

This avoids swapping the whole core to `Magnetkopf/sx` (go 1.24+ / missing
`nekoutils`), which breaks `libcore` with `go: updates to go.mod needed; go mod tidy`.

```bash
# from repo root
export USE_XHTTP_CORE=1
./run lib core
```

What happens:

1. `get_source.sh` clones MatsuriDayo/sing-box @ `COMMIT_SING_BOX`
2. `apply_xhttp.sh` adds `transport/xhttp` + option/constant wiring
3. `libcore/build.sh` gomobile-binds as usual

Without `USE_XHTTP_CORE=1`, the project builds stock Matsuri sing-box (no native xhttp).
UI/import still accept xhttp profiles, but the core will reject unknown transport type
until you rebuild libcore with XHTTP.

## GitHub Actions

Workflow: [`.github/workflows/build-xhttp.yml`](../.github/workflows/build-xhttp.yml)

1. **Actions → Build with XHTTP Core → Run workflow**
2. Leave `use_xhttp_core=true` (default)
3. Download **XHttpBox-APKs** artifact

Optional: set `publish_tag` to push APKs to a GitHub Release.

## Code map

| File | Change |
|------|--------|
| `fmt/v2ray/StandardV2RayBean.java` | fields + kryo v5 serialize |
| `fmt/v2ray/V2RayFmt.kt` | parse / export / `buildSingBoxOutboundStreamSettings` |
| `ui/profile/StandardV2RaySettingsActivity.kt` | XHTTP preference category |
| `res/xml/standard_v2ray_preferences.xml` | mode + extra prefs |
| `res/values/arrays.xml` | `xhttp` in networks + mode array |
| `moe/matsuri/nb4a/SingBoxOptions.java` | `V2RayTransportOptions_XHTTPOptions` |
| `group/RawUpdater.kt` | Clash `xhttp-opts` / `splithttp-opts` |
| `buildScript/lib/core/get_source_env.sh` | `USE_XHTTP_CORE` → sx fork |
| `buildScript/lib/core/get_source.sh` | clone from `SING_BOX_REPO` |

## Compatibility notes

- Serialization version bumped to **5** for VMess/VLESS/Trojan beans when type is xhttp; older profiles remain readable.
- Mux with xhttp is generally not recommended; leave multiplex off unless you know your server stack.
- Reality + xhttp is supported via existing TLS/Reality fields (`pbk` / `sid` / `fp` / `sni`).
