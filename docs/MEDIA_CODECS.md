# Media Codecs and Image Conversion

This guide explains how the `:media` module provides native `javax.imageio.ImageIO` reading and
writing, resizing, and format conversion with zero third-party codec libraries, and how to plug in
a new image codec (such as AVIF) cleanly.

## 1. Architecture

The `:media` module depends on `:models` (for `ImageType`), `shikkanimeFrameworkKoin` (exposing
`MediaModule` like `DatabaseModule`), and the standard JDK 25 platform (`java.desktop` for
`BufferedImage` / `ImageIO` and `java.lang.foreign` for Project Panama FFM):

- **`ImageFormat`**: Registry of supported target formats (`WEBP`, `PNG`, `JPEG`) carrying format
  name, extension, and MIME type.
- **`NativeImageCodec`** (`media/src/main/kotlin/codecs/NativeImageCodec.kt`): Contract for native
  codecs backed by system shared libraries via `NativeLibraryLoader`.
- **`WebPNativeCodec`**: JDK 25 FFM binding to `libwebp` (`WebPGetInfo`, `WebPDecodeBGRAInto`,
  `WebPEncodeBGRA`, `WebPEncodeLosslessBGRA`, `WebPFree`) for static lossy and lossless WebP with
  full alpha support.
- **`NativeImageReaderSpi` / `NativeImageWriterSpi`** (`media/src/main/kotlin/spi/`): Reusable
  `ImageIO` SPI base classes registered via `META-INF/services/javax.imageio.spi.*` so standard
  `ImageIO.read(...)` and `ImageIO.write(...)` discover native codecs automatically.
- **`ImageResizer`**: Pure Java2D progressive bicubic resizer supporting exact boxes, proportional
  scaling when `width <= 0` or `height <= 0` (used by `ImageType.CAROUSEL` and `ImageType.TITLE`),
  and alpha preservation.
- **`ImageConverter`**: High-level conversion facade reading any registered `ImageIO` input
  (JPEG, PNG, WebP, ...), resizing, and encoding into any target `ImageFormat`.

## 2. Usage

Add `implementation(project(":media"))` to the consuming Gradle module (`:jobs`, `:api`, `:admin`,
or `:site`).

### Native `ImageIO.read` and `ImageIO.write`

Because `WebPImageReaderSpi` and `WebPImageWriterSpi` are registered through the standard JDK
`ServiceLoader`, `ImageIO` handles WebP transparently anywhere on the classpath:

```kotlin
// Read any supported image (PNG, JPEG, GIF, BMP, TIFF, WebP...)
val buffered: BufferedImage = ImageIO.read(ByteArrayInputStream(inputBytes))

// Write directly as WebP using default settings (lossy, quality 0.75)
val out = ByteArrayOutputStream()
ImageIO.write(buffered, "webp", out)
```

To customize quality or enable lossless WebP through standard `ImageIO`:

```kotlin
val writer = ImageIO.getImageWritersByFormatName("webp").next()
try {
    ImageIO.createImageOutputStream(out).use { stream ->
        writer.output = stream
        val param = writer.defaultWriteParam
        param.compressionMode = ImageWriteParam.MODE_EXPLICIT
        param.compressionType = "Lossless" // or "Lossy"
        param.compressionQuality = 0.85f   // ignored when Lossless
        writer.write(null, IIOImage(buffered, null, null), param)
    }
} finally {
    writer.dispose()
}
```

### High-level conversion with `ImageConverter`

`ImageConverter` combines `ImageIO.read`, `ImageResizer`, and `ImageIO` writing in one call:

```kotlin
// Convert any source image (PNG, JPEG, WebP...) to WebP at canonical ImageType dimensions
val bannerWebp = ImageConverter.convert(
    sourceBytes = rawBytes,
    type = ImageType.BANNER
)

// Convert with explicit dimensions, target format, quality, or lossless mode
val titleWebp = ImageConverter.convert(
    sourceBytes = rawBytes,
    targetFormat = ImageFormat.WEBP,
    width = 1920,
    height = -1,
    quality = 0.85f,
    lossless = false
)
```

- Calling `ImageResizer.resize(image, ImageType.CAROUSEL)` or `ImageType.TITLE` computes the
  height proportionally because those roles declare `height = -1`.
- Alpha transparency is preserved whenever the source `ColorModel.hasAlpha()` is `true`.

### On-demand image proxy and bounded disk cache

Instead of pre-converting every harvested image at server startup, `:media` provides
`ImageProxyService` (`media/src/main/kotlin/cache/ImageProxyService.kt`), annotated with `@Single`
and exposed through `MediaModule` (`@KoinApplication(modules = [..., MediaModule::class])`), backed
by `ImageDiskCache`:

- **On-demand transcoding + single-flight**: `GET /v1/images/{id}` (mounted in both `:api` and
  `:admin`) resolves the stored `Image` row, optionally snaps `?w=<px>` onto per-`ImageType` width
  tiers (`THUMBNAIL`: 200/400/780/1560, `BANNER` & `CAROUSEL`: 320/640/1280/1920, `TITLE`:
  240/480/960/1920; omitted = canonical size, `<= 0` = HTTP 400), checks `If-None-Match` ETags
  before reading disk, and only downloads/transcodes on cache miss. Concurrent misses for the same
  key share a single `CompletableFuture`, and parallel encodings are capped by a semaphore.
- **Deterministic invalidation**: cache keys and `?v=` query hashes are SHA-256 digests of
  `"<url>|<width>x<height>|<format>"`. Updating an artwork URL in DB or switching `IMAGE_FORMAT`
  automatically produces a new cache key and URL, allowing `Cache-Control: public, max-age=31536000,
  immutable`.
- **Automatic TTL + LRU eviction**: `ImageDiskCache` touches `mtime` lazily (at most once per hour)
  on reads and runs an hourly background cleanup that removes orphaned `.tmp.` files, evicts files
  idle longer than `ttlDays`, and prunes least-recently-used entries down to 80% of `maxCacheBytes`.
- **Negative cache**: failed upstream downloads are cached briefly (`120s` by default) to avoid
  hammering broken external hosts.

Configure the proxy via environment variables (all optional):

| Variable | Default | Description |
|---|---|---|
| `IMAGE_CACHE_DIR` | `data/images` | Directory holding transcoded cache files (`/app/data/images` in Docker) |
| `IMAGE_CACHE_TTL_DAYS` | `14` | Idle days before an unaccessed entry is evicted |
| `IMAGE_CACHE_MAX_MB` | `512` | Maximum disk budget in MiB before LRU pruning |
| `IMAGE_FORMAT` | `WEBP` | Target `ImageFormat` served by the proxy |

## 3. Runtime Requirements

- **JDK module**: The trimmed runtime JRE in `Dockerfile` must include `java.desktop` in `jlink`.
- **JVM flags**: Headless AWT and native FFM access must be enabled on the JVM:
  `-Djava.awt.headless=true --enable-native-access=ALL-UNNAMED`.
- **System libraries**:
  - Production Alpine image (`Dockerfile`): `libwebp` (`apk add --no-cache libwebp`).
  - Debian / Ubuntu / CI (`.github/actions/setup/action.yml`): `webp` (`apt-get install -y webp`,
    which ships `libwebp.so.7`).
  - macOS local development: `webp` (`brew install webp`), automatically discovered in
    `/opt/homebrew/lib` and `/usr/local/lib`.

## 4. Adding a New Codec (e.g. AVIF)

Adding AVIF or another format requires **five small, isolated steps**:

1. **Register the format** in `media/src/main/kotlin/ImageFormat.kt`:

```kotlin
enum class ImageFormat(
    val formatName: String,
    val extension: String,
    val mimeType: String
) {
    WEBP("webp", "webp", "image/webp"),
    AVIF("avif", "avif", "image/avif"),
    PNG("png", "png", "image/png"),
    JPEG("jpeg", "jpg", "image/jpeg")
}
```

2. **Implement `NativeImageCodec`** in `media/src/main/kotlin/codecs/AvifNativeCodec.kt`:
   - Resolve `libavif` via `NativeLibraryLoader.load(listOf("libavif.so.16", "libavif.so", ...))`.
   - Implement `matchesMagicBytes` (ISO BMFF `ftyp` box at offset 4 with `avif` / `avis` brand).
   - Implement `probeDimensions`, `decode`, and `encode` using confined `Arena` allocations and
     freeing native encoder/decoder buffers inside `finally`.
   - Enforce `validateInputSize` and `validateDimensions` before allocating any pixel buffer.

3. **Create the thin `ImageIO` SPI wrappers** in `media/src/main/kotlin/spi/`:

```kotlin
class AvifImageReaderSpi : NativeImageReaderSpi(
    codec = AvifNativeCodec,
    readerClassName = NativeImageReader::class.java.name,
    writerSpiNames = arrayOf(AvifImageWriterSpi::class.java.name)
)

class AvifImageWriterSpi : NativeImageWriterSpi(
    codec = AvifNativeCodec,
    writerClassName = NativeImageWriter::class.java.name,
    readerSpiNames = arrayOf(AvifImageReaderSpi::class.java.name)
)
```

4. **Register both SPI classes** in:
   - `media/src/main/resources/META-INF/services/javax.imageio.spi.ImageReaderSpi`
   - `media/src/main/resources/META-INF/services/javax.imageio.spi.ImageWriterSpi`

5. **Install the native library** in `Dockerfile` (`apk add --no-cache libavif`) and CI
   (`.github/actions/setup/action.yml`, `libavif16` / `libavif-dev` depending on distro).

Once registered, `ImageIO.read`, `ImageIO.write(image, "avif", out)`, and
`ImageConverter.convert(bytes, ImageType.BANNER, ImageFormat.AVIF)` work immediately without
changing callers.

## 5. Security & Testing Checklist

- **Bound inputs before allocating**: call `validateInputSize` (25 MiB limit) and
  `validateDimensions` (max 10,000 px per axis, 50 MP total) in `probeDimensions` before
  allocating decode buffers.
- **Confine native memory**: allocate request-scoped native segments inside
  `Arena.ofConfined().use { ... }`, and always release library-allocated output pointers (like
  `WebPFree`) in a `finally` block.
- **Keep `canDecodeInput` non-destructive**: wrap `source.mark()` / `source.reset()` in
  `try / finally` so unmatched formats (PNG, JPEG) still fall through cleanly.
- **Never crash static initialization**: when the shared library is absent on a host,
  `isAvailable()` must return `false` instead of throwing in `<clinit>`.
- **Tests**: verify `ImageIO` SPI discovery, opaque and transparent round-trips, lossless mode,
  quality scaling, non-interference with PNG/JPEG `ImageIO.read`, corrupted/animated input
  rejection, and `ImageConverter` resizing. Run `./gradlew :media:test` and
  `./gradlew checkComplexity --paths=media/src/main/kotlin`.
- **Container verification**: `MediaSelfCheck` (`media/src/main/kotlin/MediaSelfCheck.kt`) runs
  the full runtime suite inside the exact `alpine:3.22` + `jlink` runtime via the `media-check`
  stage of `Dockerfile`. CI runs it on pull requests (`media-docker-check`), on `master` for both
  `amd64` and `arm64` (`docker-images`), and as a gate before publishing release images. Verify
  locally with:

```bash
docker build --target media-check \
  --build-arg GITHUB_ACTOR="$GITHUB_ACTOR" \
  --build-arg GITHUB_TOKEN="$GITHUB_TOKEN" \
  -t shikkanime/core-media-check:local .
docker run --rm shikkanime/core-media-check:local
```
