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

  const ImageModel(this.type, this.url, {this.manual = false});

  factory ImageModel.fromJson(Map<String, dynamic> json) =>
      _$ImageModelFromJson(json);
}

/// Artwork rows of one aggregate in display order.
///
/// The [ImageType] declaration order already matches the wanted layout — thumbnail, banner,
/// then cover — so sorting on the enum index is enough; [ImageType.unknown] always lands last.
extension ImageModelListX on List<ImageModel> {
  /// A copy of these rows sorted thumbnail, banner, then cover.
  List<ImageModel> get displayOrder =>
      [...this]..sort((a, b) => a.type.index.compareTo(b.type.index));
}
