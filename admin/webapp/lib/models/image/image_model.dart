import 'package:json_annotation/json_annotation.dart';
import 'package:shikkanime_admin/core/network/proto/annotations.dart';
import 'package:shikkanime_admin/models/enums/image_type.dart';

part 'image_model.g.dart';

@ProtoMessage()
@JsonSerializable(createToJson: false)
/// One artwork row of an aggregate, as the administration reads it.
///
/// A [manual] image was set by an administrator and is never replaced by a platform harvest.
class ImageModel {
  @JsonKey(unknownEnumValue: ImageType.unknown)
  final ImageType type;
  final String url;

  @JsonKey(defaultValue: false)
  final bool manual;

  final String? previewUrl;

  const ImageModel(
    this.type,
    this.url, {
    this.manual = false,
    this.previewUrl,
  });

  factory ImageModel.fromJson(Map<String, dynamic> json) =>
      _$ImageModelFromJson(json);
}

/// Artwork rows of one aggregate in display order.
///
/// The [ImageType] declaration order already matches the wanted layout — thumbnail, banner,
/// carousel, then title — so sorting on the enum index is enough; [ImageType.unknown] always
/// lands last.
extension ImageModelListX on List<ImageModel> {
  /// A copy of these rows sorted thumbnail, banner, carousel, then title.
  List<ImageModel> get displayOrder =>
      [...this]..sort((a, b) => a.type.index.compareTo(b.type.index));

  /// All editable artwork slots in display order, filling missing types with empty placeholders.
  ///
  /// Every known [ImageType] appears once so an administrator can supply or override any role
  /// even before a platform harvest creates its row, followed by any [ImageType.unknown] rows.
  List<ImageModel> get editableSlots {
    final byType = {for (final image in this) image.type: image};

    return [
      for (final type in ImageType.values)
        if (type != ImageType.unknown) byType[type] ?? ImageModel(type, ''),
      for (final image in this)
        if (image.type == ImageType.unknown) image,
    ];
  }
}
