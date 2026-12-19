# MYTHOS Sandboxed Addon Manifest Specification (`v1.0`)

MYTHOS supports **declarative, read-only HTTPS JSON manifests** for user-installed catalogs and stream descriptors. Unlike arbitrary JS-execution plugin systems, MYTHOS addons **never execute downloaded code** inside the app process.

## Security Rules
1. All addon endpoints **must use `https://`**.
2. Responses are strictly deserialized with `kotlinx.serialization` into typed models (`ignoreUnknownKeys = true`).
3. Addons cannot access device files, cookies, profiles, or other installed addons.

## 1. Manifest Endpoint
`GET https://<addon-host>/manifest.json`

```json
{
  "id": "org.example.publicfilms",
  "name": "Open Archive Films",
  "version": "1.0.0",
  "description": "Public-domain and Creative Commons cinema catalog.",
  "resources": ["catalog", "stream"],
  "types": ["movie", "series"],
  "catalogs": [
    {
      "id": "featured",
      "type": "movie",
      "name": "Featured Classics"
    }
  ]
}
```

## 2. Stream Resolution Endpoint
`GET https://<addon-host>/stream/{type}/{id}.json`

```json
{
  "streams": [
    {
      "id": "stream-1080",
      "url": "https://cdn.example.org/film/master.m3u8",
      "title": "1080p HLS Adaptive · Stereo",
      "name": "Open Archive",
      "resolution": "1080p"
    }
  ]
}
```

## 3. Compliance
Only configure addons serving content you have the right to access. MYTHOS neither ships nor endorses third-party addon URLs.
