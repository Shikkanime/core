import 'package:material_ui/material_ui.dart';
import 'package:shikkanime_admin/models/enums/image_type.dart';

/// Icon identifying the artwork role on the detail screens.
///
/// The icon mirrors the shape of the artwork: a portrait crop for the thumbnail, a wide crop
/// for the banner and a book for the cover carried by [ImageType.TITLE].
IconData imageTypeIcon(ImageType type) => switch (type) {
  ImageType.THUMBNAIL => Icons.crop_portrait,
  ImageType.BANNER => Icons.crop_16_9,
  ImageType.TITLE => Icons.menu_book,
  ImageType.unknown => Icons.help_outline,
};
