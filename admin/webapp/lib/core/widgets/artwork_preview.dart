import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/core/config/env_config.dart';
import 'package:shikkanime_admin/core/widgets/image_type_icon.dart';
import 'package:shikkanime_admin/models/enums/image_type.dart';
import 'package:shikkanime_admin/models/image/image_model.dart';

/// Compact same-origin preview of an artwork row, falling back to a role icon placeholder.
///
/// The preview reads from [ImageModel.previewUrl] served by the admin backend so external platform
/// CORS restrictions never block rendering.
class ArtworkPreview extends StatelessWidget {
  /// Creates a preview thumbnail for [image] with an optional widget [key].
  const ArtworkPreview({super.key, required this.image});

  /// Artwork metadata supplying the preview URL and aspect ratio.
  final ImageModel image;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final isPortrait = image.type == ImageType.THUMBNAIL;
    final width = isPortrait ? 40.0 : 80.0;
    final height = isPortrait ? 60.0 : 45.0;
    final preview = image.previewUrl;
    final targetWidth = (width * MediaQuery.devicePixelRatioOf(context)).ceil();
    final separator = preview != null && preview.contains('?') ? '&' : '?';

    Widget placeholder() => Container(
      width: width,
      height: height,
      color: theme.colorScheme.surfaceContainerHighest,
      alignment: Alignment.center,
      child: Icon(
        imageTypeIcon(image.type),
        size: 18,
        color: theme.colorScheme.onSurfaceVariant,
      ),
    );

    return ClipRRect(
      borderRadius: BorderRadius.circular(6),
      child: SizedBox(
        width: width,
        height: height,
        child: preview == null || preview.isEmpty
            ? placeholder()
            : Image.network(
                '${EnvConfig.apiBaseUrl}$preview${separator}w=$targetWidth',
                width: width,
                height: height,
                fit: image.type == ImageType.TITLE
                    ? BoxFit.contain
                    : BoxFit.cover,
                errorBuilder: (_, _, _) => placeholder(),
              ),
      ),
    );
  }
}
