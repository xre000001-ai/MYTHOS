# Vendored AARs

These are **not** part of the app's own source. They are prebuilt Android libraries the build depends
on, committed because they are not on Maven Central and the release must be reproducible without a
second repository.

| File | What it is |
| --- | --- |
| `nuvio-libass-release.aar` | libass subtitle renderer (ASS/SSA styling and typesetting) |
| `lib-exoplayer-release.aar`, `lib-exoplayer-hls-release.aar` | Media3 ExoPlayer core + HLS extension |
| `lib-decoder-ffmpeg-release.aar`, `lib-decoder-av1-release.aar`, `lib-decoder-iamf-release.aar`, `lib-decoder-mpegh-release.aar` | Software decoders (FFmpeg, AV1, IAMF audio, MPEG-H audio) |
| `lib-extractor-release.aar` | Media3 extractors |
| `lib-common-release.aar`, `lib-datasource-release.aar`, `lib-datasource-okhttp-release.aar` | Media3 common + data sources |

They are declared by filename in `app/build.gradle.kts`, and the stock Media3 modules they replace are
excluded there so the two cannot both end up on the classpath.
